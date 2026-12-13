#!/usr/bin/env bash
# Run a throwaway Paper test server in Docker with the built plugin.
# Usage: ./run-server.sh   (build first with ./build.sh)
# Server data lives in ./run/ (git-ignored). Stop with Ctrl+C.
set -euo pipefail
cd "$(dirname "$0")"

JAR=build/libs/ArrowsPlus.jar
[ -f "$JAR" ] || { echo "Missing $JAR; run ./build.sh first." >&2; exit 1; }

mkdir -p run/plugins run/data
cp "$JAR" run/plugins/ArrowsPlus.jar

docker run --rm -it \
  -p 25565:25565 \
  -e EULA=TRUE \
  -e TYPE=PAPER \
  -e VERSION=26.3 \
  -e ONLINE_MODE=FALSE \
  -v "$PWD/run/data":/data \
  -v "$PWD/run/plugins":/plugins \
  itzg/minecraft-server:java25
