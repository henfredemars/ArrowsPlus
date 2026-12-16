#!/usr/bin/env bash
# Run the ArrowsPlus integration tests against a real Paper server in Docker.
# Builds a test-only plugin jar plus a test harness plugin, starts a throwaway
# server, and lets the harness run its scenarios without any player joining.
set -euo pipefail
cd "$(dirname "$0")"

docker build -q -t arrowsplus-build . >/dev/null

# Test build goes to build/test-build/ so the normal release jar is untouched.
docker run --rm \
  -u "$(id -u):$(id -g)" \
  -e HOME=/tmp \
  -v "$PWD":/project \
  -v arrowsplus-gradle-cache:/gradle-home \
  arrowsplus-build \
  ./gradlew --no-daemon -PtestBuild=true testHarnessJar >/dev/null

TEST_JAR=build/test-build/libs/ArrowsPlus-test.jar
HARNESS_JAR=build/test-build/libs/ArrowsPlusTestHarness.jar
for jar in "$TEST_JAR" "$HARNESS_JAR"; do
  [ -f "$jar" ] || { echo "Missing $jar" >&2; exit 1; }
done

RUN_DIR="$PWD/build/test-run"
if [ -d "$RUN_DIR" ]; then
  docker run --rm -u 0 -v "$RUN_DIR":/target eclipse-temurin:25-jdk \
    bash -c 'rm -rf /target/* /target/.[!.]* /target/..?*' >/dev/null 2>&1 || true
  rmdir "$RUN_DIR" 2>/dev/null || true
fi
mkdir -p "$RUN_DIR/plugins"
cp "$TEST_JAR" "$RUN_DIR/plugins/ArrowsPlus.jar"
cp "$HARNESS_JAR" "$RUN_DIR/plugins/ArrowsPlusTestHarness.jar"
printf 'eula=true\n' > "$RUN_DIR/eula.txt"

LOG="$RUN_DIR/server.log"
set +e
timeout 300 docker run --rm -i \
  -e EULA=TRUE \
  -e TYPE=PAPER \
  -e VERSION=26.3 \
  -e ONLINE_MODE=FALSE \
  -e ENABLE_AUTOPAUSE=FALSE \
  -e INIT_MEMORY=512M \
  -e MAX_MEMORY=1G \
  -e MAX_PLAYERS=1 \
  -e VIEW_DISTANCE=4 \
  -e SIMULATION_DISTANCE=4 \
  -e SPAWN_PROTECTION=0 \
  -e DIFFICULTY=normal \
  -e LEVEL_TYPE=FLAT \
  -e SEED=12345 \
  -e GENERATOR_SETTINGS='{"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}]}' \
  -v "$RUN_DIR":/data \
  itzg/minecraft-server:java25 > "$LOG" 2>&1
status=$?
set -e

# The server container writes files as root; give them back to the invoking user so
# build/ stays removable without Docker.
docker run --rm -u 0 -v "$RUN_DIR":/target eclipse-temurin:25-jdk \
  chown -R "$(id -u):$(id -g)" /target >/dev/null 2>&1 || true

RESULTS="$RUN_DIR/plugins/ArrowsPlusTestHarness/results.txt"
if [ ! -f "$RESULTS" ]; then
  echo "Harness did not produce results (server exit $status)." >&2
  tail -n 80 "$LOG" >&2
  exit 1
fi

cat "$RESULTS"

fail=0
if [ "$status" -ne 0 ]; then
  echo "Server exited with status $status." >&2
  fail=1
fi
if grep -q '^FAIL ' "$RESULTS"; then
  echo "Some integration checks failed." >&2
  fail=1
fi
if ! grep -q '^SUMMARY ' "$RESULTS" || ! grep -q 'failed=0$' "$RESULTS"; then
  echo "Harness summary reports failures." >&2
  fail=1
fi
if grep -Eq 'Exception|SEVERE|\[ERROR\]' "$LOG"; then
  echo "Server log contains errors/exceptions:" >&2
  grep -nE 'Exception|SEVERE|\[ERROR\]' "$LOG" | head -n 40 >&2
  fail=1
fi

if [ "$fail" -ne 0 ]; then
  echo "Full server log: $LOG" >&2
  exit 1
fi

echo "Integration tests passed. Server log: $LOG"
