#!/bin/bash
# このマシンで動く JDK を選んで Gradle を回す（例：./build.sh :app:assembleRelease）
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=scripts/find-jdk.sh
source scripts/find-jdk.sh
exec ./gradlew "$@"
