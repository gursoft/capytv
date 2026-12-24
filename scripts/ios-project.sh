#!/usr/bin/env bash
# Xcode projesini üretir ve pod'ları kurar (GitHub Actions ve yerel Mac)
set -euo pipefail
cd "$(dirname "$0")/.."
if ! command -v xcodegen >/dev/null; then
  T=$(mktemp -d); curl -fsSL --retry 5 -o "$T/x.zip" https://github.com/yonaskolb/XcodeGen/releases/download/2.42.0/xcodegen.zip
  unzip -q "$T/x.zip" -d "$T"; PATH="$T/xcodegen/bin:$PATH"
fi
cd iosApp && xcodegen
for i in 1 2 3 4 5 6; do pod install && exit 0; echo "pod install yeniden denenecek ($i)"; sleep $((i * 25)); done
exit 1
