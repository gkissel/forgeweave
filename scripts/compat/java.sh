# java.sh: sourced by loaders/run_loaders.sh. Sets and exports FW_JAVA, the java binary for the NeoForge
# installer and the server, and stops if it is older than Java 21 (what Minecraft 1.21.1 needs).
# FW_JAVA wins, then $JAVA_HOME/bin/java, then java on PATH.
FW_JAVA=${FW_JAVA:-${JAVA_HOME:+$JAVA_HOME/bin/java}}
export FW_JAVA=${FW_JAVA:-java}
fw_java_version=$("$FW_JAVA" -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.specification\.version = //p') || true
if [ "${fw_java_version%%.*}" -ge 21 ] 2>/dev/null; then :; else
  echo "$FW_JAVA is Java ${fw_java_version:-?}, Minecraft 1.21.1 needs 21 or newer: set FW_JAVA or JAVA_HOME" >&2
  exit 1
fi
