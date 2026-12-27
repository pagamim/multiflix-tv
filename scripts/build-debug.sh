#!/usr/bin/env bash
# Build the debug APK using the portable toolchain installed on this VM.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export JAVA_HOME="${JAVA_HOME:-$HOME/tools/multiflix-tv/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/tools/multiflix-tv/sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$PATH"

cd "$ROOT"
exec ./gradlew "${@:-assembleDebug}"
