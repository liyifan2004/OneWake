#!/usr/bin/env bash
# OneWake 门禁：按 07-MVP规格.md §8 顺序执行全部检查并追加截图基线回归 :app:verifyRoborazziDebug，任一步失败即退出非 0；含 release 变体 lintVitalRelease。
set -euo pipefail

cd "$(dirname "$0")/.."

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"

step() {
    echo ""
    echo "==> $1"
    shift
    "$@"
}

step "1/7 :core 单元测试" ./gradlew --console=plain :core:test
step "2/7 :app 单元测试" ./gradlew --console=plain :app:testDebugUnitTest
step "3/7 :app 截图基线回归 verifyRoborazziDebug" ./gradlew --console=plain :app:verifyRoborazziDebug
step "4/7 detekt + ktlintCheck" ./gradlew --console=plain detekt ktlintCheck
step "5/7 :app:assembleDebug" ./gradlew --console=plain :app:assembleDebug
step "6/7 :app:lintVitalRelease" ./gradlew --console=plain :app:lintVitalRelease
step "7/7 依赖方向与禁网检查" ./scripts/check-deps.sh

apk="$(pwd)/app/build/outputs/apk/debug/app-debug.apk"
echo ""
echo "==> 门禁全部通过"
echo "APK: $apk"
