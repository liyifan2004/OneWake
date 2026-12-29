# 07 · MVP 规格（唯一事实源）

> 读者：主控与执行会话。用途：**MVP 的唯一基准**。执行会话只提问、不改规格；改规格由主控在架构会话里做。更新日期：2026-12-22。

## 0. 一句话

**只有你听得见的闹钟——只叫醒你，不吵醒任何人。** MVP 要证明两件事：只有你听得见；万一没听见，也一定叫得醒（或按你的选择绝不出声）。

## 1. 范围

### 做（MVP）

1. 多个闹钟：时间、开关、重复（每天 / 工作日 / 自选星期）、备注
2. 唤醒窗口：`T_start` + `T_deadline`（默认 +10 分钟，可调 0–30；0 = 无兜底）
3. 输出阶梯：耳机（有线 / 蓝牙 / USB）→ 震动 → 兜底扬声器（按模式）
4. 路由状态机：以**实际出声路由**为准；响铃中耳机断开 → 立即停声转震动
5. 确认：显式操作才算叫醒（默认长按 1 秒「我醒了」）
6. 三种模式：严格静音 / 兜底唤醒（默认）/ 自定义
7. 断连提醒：`T_start` 前窗口内耳机断开 → 震动一次 + 通知
8. 睡前状态卡：此刻耳机状态 + 将如何响 + 音量状态 + 「试跑」
9. 试跑：10 秒后按当前规则模拟一次（**试跑不触发兜底扬声器**）
10. 权限引导：精确闹钟、通知、电池优化白名单
11. 开机恢复闹钟登记
12. 事件记录：最近 200 条（JSON Lines），用于复盘与排错

### 不做（MVP 之后）

- 光唤醒（P1）、贪睡（P1，语义见 §4 Q5）、断连提醒的间隔重复（P1）、自定义铃声（P1）、事件历史页（P1）
- 蓝牙佩戴检测（P1，需耳机支持）
- Drift 线全部功能（P2）
- 联网、账号、云同步、统计、社交 —— **不做，且不得申请 INTERNET 权限**

## 2. 技术栈与模块

- 复用 OneFrame 的版本组合：Gradle 8.14.9、AGP 8.13.2、Kotlin 2.4.21、Compose BOM 2026.06.00；`compileSdk 36`、`minSdk 26`、`targetSdk 36`
- **`:core`** —— 纯 Kotlin JVM 模块，**禁止任何 Android 依赖**。放：数据模型、唤醒引擎（纯函数 reducer）、规则、闹钟仓库接口 + JSON 文件实现、时钟抽象
- **`:app`** —— Android 层。放：AlarmManager 调度、路由检测、响铃前台服务、通知、Compose UI、权限引导
- 依赖方向只有一条：`:app → :core`（门禁脚本强制）
- 包名 / applicationId：`com.liyifan.onewake`
- 持久化：`filesDir/alarms.json`（kotlinx.serialization，临时文件 + 原子 rename）；事件记录 `filesDir/events.log`（JSON Lines，超过 200 行轮转）

## 3. 数据模型（core）

```kotlin
enum class Mode { STRICT_SILENT, FALLBACK, CUSTOM }
enum class OutputChannel { NONE, VIBRATE, HEADPHONE, SPEAKER }   // LIGHT 预留，MVP 不启用
enum class RouteState { HEADPHONE, SPEAKER }                     // 以实际出声路由为准
enum class ConfirmMethod { LONG_PRESS_1S, UNLOCK_SWIPE, SHAKE }  // MVP 只实现 LONG_PRESS_1S

data class Alarm(
  val id: String, val hour: Int, val minute: Int,
  val days: Set<DayOfWeek>,            // 空集 = 仅一次
  val enabled: Boolean, val label: String,
  val mode: Mode,
  val deadlineMinutes: Int,            // 0..30，0 = 无兜底
  val autoResumeHeadphone: Boolean,    // 响铃中重连是否切回耳机
  val disconnectAlertEnabled: Boolean,
  val disconnectAlertWindowMinutes: Int, // 默认 30
  val disconnectAlertDebounceSeconds: Int, // 默认 10
  val autoVolume: Boolean,             // 响铃前把闹钟音量提到安全值
)
```

模式与参数的关系：`STRICT_SILENT` 忽略 `deadlineMinutes`（永不扬声器）；`FALLBACK` 用默认 10 分钟；`CUSTOM` 展开全部参数。

## 4. 规则（与 `02-唤醒引擎与规则.md` 一致，MVP 取值已定）

- **R1** 确认是唯一终止条件。
- **R2** 到 `T_deadline` 仍未确认 → 升级扬声器（耳机响过不算成功）。
- **R3** 严格静音模式永不扬声器。
- **R4** 断连提醒：仅在 `[T_start − 30 分钟, T_start]` 内；断开**持续 10 秒**才触发；**MVP 只震一次**；触发后写事件 + 发通知。
- **R5** 闹钟走 `STREAM_ALARM`；若当前闹钟音量低于安全值（60%）且 `autoVolume = true`，响铃前调到 60%，并在状态卡标注「已自动调高」。
- **R6** 确认方式默认长按 1 秒；其余方式 P1。
- **R7** 任何确认立即停止全部输出并取消已排期的兜底。
- **R8** 确认只在 `RINGING` 阶段生效；`ARMED` 阶段的 Confirm 一律忽略（想提前取消请用「关闭闹钟」，那是 Disarm 不是 Confirm）。
- **R9（2026-12-29 修订）** 兜底阶段若耳机重新连接，**立即切回耳机输出**（停止外放）；耳机再次断开则回到外放。兜底只由确认终止。理由：外放已击穿「不吵到别人」的承诺，用户主动戴上耳机说明已清醒。
- **R10** 兜底阶段必须把输出**显式路由到内置扬声器**（`setPreferredDevice`），即使耳机仍连接——否则系统会把兜底铃声送进耳机，兜底就失效了。
- **R11** 耳机通道同样必须**绑定设备**：`setPreferredDevice(命中的耳机设备)`，并在开始播放后校验 `getRoutedDevice()` 仍是耳机；不是耳机就立即停声转震动（与 R10 对称）。只判断「设备列表里有耳机」不够。
- **R12** 响铃会话必须**可恢复**：会话状态（alarmId、`T_start`、断连已提醒标记）要持久化；进程被杀后收到 `Deadline` 也必须按该闹钟配置兜底，不能静默丢弃。
- **R13** 常规刷新（`onResume`、路由广播、列表变更）**不得取消或改排正在响铃闹钟的 deadline**；下一次重复登记在 `Start` 时就完成，不依赖确认结果。
- **R14** 缺少 `POST_NOTIFICATIONS` 时**必须仍有确认入口**（由服务直接拉起响铃页），否则 R1 无处落地。
- **R15** `ACTION_AUDIO_BECOMING_NOISY` 在兜底阶段**不得停掉扬声器输出**（R9 的实现细则）。

### 已定决策（Q1–Q9，2026-12-22 由主控拍板）

| Q | 决策 |
|---|---|
| Q1 确认门槛 | 默认长按 1 秒「我醒了」；解锁滑动 / 晃动留到 P1 |
| Q2 `T_deadline` | 默认 10 分钟，可调 0–30，0 = 无兜底 |
| Q3 断连提醒默认值 | 窗口 30 分钟、防抖 10 秒、只震一次 |
| Q4 响铃中重连 | 默认自动切回耳机（可关） |
| Q5 贪睡 | MVP 不做。语义先定死：贪睡 = 延后型确认——立即终止输出，`T_start` 顺延，`T_deadline` 相对新 `T_start` 重算 |
| Q6 重复 | 每天 / 工作日 / 自选星期；不做节假日日历 |
| Q7 铃声 | 内置：系统默认闹铃 URI + 一个内置渐强音；自定义铃声 P1 |
| Q8 音量 | 见 R5 |
| Q9 光唤醒 | P1；提前量 L 默认 10 分钟（届时再定） |

## 5. 引擎契约（core）

唤醒引擎是**纯函数 reducer**，无 Android 依赖、无时间来源依赖：

```kotlin
fun reduce(state: SessionState, event: EngineEvent): Pair<SessionState, List<EngineEffect>>
```

- `EngineEvent`：`Arm(alarm)` / `Disarm` / `RouteChanged(route)` / `Start`（到 `T_start`）/ `Deadline`（到 `T_deadline`）/ `Confirm(method, holdMillis)` / `AlertWindowOpened` / `AlertWindowClosed` / `DisconnectDebounceElapsed`
  - 后三个事件是 M1 实现时为让 R4（断连提醒）与 R6（长按防误触）能在纯引擎里被测试而加的，**已认可**（2026-12-22）
- `EngineEffect`：`StartOutput(channel)` / `StopOutput` / `DisconnectAlert` / `Log(event)` / `CancelDeadline`
- **R1–R10 每条规则至少一个具名单元测试**；边界用例 E1–E14 中可纯逻辑验证的（E1、E2、E3、E9、E10、E11、E13、E14）必须有测试
- 引擎不得直接读系统时间或音频状态，一律由事件喂入
- 事件记录轮转语义：始终只保留最新 200 行（原子重写，丢弃最旧），不另存备份文件

## 6. 平台层（app）

- **调度**：`AlarmManager.setExactAndAllowWhileIdle` 分别登记 `T_start` 与 `T_deadline`；`SCHEDULE_EXACT_ALARM` 权限缺失时降级为 `setWindow` 并在状态卡提示
- **路由检测**：`AudioManager.getDevices(GET_DEVICES_OUTPUTS)` 判定耳机设备（有线 / 蓝牙 A2DP / USB）；**以实际设备列表为准，不看连接状态**；`ACTION_HEADSET_PLUG`、`ACTION_AUDIO_BECOMING_NOISY`、蓝牙 A2DP 连接状态广播（Android 12+ 需 `BLUETOOTH_CONNECT`）
- **响铃**：前台服务（`mediaPlayback`）+ `MediaPlayer`（`USAGE_ALARM`）；**每次开始输出前重新判定路由**，若非耳机则转震动，绝不外放；`ACTION_AUDIO_BECOMING_NOISY` 立即停声；兜底阶段按 R10 显式路由到内置扬声器
- **响铃页**：全屏通知（full-screen intent）+ 锁屏可见 Activity
- **断连提醒**：manifest receiver 收到断开 → 10 秒后复查 → 仍在窗口内且仍未连接 → 震动一次 + 通知
- **开机恢复**：`BOOT_COMPLETED` 重排所有启用的闹钟；另需注册 `ACTION_TIMEZONE_CHANGED`、`ACTION_TIME_CHANGED`、`ACTION_MY_PACKAGE_REPLACED` 触发重排
- **前台服务**：所有路径必须先 `startForeground()` 再决定是否 `stopSelf()`（否则 Android 8+ 抛 `ForegroundServiceDidNotStartInTimeException`）
- **断连提醒**：「只震一次」必须按 alarmId 持久化已提醒标记，不能只靠内存里的引擎状态
- **无通知权限**：按 R14 由服务直接拉起响铃页
- **权限**：`SCHEDULE_EXACT_ALARM`、`POST_NOTIFICATIONS`、`VIBRATE`、`RECEIVE_BOOT_COMPLETED`、`WAKE_LOCK`、`FOREGROUND_SERVICE(+mediaPlayback)`、`BLUETOOTH_CONNECT`、`MODIFY_AUDIO_SETTINGS`、`USE_FULL_SCREEN_INTENT`、`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`（后两项为 M6 新增，只读系统白名单、不联网）；**禁止 INTERNET**

## 7. UI 与文案（文案待用户审）

1. **首页 · 闹钟列表**：每条显示时间、重复、模式、当前生效规则一句话（如「耳机响 · 8:10 兜底」）；右下「+」
2. **编辑闹钟**：时间、重复、模式三选一、进阶折叠（兜底分钟、重连切回、断连提醒开关/窗口/防抖、自动调音量）
3. **睡前状态卡**（首页顶部）：
   - 「耳机已连接 ✓ → 将在耳机中响铃，8:10 仍未确认则扬声器兜底」
   - 「耳机未连接 → 只震动，不出声（8:10 兜底）」 / 严格静音：「只震动，永不出声」
   - 音量行：「闹钟音量 40%（将自动调高到 60%）」或「闹钟音量 80% ✓」
   - 按钮：「试跑」
4. **响铃页**：大字时间 + 通道提示（「正在耳机中响铃」/「未连接耳机，只震动」/「兜底：扬声器响铃」）+ 大按钮「我醒了」+ 提示「长按 1 秒」
5. **权限引导页**：逐项说明 + 「去设置」按钮
6. **试跑**：按钮后 10 秒倒计时，规则同真响铃，但不触发兜底扬声器；页面明示「试跑不会外放兜底」

设计方向：夜间使用为主 → 默认深色、暖色强调、大字号、低对比装饰；克制，不做花哨动效。

### 7.1 补充约定（2026-12-22，M2 验收后由主控补）

- **通知动作**：只保留「我醒了」（打开响铃页）。**不在通知里提供「关闭闹钟」**——响铃中误触会静默撤防。
- **响铃页次要动作**：「关闭并停用此闹钟」（Disarm），文案必须含“停用”二字。
- **确认后**：重复闹钟重排下一次；仅一次闹钟自动停用。
- **列表页规则文案用条件句**（如「有耳机则耳机响 · 7:40 兜底」「无耳机只震动 · 7:40 兜底」），不得暗示此刻已连耳机；实时路由只由睡前状态卡呈现。
- **单位必须正确**：断连防抖的单位是「秒」，不是「分钟」（M2 截图里写成了“10 分钟”，M3 修）。
- **内置渐强音**归入 M3（Q7 补齐）。

### 7.2 M6 决策（2026-12-22，主控拍板）

- **显示设备名**：状态卡与响铃页显示当前耳机设备名（如「耳机已连接 ✓（AirPods）」），让用户能确认声音会进哪里。
- **蓝牙音箱开关**：进阶设置新增「把蓝牙音频设备当作音箱」，**默认关**。开启后蓝牙 A2DP / BLE 设备一律按未连接耳机处理（只震动，不出声）。默认关是为了保住蓝牙耳机这个主场景；音箱风险靠设备名可见 + 开关兜底。
- **权限引导补两项**：全屏通知（Android 14+ `USE_FULL_SCREEN_INTENT`）、电池优化白名单（用 `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` 带包名，并显示当前状态）。
- **试跑生命周期**：进入后台（`onStop`）即停止；试跑引起的音量调高在结束时恢复原值。
- **存储损坏恢复**：`alarms.json` 损坏时隔离为 `alarms.json.corrupt-<时间戳>`，界面提供「重置数据」入口；保存前保留上一份可用备份。
- **旋转不丢状态**：当前页面与编辑草稿在配置变更后保留（`rememberSaveable` / ViewModel）。
- **事件页可读性**：显示闹钟的「时间 + 备注」而非 UUID；试跑事件类型补本地化映射。
- **写入串行化**：仓库与事件日志的写入加互斥锁，临时文件名带唯一后缀。
- **暂不做**：首页感知「正在响铃」（响铃页已能由服务直接拉起）→ Backlog。

### 7.4 界面减字（2026-12-28，用户反馈截图文字太多）

原则：

1. **同一件事只说一遍**：列表卡不再重复状态卡里的规则句。
2. **能用短词 / 芯片就不用句子**：每条文案 ≤ 12 字（时间与备注除外）。
3. **说明性长句折叠**：风险与原理说明压成一行小字。
4. **必要信息不许删**：兜底时刻、是否永不外放、音量将调高、试跑不外放兜底。

| 位置 | 现在 | 改成 |
|---|---|---|
| 状态卡规则句 | 「耳机已连接 ✓（AirPods）→ 将在耳机中响铃，7:40 仍未确认则扬声器兜底」 | 芯片行：`耳机 · AirPods` `兜底 7:40` `音量 40→60%` |
| 状态卡标题 | 「睡前状态」+「下一个闹钟 07:30 · 起床」 | 标题「睡前状态」；正文首行「07:30 起床」，次行小字「工作日」 |
| 状态卡未连耳机 | 「耳机未连接 → 只震动，不出声（7:40 兜底）」 | 芯片：`未连耳机 · 只震动` `兜底 7:40` |
| 状态卡严格静音 | 「…永不出声」 | 芯片：`永不外放` |
| 列表卡 | 4 行（时间 / 备注 / 重复·模式 / 规则句） | 3 行：时间 / 备注 /「工作日 · 7:40 兜底」（严格静音「周一三五 · 永不外放」；无兜底「仅一次 · 无兜底」），去掉模式名与条件句 |
| 权限页 | 「精确闹钟：用于准点触发闹钟；未授予时降级为窗口闹钟。」 | 标题 + 一行短说明：精确闹钟 / 准点响铃；通知 / 响铃与提醒；蓝牙耳机 / 识别耳机；全屏通知 / 锁屏弹窗；后台运行 / 不被系统杀掉 |
| 编辑页光唤醒说明 | 耗电与 OLED 烧屏长句 | 一行小字「更耗电 · 屏幕需朝上」 |
| 响铃页、事件记录页 | — | 不动 |

## 8. 门禁（一条命令）

`./scripts/gate.sh` 依次执行并在任一步失败时退出非 0：

1. `./gradlew :core:test`（引擎与规则单测）
2. `./gradlew :app:testDebugUnitTest`
3. `./gradlew detekt ktlintCheck`
4. `./gradlew :app:assembleDebug`
5. `scripts/check-deps.sh`：`core` 不得出现 `android.*` 依赖；`INTERNET` 权限允许，但**联网调用只允许出现在 `app/src/main/java/com/liyifan/onewake/update/` 包内**（自动更新用，见 §13）

**门禁必须证明能失败**：M1 里先故意写坏一条断言，确认门禁变红，再恢复。

## 9. 待真机验证（无法在 CI / 模拟器外验证，留给用户）

1. 精确闹钟在目标 ROM 上是否准时（国产 ROM 后台限制）
2. 蓝牙「已连接但路由不在耳机」的真实表现
3. 响铃中拔出有线耳机 / 蓝牙断开的广播时延
4. 音量自动调高是否被系统拦截
5. 锁屏 full-screen intent 是否正常弹出

## 10. 任务卡划分（每卡一会话）

| 卡 | 内容 | 完成标志 |
|---|---|---|
| M1 | 脚手架 + `:core` 引擎 + 单测 + 门禁脚本（含一次故意变红） | `./scripts/gate.sh` 通过并输出 APK 路径 |
| M2 | 平台层（调度 / 路由 / 响铃服务 / 兜底 / 确认 / 断连提醒 / 开机恢复）+ 列表、编辑、响铃页 | 同上 + 可手动跑通一次响铃 |
| M3 | 睡前状态卡 + 试跑 + 权限引导完善 + 事件记录查看 + 内置渐强音 + §7.1 文案与单位修正 + Roborazzi 截图 | 截图路径交主控看图 |
| M4 | 独立评审（只读，不看过程） | 问题清单（已归档到 `08-评审-M4-2026-12-22.md`） |
| M5 | 修评审的阻断 + 高危项（08 的 1–9、11、14、15、23、24），落地 R11–R15 | 门禁全绿 + 每条修复有对应测试或说明 |
| M6 | 修评审的中危项（08 的 10、12、13、16、17、18、19、20） | 同上 |
| M7 | 图标（自适应图标资源）+ 发版流水线（keystore、release.sh、版本号） | 门禁全绿 + release APK 产出 |
| M8 | 光唤醒 + 贪睡 | 同上 + 截图 |
| M9 | 断连提醒间隔重复 + 自定义铃声 + 首页感知「正在响铃」+ 事件历史页 | 同上 + 截图 |

## 11. 图标与发版（2026-12-24）

### 11.1 图标

- 源文件：`design/icons/`（三款候选 + `preview.png` 实寸对比：200 / 120 / 48 / 29 / 24px，浅底与深底）
- **采用候选 A「耳机闹钟」**（头梁 + 两只耳罩 + 表盘 + 指针 + 两条腿）：唯一在 24px 仍能读出「耳机 + 闹钟」的方案
  - A-min 更干净，但小尺寸容易被读成音箱 / 相机；C（同心环）语义最弱，像靶子
- 颜色：背景 `#14110F`，主色 `#F2B36B`，指针 `#EDE3D6`
- 实现要求：Android 自适应图标（前景 vector + 纯色背景），前景内容收进 108dp 画布的 66dp 安全区；同时提供 legacy / round 兜底；24px 轮廓不散这条结论必须保持；实现时可整体加粗约 15%

### 11.2 发版

- 版本号：`appVersionName` 放 `gradle/libs.versions.toml`（唯一来源），`appVersionCode` 常量在 `app/build.gradle.kts`
- 签名：`keystore/onewake-release.jks` + `keystore.properties`（均在 `.gitignore`）
- `scripts/release.sh <x.y.z> "<说明>"`：**只做本地构建 + 签名 + 校验**（跑门禁、`assembleRelease`、输出 APK 路径与签名信息），**不推送远端、不建 GitHub Release**——那一步需要用户明确点头
- `versionCode` 手工递增（常量在 `app/build.gradle.kts`），不自动写回
- `release.sh` 每次运行向仓库根 `CHANGELOG.md` **前置**一条 `## <版本> — <日期>` + 说明（最新在最上方；M8 已实现追加，M9 改为前置）
- release 校验（签名有效、版本号一致）只作为 `release.sh` 的强制步骤，**不进 `scripts/gate.sh`**，避免日常门禁变慢
- **发布（需远端）**：远端已建 `liyifan2004/OneWake`（公开，2026-12-28 建仓，v0.2.0 已发布）。发布步骤：`git push` main 与 tag → `gh release create v<版本> app/build/outputs/apk/release/app-release.apk --title "v<版本>" --notes "<中文说明>"`；资产名固定 `app-release.apk`（自动更新按此名拼 URL，见 §13.2）

## 12. P1 功能规格（2026-12-24）

### 12.1 光唤醒（M8）

- **定位**：输出阶梯的最低一档，**不发出任何声音**。`T_start` 前 L 分钟开始，屏幕自动亮起并从黑渐亮到暖白。
- **开关与参数**：每个闹钟一个开关「光唤醒」，**默认关**；提前量 L ∈ {0=关, 5, 10, 15, 20} 分钟，默认 10。
- **行为**
  1. `T_start − L` 由 AlarmManager 触发，启动光唤醒页（锁屏可见、`setTurnScreenOn`、全屏沉浸）。
  2. 背景色从 `#000000` 渐变到暖白 `#FFF1DC`；窗口亮度（`screenBrightness`）从 0.02f 渐变到 1.0f，**不改系统亮度**。
  3. 曲线：前 3 秒升到 8%，之后缓入到 `T_start` 时 100%。曲线是 core 里的纯函数 `LightRamp.progress(elapsedMillis, totalMillis)`，必须有单测（0、边界、超界、L=0）。
  4. 到 `T_start`：光唤醒页**不关闭**，直接作为响铃页背景（避免屏幕突然变黑），响铃通道按 R1–R15 正常进行。
  5. 确认或贪睡后立即结束并交还系统熄屏。
  6. 光不改变任何时间点：断连提醒、兜底、确认规则与光无关。
- **约束**：L ≤ 20 分钟；页面提示「请将手机屏幕朝上放置」；开关说明里写明耗电与 OLED 烧屏风险。
- **待真机验证**：锁屏亮屏是否被 ROM 拦截、渐变是否平滑、耗电。

### 12.2 贪睡（M8）

- **语义**（2026-12-20 已定，2026-12-24 细化）：贪睡 = **延后型确认**——立即终止当前全部输出并取消本次兜底；新 `T_start` = **点击时刻 + N 分钟**（不是旧 `T_start` + N）；`T_deadline` 相对新 `T_start` 重算（沿用该闹钟的兜底分钟）；断连提醒窗口随之重算。
- **参数**：N 默认 5 分钟，可调 1–20；贪睡次数上限 M 默认 3，可调 0–10，0 = 不显示贪睡按钮。
- 到达上限后贪睡按钮消失，只剩「我醒了」。
- 严格静音模式下贪睡同样有效。
- **UI**：响铃页次要按钮「再睡 N 分钟」，**单击**即可（它不撤防，只延后）；与「关闭并停用此闹钟」明确区分。
- **事件**：`SNOOZED`（次数、新 `T_start`）。
- **测试**：core 纯函数覆盖顺延、deadline 重算、上限、下限、严格静音、兜底取消。

### 12.3 M9 项

- **断连提醒间隔重复**：可选「每 N 分钟重复」（N 默认 5，可调 1–15），直到 `T_start` 或耳机重连；已提醒标记仍按 alarmId 持久化，周期到点才重置。
- **自定义铃声**：系统铃声选择器（`RingtoneManager.ACTION_RINGTONE_PICKER`，`TYPE_ALARM`），存 URI；读取失败回退内置渐强音。
- **首页感知「正在响铃」**：首页顶部显示「正在响铃」卡 + 长按 1 秒「我醒了」。
- **事件记录**：按闹钟筛选 + 「清空记录」。
- **补图**：新增一张「光唤醒承接的响铃页 + 贪睡按钮」亮底截图，确认贪睡按钮在暖白背景上可读（M8 的亮底截图夹具没开贪睡，缺这一格）。

## 13. 自动更新（2026-12-28）

### 13.1 目标与范围

- 目标：用户随时拿到最新版测试，不必手动找 APK。
- 更新源：GitHub Releases（`liyifan2004/OneWake`，公开仓库），**不用 REST API、不用 token**。
- 范围：检查 → 下载（断点续传）→ 两级校验 → 安装（未知来源引导 + 返回续装）→ 提示层（横幅 + 就绪弹层）。
- 不做：离线模式、通知动作接收器（失败重试放在横幅上）。

### 13.2 版本契约

- `versionName` 唯一来源 `gradle/libs.versions.toml` 的 `appVersionName`；`versionCode` 在 `app/build.gradle.kts`，严格递增
- Release tag = `v<versionName>`；资产固定名 `app-release.apk`；同一把 release 密钥签名
- 版本比较：去 `v` 前缀，3 段数字逐位比较；解析失败视为不是新版本；预发布后缀忽略

### 13.3 检查

- `GET https://github.com/liyifan2004/OneWake/releases/latest`，**不跟随重定向**，只读 302 `Location` 里的 `/releases/tag/<tag>`；404 或无 tag = 尚无发布
- 超时：连接 10s / 读取 15s；带 User-Agent
- 时机：前台 60s 节流；WorkManager 周期 6h（首次延迟 15min，CONNECTED，UPDATE）；设置卡「软件更新」手动检查
- `skippedVersion` 持久化：自动检查尊重它，手动检查清除它；「稍后」24h 后再提醒

### 13.4 状态与提示

- 状态：IDLE / AVAILABLE / DOWNLOADING / WAITING_WIFI / READY / ERROR
- 提示：全局横幅（发现 / 下载中 / 等待 Wi-Fi / 错误 / 就绪）；**响铃中不弹模态**（响铃页优先）
- 就绪弹层：主操作「立即更新」或「去开启安装权限」，次操作「稍后」，文字按钮「忽略此版本」（需二次确认）
- 三个语义分开持久化：稍后（24h）/ 忽略此版本 / 取消下载（同版本自动检查不再下载）

### 13.5 下载

- 不计费网络立即下载到 `filesDir/updates/`；计费网络只登记等待 Wi-Fi（UNMETERED 约束），用户可确认后用移动网络下载
- WorkManager 唯一任务名：下载 `update_pending_download`、周期检查 `update_periodic_check`；退避指数 10min；重试上限 3 次
- CoroutineWorker + 前台服务（`FOREGROUND_SERVICE_TYPE_DATA_SYNC`）+ 独立通知 ID；进度节流 ≥1% 或 ≥1s
- 断点续传三件套：以临时文件长度为准；`Range: bytes=<已下>-` + `If-Range`（ETag 优先）；响应分类 206 追加 / 200 重写 / 416 直接校验 / 412 从头重下（只允许重启一次）
- 超时：连接 30s / 读取 60s；单次内重试最多 4 次
- 取消或失败保留临时文件；只有校验失败才删

### 13.6 校验（两级：下载完成 + 安装前）

1. 非空；2. `getPackageArchiveInfo` 可解析；3. 包名一致；4. `versionCode` 严格大于当前；5. `versionName` 等于 tag 版本；6. 签名证书 SHA-256 集合与已安装应用完全一致
- 就绪标记：`state=VERIFIED` + 文件长度 + 修改时间；安装前要求标记与文件一致

### 13.7 安装

- `canRequestPackageInstalls()`；未授权跳 `ACTION_MANAGE_UNKNOWN_APP_SOURCES`（带 package URI），记录 `pending_install`，返回后自动续装
- `FileProvider`（`${applicationId}.fileprovider`）只暴露 `updates/` 目录；安装前用 canonical 路径断言文件在该目录内
- `ACTION_VIEW` + `application/vnd.android.package-archive` + `FLAG_GRANT_READ_URI_PERMISSION` + `FLAG_ACTIVITY_NEW_TASK` + clipData；`AtomicBoolean` 防重入

### 13.8 权限与门禁

- 新增权限：`INTERNET`、`FOREGROUND_SERVICE_DATA_SYNC`、`REQUEST_INSTALL_PACKAGES`
- 门禁见 §8 第 5 条：`INTERNET` 允许，但联网调用只允许在 `app/src/main/java/com/liyifan/onewake/update/` 包内
- 通知：Android 13+ 需 `POST_NOTIFICATIONS`（已有）；未授权时横幅给「开启通知」引导，下载继续

### 13.9 错误分级

- 可重试：网络不可用、超时、连接失败、下载失败、HTTP 408/429/5xx、APK 空
- 永久不重试：403/404、重定向缺失/过多/非法
- 安装不兼容：包不可解析、包名不匹配、versionCode 不够新、versionName 不匹配、签名不一致 → 后台自动下载静默清理，手动检查给中性提示

### 13.10 验收

- 纯函数单测：版本比较、响应分类、续传头、错误分级与重试判定、提示策略（稍后/忽略/取消）、通知准入与节流
- 真机 / 模拟器：检查 → Wi-Fi 自动下载 → 就绪 → 跳授权 → 返回续装 → 系统安装器；断网重试；取消后自动检查跳过；**从 v0.2.0 升到 v0.3.0 的真实升级**
- 截图：横幅五种状态（深色）；设置卡状态
