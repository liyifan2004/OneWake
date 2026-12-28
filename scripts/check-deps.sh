#!/usr/bin/env bash
# 依赖方向与联网边界检查：
#   1. :core 不得出现 android.* 依赖；:app -> :core 单向依赖。
#   2. INTERNET 权限只供自动更新；联网调用只允许出现在
#      app/src/main/java/com/liyifan/onewake/update/ 包内。
set -euo pipefail

cd "$(dirname "$0")/.."

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"

failed=0

fail() {
    echo "check-deps: FAIL - $1" >&2
    failed=1
}

# --- 1. 依赖方向 ---
core_deps="$(./gradlew --console=plain -q :core:dependencies --configuration runtimeClasspath)"
if printf '%s\n' "$core_deps" | grep -Eiq '(com\.android|androidx\.|android\.arch|org\.jetbrains\.android)'; then
    fail ":core 的 runtimeClasspath 出现了 Android 依赖"
    printf '%s\n' "$core_deps" | grep -Ei '(com\.android|androidx\.|android\.arch|org\.jetbrains\.android)' >&2
fi

if grep -rnE '^[[:space:]]*import[[:space:]]+android\.' core/src; then
    fail ":core 源码导入了 android.*"
fi

if ! grep -q 'project(":core")' app/build.gradle.kts; then
    fail ":app 未依赖 :core"
fi
if grep -q 'project(":app")' core/build.gradle.kts; then
    fail ":core 不得依赖 :app"
fi

# --- 2. 联网边界 ---
allowed_update_dir='app/src/main/java/com/liyifan/onewake/update/'
if ! grep -q 'android.permission.INTERNET' app/src/main/AndroidManifest.xml; then
    fail "AndroidManifest.xml 缺少自动更新所需的 INTERNET 权限"
fi
if grep -rn 'android.permission.INTERNET' core/src app/build.gradle.kts core/build.gradle.kts 2>/dev/null; then
    fail "INTERNET 权限只允许声明在 app/src/main/AndroidManifest.xml"
fi

network_grep() {
    grep -rnE '(java\.net\.|HttpURLConnection|okhttp|retrofit|ktor|HttpClient|URLConnection|new[[:space:]]+Socket\(|Socket\()' "$@" || true
}

outside_network="$(network_grep --include='*.kt' --include='*.java' core/src app/src | grep -v "^${allowed_update_dir}" || true)"
if [ -n "$outside_network" ]; then
    printf '%s\n' "$outside_network" >&2
    fail "发现 update 包之外的联网调用"
fi

if grep -rniE '(okhttp|retrofit|ktor|volley)' \
    --include='*.kts' --include='*.toml' \
    --exclude-dir=build --exclude-dir=.gradle --exclude-dir=.git .; then
    fail "构建配置引入了联网库"
fi

if [ "$failed" -ne 0 ]; then
    echo "check-deps: 未通过" >&2
    exit 1
fi

echo "check-deps: 通过（:app -> :core，:core 无 Android 依赖，联网调用仅限 update 包）"
