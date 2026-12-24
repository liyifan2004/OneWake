#!/usr/bin/env bash
# 本地发版构建：门禁 → assembleRelease → apksigner 校验 → 输出 APK 路径、SHA-256 与签名主体 → 前置 CHANGELOG.md。
# 用法：./scripts/release.sh <x.y.z> "<说明>"
# 只做本地构建与校验；不推送远端、不建 GitHub Release。
set -euo pipefail

cd "$(dirname "$0")/.."
root="$(pwd)"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"

usage() {
    echo "用法：$0 <x.y.z> \"<说明>\"" >&2
    echo "说明：版本号必须与 gradle/libs.versions.toml 的 appVersionName 一致" >&2
    exit 2
}

[ "$#" -eq 2 ] || usage
version="$1"
notes="$2"

if ! printf '%s' "$version" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+$'; then
    echo "release: 版本号格式应为 x.y.z，收到：$version" >&2
    exit 2
fi

toml_file="$root/gradle/libs.versions.toml"
toml_version="$(grep -E '^appVersionName[[:space:]]*=' "$toml_file" | sed -E 's/^[^=]*=[[:space:]]*"([^"]+)".*/\1/')"
if [ "$toml_version" != "$version" ]; then
    echo "release: 版本号不一致——libs.versions.toml 的 appVersionName=$toml_version，参数为 $version" >&2
    echo "release: 请先更新 gradle/libs.versions.toml 的唯一版本号，再执行发版" >&2
    exit 1
fi

props_file="$root/keystore.properties"
if [ ! -f "$props_file" ]; then
    echo "release: 缺少 keystore.properties；请按 07-MVP规格.md §11.2 生成签名密钥" >&2
    exit 1
fi
store_file="$(grep -E '^storeFile[[:space:]]*=' "$props_file" | sed -E 's/^[^=]*=[[:space:]]*//')"
if [ ! -f "$root/$store_file" ]; then
    echo "release: keystore.properties 指向的密钥文件不存在：$root/$store_file" >&2
    exit 1
fi

# 定位 Android SDK 的 apksigner：优先 local.properties 的 sdk.dir，其次 ANDROID_HOME / ANDROID_SDK_ROOT。
sdk_dir=""
if [ -f "$root/local.properties" ]; then
    sdk_dir="$(grep -E '^sdk\.dir[[:space:]]*=' "$root/local.properties" | sed -E 's/^[^=]*=[[:space:]]*//')"
fi
sdk_dir="${sdk_dir:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}}"
apksigner=""
if [ -n "$sdk_dir" ] && [ -d "$sdk_dir/build-tools" ]; then
    apksigner="$(ls -1d "$sdk_dir"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)"
fi
if [ -z "$apksigner" ] || [ ! -x "$apksigner" ]; then
    echo "release: 找不到 apksigner；请确认 Android SDK build-tools 已安装" >&2
    exit 1
fi

echo "==> 发版版本：$version"
echo "==> 发版说明：$notes"

./scripts/gate.sh

echo ""
echo "==> assembleRelease"
./gradlew --console=plain :app:assembleRelease

apk="$root/app/build/outputs/apk/release/app-release.apk"
if [ ! -f "$apk" ]; then
    echo "release: 未产出 release APK：$apk" >&2
    exit 1
fi

echo ""
echo "==> apksigner 校验"
verify_output="$("$apksigner" verify --verbose --print-certs "$apk")"
printf '%s\n' "$verify_output" | grep -E 'Verifies|Verified using v[0-9]+ scheme|Signer #1 certificate DN|Signer #1 certificate SHA-256 digest' || true

signer_dn="$(printf '%s\n' "$verify_output" | grep -E '^Signer #1 certificate DN:' | sed -E 's/^Signer #1 certificate DN:[[:space:]]*//' | head -1)"
if [ -z "$signer_dn" ]; then
    echo "release: 签名校验失败：未读到签名主体" >&2
    exit 1
fi

sha256="$(shasum -a 256 "$apk" | awk '{print $1}')"
size_bytes="$(stat -f%z "$apk" 2>/dev/null || stat -c%s "$apk")"

info_file="$root/app/build/outputs/apk/release/release-info.txt"
{
    echo "version=$version"
    echo "notes=$notes"
    echo "apk=$apk"
    echo "sha256=$sha256"
    echo "size_bytes=$size_bytes"
    echo "signer_dn=$signer_dn"
    echo "built_at=$(date '+%Y-%m-%d %H:%M:%S %z')"
} > "$info_file"

changelog_file="$root/CHANGELOG.md"
entry_date="$(date '+%Y-%m-%d')"
if [ ! -f "$changelog_file" ]; then
    printf '# 更新日志\n\n## %s — %s\n\n%s\n' "$version" "$entry_date" "$notes" > "$changelog_file"
else
    changelog_tmp="$changelog_file.tmp"
    {
        printf '# 更新日志\n\n## %s — %s\n\n%s\n\n' "$version" "$entry_date" "$notes"
        if [ "$(head -n 1 "$changelog_file")" = "# 更新日志" ]; then
            tail -n +2 "$changelog_file" | sed '/./,$!d'
        else
            cat "$changelog_file"
        fi
    } > "$changelog_tmp"
    mv "$changelog_tmp" "$changelog_file"
fi

echo ""
echo "==> 发版产物（仅本地）"
echo "APK:       $apk"
echo "SHA-256:   $sha256"
echo "大小:      $size_bytes 字节"
echo "签名主体:  $signer_dn"
echo "版本:      $version"
echo "说明:      $notes"
echo "产物记录:  $info_file"
echo "更新日志:  $changelog_file"
