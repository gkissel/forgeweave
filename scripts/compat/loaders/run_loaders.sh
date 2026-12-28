#!/usr/bin/env bash
# run_loaders.sh <neoforge-jar> <fabric-jar> : boots a dedicated server of each loader and fails when the
# Fabric one logs a problem, or loads something else than the NeoForge one without a reason in
# differences.txt. Three passes: `bare` has nothing but Forgeweave (and Fabric API), `open` adds a plain item
# for every partner item our load conditions name, and `off` turns the content toggles off. See README.md,
# "Fabric against NeoForge".
# With FW_STAND_INS=1 the Fabric server registers a stand-in for every id the Fabric mod does not have yet.
set -uo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
COMPAT=$(dirname "$HERE")
REPO=$(cd "$COMPAT/../.." && pwd)
[ $# -eq 2 ] && [ -f "$1" ] && [ -f "$2" ] || { echo "usage: $0 <neoforge-jar> <fabric-jar>" >&2; exit 64; }
. "$COMPAT/java.sh"
NEO_JAR=$(realpath "$1") FABRIC_JAR=$(realpath "$2")
unzip -l "$FABRIC_JAR" 'data/forgeweave/*' > /dev/null || { echo "$FABRIC_JAR has no data: build it with -Pfabric_ship_data=true" >&2; exit 64; }
OUT=${FW_COMPAT_OUT:-$REPO/build/compat}/loaders
CACHE=${FW_COMPAT_CACHE:-$HOME/.cache/forgeweave-compat}
prop() { sed -n "s/^$1=//p" "$REPO/gradle.properties"; }
MC=$(prop minecraft_version) NEO=$(prop neo_version) LOADER=$(prop fabric_loader_version) API=$(prop fabric_api_version)
NEO_BASE=$CACHE/neoforge-$NEO FABRIC_BASE=$CACHE/fabric-$MC-$LOADER
JAVAC=$(dirname "$(readlink -f "$(command -v "$FW_JAVA")")")/javac
[ -x "$JAVAC" ] || { echo "no javac beside $FW_JAVA: this needs a JDK" >&2; exit 1; }
rm -rf "${OUT:?}"; mkdir -p "$OUT"

if [ ! -f "$NEO_BASE/run.sh" ]; then
  echo "installing NeoForge $NEO server into $NEO_BASE"; mkdir -p "$NEO_BASE"
  curl -fsSL -o "$NEO_BASE/installer.jar" "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar" &&
    (cd "$NEO_BASE" && "$FW_JAVA" -jar installer.jar --installServer . > install.log 2>&1) ||
    { echo "NeoForge install failed, see $NEO_BASE/install.log" >&2; exit 1; }
fi
if [ ! -f "$FABRIC_BASE/fabric-server-launch.jar" ]; then
  echo "installing Fabric $LOADER server for $MC into $FABRIC_BASE"; mkdir -p "$FABRIC_BASE"
  installer=${FW_FABRIC_INSTALLER:-2.0.1}
  curl -fsSL -o "$FABRIC_BASE/installer.jar" "https://maven.fabricmc.net/net/fabricmc/fabric-installer/$installer/fabric-installer-$installer.jar" &&
    (cd "$FABRIC_BASE" && "$FW_JAVA" -jar installer.jar server -mcversion "$MC" -loader "$LOADER" -downloadMinecraft -dir . > install.log 2>&1) ||
    { echo "Fabric install failed, see $FABRIC_BASE/install.log" >&2; exit 1; }
fi
API_JAR=$CACHE/jars/fabric-api-$API.jar
if [ ! -f "$API_JAR" ]; then
  mkdir -p "$CACHE/jars"
  curl -fsSL -o "$API_JAR.part" "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/${API/+/%2B}/fabric-api-${API/+/%2B}.jar" &&
    mv "$API_JAR.part" "$API_JAR" || { echo "could not fetch Fabric API $API" >&2; exit 1; }
fi

# The probe: Census.java is one source for both, compiled against each server's own jars.
cat > "$OUT/neoforge.mods.toml" <<T
modLoader="javafml"
loaderVersion="[1,)"
license="MIT"
[[mods]]
modId="forgeweave_census"
version="1"
displayName="Forgeweave census"
T
cat > "$OUT/fabric.mod.json" <<J
{"schemaVersion": 1, "id": "forgeweave_census", "version": "1", "name": "Forgeweave census", "environment": "server",
 "entrypoints": {"server": ["census.FabricCensus"]}, "depends": {"fabric-api": "*"}}
J
probe() { # probe <loader> <classpath> <metadata path in the jar>
  local classes=$OUT/probe-$1
  mkdir -p "$classes/$(dirname "$3")"; cp "$OUT/$(basename "$3")" "$classes/$3"
  "$JAVAC" -nowarn -proc:none -d "$classes" -cp "$2" "$HERE"/src/census/*.java "$HERE/src/$1"/*.java > "$OUT/probe-$1.txt" 2>&1 ||
    { echo "the $1 probe does not compile:" >&2; tail -20 "$OUT/probe-$1.txt" >&2; exit 1; }
  (cd "$classes" && python3 -I -m zipfile -c "$OUT/census-$1.jar" *)
}
jars() { find "$@" -name '*.jar' | paste -sd:; }
# The game's own jar is inside the bundled server jar, and Fabric API's modules are inside its jar.
mkdir -p "$OUT/fabric-libs"
(cd "$OUT/fabric-libs" && unzip -qoj "$FABRIC_BASE/server.jar" 'META-INF/versions/*.jar' 'META-INF/libraries/*.jar' && unzip -qoj "$API_JAR" 'META-INF/jars/*.jar')
probe neoforge "$(jars "$NEO_BASE/libraries")" META-INF/neoforge.mods.toml
probe fabric "$(jars "$OUT/fabric-libs" "$FABRIC_BASE/libraries"):$API_JAR:$FABRIC_JAR" fabric.mod.json
rm -rf "${OUT:?}/fabric-libs"

# The open pass adds an item for everything our load conditions wait for, and a second copy of the probe
# whose jar holds the tags of those items.
python3 -I "$HERE/open_gates.py" "$NEO_JAR" "$OUT/open-gates" || exit 1
for loader in neoforge fabric; do
  cp -r "$OUT/open-gates/data" "$OUT/probe-$loader/"
  (cd "$OUT/probe-$loader" && python3 -I -m zipfile -c "$OUT/census-$loader-open.jar" *) || exit 1
done
: > "$OUT/empty-pack.txt"
FAILED=0

run() { # run <loader> <pass> : boot, wait for the census, stop
  local dir=$DIR/$1
  "$COMPAT/start.sh" "$dir" > "$DIR/$1.boot.txt" 2>&1; local rc=$?
  if [ $rc -eq 0 ]; then for _ in $(seq 1 120); do [ -f "$DIR/$1.census" ] && break; sleep 1; done; fi
  "$COMPAT/stop.sh" "$dir" >> "$DIR/$1.boot.txt" 2>&1
  cp "$dir/logs/latest.log" "$DIR/$1.log"
  if [ $rc -eq 0 ] && [ -f "$DIR/$1.census" ]; then echo "[$2 $1] $(grep '^booted' "$DIR/$1.boot.txt")"; return; fi
  echo "[$2 $1] FAIL: no census"; grep -m 10 -E '/(ERROR|FATAL)\]|^Caused by' "$DIR/$1.log" | cut -c1-300; FAILED=1
}

pass() { # pass <name> [probe suffix] [extra JVM argument] : both servers, with $OUT/<name>/config if it is there
  local suffix=${2:-} extra=${3:-}; DIR=$OUT/$1; mkdir -p "$DIR"
  FW_SERVER_BASE=$NEO_BASE "$COMPAT/mk.sh" "$DIR/neoforge" "$NEO_JAR" "$OUT/empty-pack.txt" > "$DIR/neoforge.mk.txt" 2>&1 ||
    { tail -3 "$DIR/neoforge.mk.txt" >&2; exit 1; }
  cp "$OUT/census-neoforge$suffix.jar" "$DIR/neoforge/mods/"
  { echo "-Dforgeweave.census=$DIR/neoforge.census"; [ -z "$extra" ] || echo "$extra"; } >> "$DIR/neoforge/user_jvm_args.txt"
  if [ -d "$DIR/config" ]; then mkdir -p "$DIR/neoforge/config"; cp -r "$DIR/config" "$DIR/neoforge/config/forgeweave"; fi
  run neoforge "$1"

  local D=$DIR/fabric; mkdir -p "$D/mods"
  cp "$FABRIC_BASE/fabric-server-launch.jar" "$FABRIC_BASE/server.jar" "$D/"; ln -s "$FABRIC_BASE/libraries" "$D/libraries"
  cp "$DIR/neoforge/server.properties" "$DIR/neoforge/eula.txt" "$D/"
  { echo "-Xmx${FW_SERVER_XMX:-6G}"; echo "-Dforgeweave.census=$DIR/fabric.census"; [ -z "$extra" ] || echo "$extra"
    [ "${FW_STAND_INS:-0}" != 1 ] || echo "-Dforgeweave.standins=$DIR/neoforge.census"; } > "$D/user_jvm_args.txt"
  printf '#!/usr/bin/env bash\nexec "%s" @user_jvm_args.txt -jar fabric-server-launch.jar "$@"\n' "$FW_JAVA" > "$D/run.sh"; chmod +x "$D/run.sh"
  cp "$FABRIC_JAR" "$API_JAR" "$OUT/census-fabric$suffix.jar" "$D/mods/"
  if [ -d "$DIR/config" ]; then mkdir -p "$D/config"; cp -r "$DIR/config" "$D/config/forgeweave"; fi
  run fabric "$1"
}

pass bare
pass open -open "-Dforgeweave.census.items=$OUT/open-gates/items.txt"
# The toggles our load conditions and the pack.mcmeta overlays read, all off.
OFF=meleeWeapons,rangedWeapons,armor,gadgets,smeltery,modifiers,toolLeveling,modernMaterials,trackBMaterials,searedCaster,energizedTank,genTrackBOres
mkdir -p "$OUT/off"; cp -r "$OUT/bare/neoforge/config/forgeweave" "$OUT/off/config"
sed -i -E "s/^(\s*(${OFF//,/|}) = )true\s*\$/\1false/" "$OUT"/off/config/*-server.toml
off=$(cat "$OUT"/off/config/*-server.toml | grep -cE "^\s*(${OFF//,/|}) = false\s*\$")
[ "$off" = 12 ] || { echo "turned off $off toggles, expected 12" >&2; FAILED=1; }
pass off '' "-Dforgeweave.census.off=$OFF"
python3 -I "$HERE/check.py" "$OUT" "$FABRIC_JAR" "$HERE" bare open off || FAILED=1
exit $FAILED
