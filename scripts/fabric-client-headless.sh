#!/usr/bin/env bash
# Runs the Fabric client GameTests (fabric/src/gametest) on a private, hidden display, so a real client
# can be checked and photographed without opening a window on the desktop. The pictures land in
# fabric/run/clientgametest/screenshots. Needs sway with Xwayland, or falls back to Xvfb.
#
#   scripts/fabric-client-headless.sh             any argument goes to Gradle
#   scripts/fabric-client-headless.sh --harness   the root's screenshot harness instead, with its own
#                                                 -Pharness... switches; pictures in fabric/build/screenshots
#
# The counterpart of scripts/screenshots-headless.sh, which does the same for the NeoForge harness.
set -euo pipefail
cd "$(dirname "$0")/.."

task=runFabricClientGameTest
game_dir=fabric/run/clientgametest
if [ "${1:-}" = --harness ]; then
    shift
    task=runFabricScreenshotHarness
    game_dir=fabric/run/harness
fi

desktop_display="${DISPLAY:-}"
unset DISPLAY WAYLAND_DISPLAY HYPRLAND_INSTANCE_SIGNATURE SWAYSOCK I3SOCK

# No daemon and no configuration cache: either could hand the client the desktop's DISPLAY.
gradle=(./gradlew --no-daemon --no-configuration-cache ":fabric:$task" "$@")

mkdir -p "$game_dir"
touch "$game_dir/options.txt"
# Silent through its own options, never through the sound server, which remembers mutes by name.
sed -i '/^soundCategory_master:/d' "$game_dir/options.txt"
echo 'soundCategory_master:0.0' >> "$game_dir/options.txt"

if ! command -v sway >/dev/null 2>&1; then
    command -v xvfb-run >/dev/null 2>&1 || { echo "Neither sway nor xvfb-run is installed." >&2; exit 1; }
    exec xvfb-run --auto-servernum --server-args='-screen 0 1920x1080x24' "${gradle[@]}"
fi

work=$(mktemp -d)
sway_pid=
cleanup() {
    [ -n "$sway_pid" ] && kill "$sway_pid" 2>/dev/null && wait "$sway_pid" 2>/dev/null
    rm -rf "$work"
}
trap cleanup EXIT

printf 'printf "%%s\\n" "$DISPLAY" > "%s/display"\n' "$work" > "$work/report.sh"
cat > "$work/config" <<CONFIG
xwayland enable
default_border none
default_floating_border none
output HEADLESS-1 resolution 1920x1080
exec sh "$work/report.sh"
CONFIG
# The variables that pick the graphics card are for the game alone: a window manager that has them leaks the
# card's memory. FW_GAME_ENV holds them, as in "__NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia".
env -u __NV_PRIME_RENDER_OFFLOAD -u __GLX_VENDOR_LIBRARY_NAME -u __EGL_VENDOR_LIBRARY_FILENAMES \
    WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 sway -c "$work/config" > "$work/sway.log" 2>&1 &
sway_pid=$!
for _ in $(seq 100); do
    [ -s "$work/display" ] && break
    kill -0 "$sway_pid" 2>/dev/null || { cat "$work/sway.log" >&2; echo "sway exited early" >&2; exit 1; }
    sleep 0.1
done
headless_display=$(cat "$work/display" 2>/dev/null || true)
if [ -z "$headless_display" ] || [ "$headless_display" = "$desktop_display" ]; then
    echo "Headless sway did not report a display of its own (got '$headless_display'); refusing to run." >&2
    exit 1
fi
echo "Fabric client on headless sway, DISPLAY=$headless_display"
env ${FW_GAME_ENV:-} DISPLAY="$headless_display" "${gradle[@]}"
