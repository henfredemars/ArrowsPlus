#!/usr/bin/env bash
# Build ArrowsPlus inside Docker. Usage: ./build.sh [gradle args...]
# Default task is "build". Output jar: build/libs/ArrowsPlus.jar
set -euo pipefail
cd "$(dirname "$0")"

docker build -q -t arrowsplus-build . >/dev/null

docker run --rm \
  -u "$(id -u):$(id -g)" \
  -e HOME=/tmp \
  -v "$PWD":/project \
  -v arrowsplus-gradle-cache:/gradle-home \
  arrowsplus-build \
  ./gradlew --no-daemon "${@:-build}"
