#!/usr/bin/env bash
# 从 design/icons/final/*.svg（概念 J 独醒之眼）渲染全部图标位图：
#   1. app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher{,_round}.png
#   2. design/icons/final/renders/ 下的 512/48/29/24px 预览图与实寸对比预览
# 依赖本机 Chrome 的 headless 截图能力（可用 CHROME_BIN 覆盖路径）。
set -euo pipefail

cd "$(dirname "$0")/.."
root="$(pwd)"

CHROME_BIN="${CHROME_BIN:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
if [ ! -x "$CHROME_BIN" ]; then
    echo "render-icons: 找不到 Chrome：$CHROME_BIN（可用 CHROME_BIN 指定）" >&2
    exit 1
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

# 用法：render_png <svg 绝对路径> <像素尺寸> <输出绝对路径>
render_png() {
    local svg="$1" size="$2" out="$3"
    local html="$work/render-$size-$(basename "$out" .png)-$(date +%s%N).html"
    mkdir -p "$(dirname "$out")"
    cat > "$html" <<EOF
<!doctype html><html><head><style>
html,body{margin:0;padding:0;background:transparent;overflow:hidden}
img{display:block;width:${size}px;height:${size}px}
</style></head><body><img src="file://${svg}"></body></html>
EOF
    "$CHROME_BIN" --headless=new --disable-gpu --hide-scrollbars \
        --force-device-scale-factor=1 --window-size="${size},${size}" \
        --default-background-color=00000000 \
        --screenshot="$out" "file://$html" >/dev/null 2>&1
    if [ ! -s "$out" ]; then
        echo "render-icons: 渲染失败 $out" >&2
        exit 1
    fi
}

legacy_svg="$root/design/icons/final/onewake-icon-legacy.svg"
round_svg="$root/design/icons/final/onewake-icon-round.svg"
res="$root/app/src/main/res"

# 1. 各密度 legacy / round 兜底位图（48dp 基准）
for pair in mdpi:48 hdpi:72 xhdpi:96 xxhdpi:144 xxxhdpi:192; do
    density="${pair%%:*}"
    size="${pair##*:}"
    dir="$res/mipmap-$density"
    render_png "$legacy_svg" "$size" "$dir/ic_launcher.png"
    render_png "$round_svg" "$size" "$dir/ic_launcher_round.png"
done

# 2. 预览渲染图
renders="$root/design/icons/final/renders"
for size in 512 48 29 24; do
    render_png "$legacy_svg" "$size" "$renders/onewake-icon-${size}.png"
done

# 3. 实寸对比预览（浅底 + 深底，同 design/icons/preview.png 的排版）
sheet_html="$work/preview.html"
cat > "$sheet_html" <<EOF
<!doctype html><meta charset="utf-8"><style>
body{margin:0;font:14px -apple-system,system-ui;background:#EDE3D6;color:#14110F}
.row{display:flex;align-items:flex-end;gap:28px;padding:22px 28px}
.dark{background:#0B0A09;color:#EDE3D6}
.col{display:flex;flex-direction:column;align-items:center;gap:8px}
img{display:block}
.lbl{font-size:12px;opacity:.7}
h3{margin:0 0 6px 28px;padding-top:18px;font-size:15px}
</style>
<h3>J · 独醒之眼（最终图标 · 圆角方形）</h3>
<div class="row">$(for s in 200 120 48 29 24; do printf '<div class="col"><img src="file://%s" width="%s"><span class="lbl">%s</span></div>' "$legacy_svg" "$s" "$s"; done)</div>
<div class="row dark">$(for s in 120 48 29 24; do printf '<div class="col"><img src="file://%s" width="%s"><span class="lbl">%s</span></div>' "$legacy_svg" "$s" "$s"; done)</div>
<h3>圆形兜底 · round</h3>
<div class="row">$(for s in 200 120 48 29 24; do printf '<div class="col"><img src="file://%s" width="%s"><span class="lbl">%s</span></div>' "$round_svg" "$s" "$s"; done)</div>
<div class="row dark">$(for s in 120 48 29 24; do printf '<div class="col"><img src="file://%s" width="%s"><span class="lbl">%s</span></div>' "$round_svg" "$s" "$s"; done)</div>
EOF
"$CHROME_BIN" --headless=new --disable-gpu --hide-scrollbars \
    --force-device-scale-factor=1 --window-size=1180,1040 \
    --screenshot="$root/design/icons/final/preview.png" "file://$sheet_html" >/dev/null 2>&1

echo "render-icons: 完成"
echo "  mipmaps: $res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher{,_round}.png"
echo "  renders: $renders/onewake-icon-{512,48,29,24}.png"
echo "  sheet:   $root/design/icons/final/preview.png"
