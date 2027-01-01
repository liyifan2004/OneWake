# OneWake · 独醒 —— 执行会话操作手册

**一句话**：只有你听得见的闹钟——只叫醒你，不吵醒任何人。

## 仓库地图

| 路径 | 内容 |
|---|---|
| `01`–`06` | 产品文档（定位、引擎规则、功能分层、竞品、待决策、Drift 存档） |
| `07-MVP规格.md` | **MVP 唯一事实源**。范围、数据模型、规则、UI、门禁、任务卡 |
| `design/icons/` | 图标源文件：候选 A/A-min/C、最终图标 `final/`（SVG 源与各尺寸渲染预览） |
| `core/` | 纯 Kotlin JVM：数据模型、唤醒引擎（纯函数 reducer）、闹钟仓库 |
| `app/` | Android：调度、路由检测、响铃服务、自动更新（`update/` 包）、Compose UI、自适应图标资源 |
| `scripts/gate.sh` | 一条命令跑完门禁（core 测试 → app 单测 → 截图基线回归 verifyRoborazziDebug → detekt/ktlint → assembleDebug → lintVitalRelease → 依赖方向与禁网） |
| `scripts/check-deps.sh` | 依赖方向与联网边界检查：联网调用仅允许在 `app/src/main/java/com/liyifan/onewake/update/` 包内 |
| `scripts/release.sh` | 本地发版：门禁 → assembleRelease → apksigner 校验，输出 APK 路径、SHA-256 与签名主体，并向根 `CHANGELOG.md` 前置版本条目 |
| `CHANGELOG.md` | 发版记录（最新在最上方），由 `scripts/release.sh` 前置 |
| `scripts/render-icons.sh` | 从 `design/icons/final/*.svg` 渲染 mipmap 与预览 PNG |

## 环境

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
# local.properties 需含：sdk.dir=/Users/liyifan/Library/Android/sdk
```

Gradle 8.14.9 / AGP 8.13.2 / Kotlin 2.4.21 / Compose BOM 2026.06.00；compileSdk 36、minSdk 26、targetSdk 36。

## 常用命令

```bash
./scripts/gate.sh                 # 门禁：core 测试 → app 单测 → 截图基线回归 verifyRoborazziDebug → detekt/ktlint → assembleDebug → lintVitalRelease → 依赖方向与禁网
./gradlew :core:test              # 只跑引擎单测
./gradlew :app:verifyRoborazziDebug  # 只跑截图基线回归
./gradlew :app:assembleDebug      # 出 debug APK
```

## 硬规则

1. **不改规格**。`07-MVP规格.md` 与 `01`–`06` 只读；有疑问就在汇报里提问，最多 3 个问题，问完停下等回复。
2. **不越范围**。规格 §1「不做」里的东西一律不碰；需要新功能先写进汇报。
3. **不出声**：任何路径都不得在非耳机路由下播放声音；每次开始输出前重新判定路由。
4. **联网仅限更新**：`INTERNET` 只供自动更新使用，联网调用只允许出现在 `app/src/main/java/com/liyifan/onewake/update/` 包内；不引入其他联网库。
5. **不碰别人的东西**：不动 `~/Projects` 下其他项目；**不动正在运行的模拟器**（不要 `adb install` / `adb shell` / kill emulator）。
6. **不新增第三方依赖**，除非规格里写了。
7. **不生成签名密钥**、不发版、不推送远端。
8. 红灯先行：先写失败的测试，再写实现。

## 汇报格式（每卡结束）

```
A 做了什么（关键文件）
B 门禁输出（最后 20 行）+ APK 路径（如有）
C 疑问 / 未决（最多 3 条）
D 截图路径（改了 UI 必须给）
```
