#!/usr/bin/env bash
# Runs the root's screenshot harness on Fabric, on a private, hidden display, so that no window opens on the
# desktop. The pictures land in fabric/build/screenshots. Needs sway with Xwayland, or falls back to Xvfb.
#
#   scripts/fabric-client-headless.sh             any argument goes to Gradle, such as the -Pharness... switches
#
# The counterpart of scripts/screenshots-headless.sh, which does the same on NeoForge. The client GameTests of
# the 26.x branches are not on this one: Fabric API has no module for them on 1.21.1.
set -euo pipefail
cd "$(dirname "$0")/.."

task=runFabricScreenshotHarness
game_dir=fabric/run/harness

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
# card's memory.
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
DISPLAY="$headless_display" "${gradle[@]}"
