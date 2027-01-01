module: app/
level: L2
parent: ../CLAUDE.md

members:
  build.gradle.kts: Android 应用模块构建（applicationId com.liyifan.onewake，compileSdk 36，minSdk 26，targetSdk 36），versionName 取 libs.versions.appVersionName、versionCode 为 appVersionCode 常量，release 签名读 keystore.properties，依赖 :core、Compose 与 WorkManager 2.9.1，启用 Roborazzi（截图测试仅 Roborazzi 任务执行 ui/screenshots 包）
  src/main/AndroidManifest.xml: 应用清单，声明 14 项权限（含 INTERNET、FOREGROUND_SERVICE_DATA_SYNC、REQUEST_INSTALL_PACKAGES、REQUEST_IGNORE_BATTERY_OPTIMIZATIONS）、icon/roundIcon 指向自适应图标、MainActivity、RingActivity、AlarmRingingService、dataSync 类型的 WorkManager SystemForegroundService、移除 WorkManager 默认初始化条目的 InitializationProvider 合并节点、只暴露 filesDir/updates 的 FileProvider 与四个 Receiver（系统重排含开机/时区/时间/应用更新四类广播）
  src/main/java/com/liyifan/onewake/AppContainer.kt: OneWakeApplication（实现 Configuration.Provider 支持 WorkManager 按需初始化）与 Context.appContainer() 依赖容器，持有闹钟仓库、事件记录、会话存储、光唤醒会话存储（light_wake_session.json）、响铃页最小化标记 ringingMinimized、调度器（读取贪睡顺延与响铃会话，ringingAlarmIds 跳过全部并发响铃闹钟）、响铃会话恢复守卫 ringingRecovery、路由检测器、前景追踪器、通知助手、光唤醒通知器、光唤醒会话协调器 lightWake 与自动更新状态存储/文件/校验器/下载器/管理器；Application 启动时登记 Activity 生命周期回调驱动前景追踪与 update_periodic_check 周期任务
  src/main/java/com/liyifan/onewake/MainActivity.kt: 入口 Activity，OneWakeViewModel 持有页面/闹钟/存储错误与 alarmsVersion，启动与 onResume 经 ringingRecovery 丢弃过期会话并为时效内会话发送 ACTION_SERVICE_RESUME 真正恢复响铃，onNewIntent 收到 EXTRA_NAVIGATE_HOME 时从任意页面回到首页（响铃页最小化落点，companion homeIntent 构造该意图），闹钟增删改与重置广播 ACTION_ALARMS_CHANGED；Compose 页面切换（首页/编辑/权限/事件/设置/试跑，OneWakePageTransition 300ms 滑动转场按层级前进或反向；权限与事件记录携带来源，返回回到首页或设置页）、底部浮层队列（AppOverlays：BottomOverlayHost 承载更新横幅 AnimatedVisibility 250ms 上滑淡入淡出与设置/编辑/权限/事件页 LightWakeStatusBar 及 RingingStatusBar 响铃状态条；onSizeChanged 实测横幅高度作滚动页 bottomContentInset（只追加末尾内边距，不重排可见内容）；首页预留 HOME_FAB_CLEARANCE 88dp 避让新建按钮；READY 就绪弹层独立模态）、耳机设备名与蓝牙作音箱路由刷新、光唤醒会话 StateFlow 驱动首页「光唤醒中 · 还有 N 分钟响铃」状态卡与「回到光唤醒」「停止光唤醒」入口、MainActivity 窗口按光唤醒进度持续渐升亮度并在结束/停止时恢复、闹钟增删改时通知 LightWakeController 停止或按新时间重算（关闭闹钟立即停止）、首页正在响铃卡读全部并发会话（合并附加响铃闹钟与全部确认，主闹钟为最早开始会话，输出通道只读会话 activeChannel 真源，未知按 OutputChannel.NONE 交 UI 保守呈现，发送 Confirm/Snooze/Disarm/ConfirmAll 后立即 refreshTick 重查并在无会话时清除界面）、进入首页、onResume 与路由/响铃广播只触发 refreshTick 重查、事件记录清空刷新、损坏重置、五项权限状态与必需项缺失计数（不含可选蓝牙；通知状态读 readNotificationPermissionStatus，系统通知总开关或闹钟响铃渠道关闭时权限页说明为「系统通知已关闭」且首页告警并给修复入口）、去设置回退（通知可运行时请求则弹授权框，永久拒绝与运行时被拒回调直达 ACTION_APP_NOTIFICATION_SETTINGS；蓝牙永久拒绝回退应用详情）、设置页权限/事件直达与 GitHub 来源用系统浏览器 ACTION_VIEW 打开、更新动作回调（检查/下载/取消/流量下载/重试/安装/稍后/忽略此版本）、onResume 调 UpdateManager.onAppForeground
  src/main/java/com/liyifan/onewake/RingWindowPresenter.kt: 响铃与光唤醒页窗口呈现执行器（O_MR1 前后锁屏显示与点亮标志、沉浸式系统栏、响铃页常亮标志同步与释放、亮色/深色窗口底色），由 RingActivity 持有
  src/main/java/com/liyifan/onewake/RingActivity.kt: 锁屏可见的响铃与光唤醒宿主：创建、复用 Intent 与 onResume 时调用 setShowWhenLocked(true) 与 setTurnScreenOn(true)（低版本窗口标志）确保熄屏点亮与锁屏显示；响铃页全通道持有窗口 FLAG_KEEP_SCREEN_ON 并在确认/贪睡/停用/离开后移除；系统返回最小化到首页并通知服务；光唤醒转响铃背景层 RingingScreenBackground 常驻不参与透明度动画且窗口底色跟随当前模式；onNewIntent 完整重置全部会话状态后按新 Intent 重建；按 WakeSessionStore 全部并发会话合并展示（最早开始会话为主闹钟，附加闹钟列出并支持长按 1 秒「全部确认」，确认主闹钟后自动切换到下一条）；光唤醒页以 LightWakeController 的持久化会话为真源，光唤醒会话结束或校验为空时先读响铃会话真源、已到达响铃则原地转入响铃态不结束页面，onNewIntent 不覆盖启动 Intent 且同闹钟 OPEN_RING 保留亮色背景，离开/返回不结束会话与通知，ticker 在宽限期终点超时写 LIGHT_WAKE_ENDED（超时未响铃）并退出，监听 ACTION_ALARMS_CHANGED 与 onResume 重新校验发现闹钟停用/删除/关闭光唤醒立即退出；光唤醒页全屏浅色深字、窗口亮度从当前系统亮度渐升到 1.0（失败显示提示）、「回到闹钟」入口与长按 1 秒「停止光唤醒」，T_start 后不关闭直接承接响铃页；兜底外放秒数从对应会话读取服务层记录的首次外放时间戳
  src/main/java/com/liyifan/onewake/TrialRoute.kt: 试跑页宿主，倒计时与试跑阶段监听路由广播刷新预测通道并转交 TrialSession，倒计时 10 秒后进入试跑、试跑 10 秒后自动结束，ON_STOP 进入后台即停止并返回，按阶段渲染 TrialScreen
  src/main/java/com/liyifan/onewake/TrialSession.kt: 试跑会话状态持有者，10 秒倒计时后用严格静音引擎模拟输出并暴露当前路由对应的预测通道（耳机响/只震动），结束/后台停止/清理时停止输出并恢复被调高的音量
  src/main/java/com/liyifan/onewake/platform/AlarmIntents.kt: 闹钟、光唤醒与服务动作常量（含 ACTION_SERVICE_SNOOZE、ACTION_SERVICE_RESUME、ACTION_SERVICE_CONFIRM_ALL、ACTION_SERVICE_RING_MINIMIZED、ACTION_ALARMS_CHANGED、ACTION_OPEN_LIGHT_WAKE、ACTION_STOP_LIGHT_WAKE、ACTION_LIGHT_WAKE_TICK）、extra 键（含 EXTRA_RINGING_ALARM_IDS、EXTRA_NAVIGATE_HOME）与 PendingIntent/ringingServiceIntent 工厂（含 lightWakePendingIntent 与全屏/静默通知用 Activity 入口；停止与分钟刷新 PendingIntent 由 LightWakeControlIntents 提供）
  src/main/java/com/liyifan/onewake/platform/AlarmScheduler.kt: AlarmManager 调度器，登记 T_start/T_deadline/光唤醒入口（T_start − L，触发时刻已过去时不登记以避免每次刷新立即重复拉起），常规刷新通过 ringingAlarmIds 跳过全部正在响铃闹钟并保护其 deadline（R13）、保留贪睡顺延的 T_start（不重复登记光唤醒），按顺延时刻重算 deadline；导出 scheduleAlarmTrigger 供 LightWakeTickScheduler 复用
  src/main/java/com/liyifan/onewake/platform/OutputRouteClassifier.kt: 以输出设备类型集合判定 HEADPHONE/SPEAKER、定位耳机设备与校验 routedDevice 类型的纯规则，支持蓝牙设备按音箱处理
  src/main/java/com/liyifan/onewake/platform/RouteDetector.kt: 每次查询 GET_DEVICES_OUTPUTS 的实际路由检测器，返回内置扬声器、耳机设备与耳机设备名，支持蓝牙作音箱开关
  src/main/java/com/liyifan/onewake/platform/SpeakerRouteSelector.kt: R10 纯规则，在输出设备列表中定位内置扬声器下标
  src/main/java/com/liyifan/onewake/platform/NoisyPolicy.kt: R15 纯规则，becoming noisy 广播仅在耳机通道停声
  src/main/java/com/liyifan/onewake/platform/Vibrations.kt: 一次性震动与震动器获取封装
  src/main/java/com/liyifan/onewake/platform/NotificationHelper.kt: 静音通知渠道（响铃、静默响铃状态、断连、软件更新）、按呈现模式构建响铃通知（前台点亮 ongoing 静默默认无动作、响铃页最小化后 includeConfirmAction 保留静默渠道并附加打开响铃页的「我醒了」动作/后台点亮与熄屏锁屏完整通知含 full-screen intent 与「我醒了」）、占位前台通知（后台模式携带闹钟 full-screen intent）、自动更新前台/进度通知（独立通知 ID 1101）、POST_NOTIFICATIONS 检查与断连提醒通知；全部通知小图标使用 ic_stat_onewake
  src/main/java/com/liyifan/onewake/platform/NotificationPermissionState.kt: 通知权限状态单一真源：NotificationPermissionPolicy.evaluate 纯判定（Android 13+ 运行时权限 → 系统通知总开关 → 闹钟响铃渠道重要度）、NotificationPermissionStatus 四态、readNotificationPermissionStatus、PermissionRequestMemory（SharedPreferences 记录是否曾发起运行时权限请求）、notificationSettingsIntent 与 appDetailsIntent 意图工厂
  src/main/java/com/liyifan/onewake/platform/LightWakeNotifier.kt: 光唤醒通知器，前台点亮写静默低重要度渠道 ongoing 通知（无 heads-up、无全屏），后台点亮与熄屏/锁屏写带 full-screen intent 的完整通知，全部携带「停止光唤醒」动作与回到光唤醒页的内容入口、正文显示「光唤醒中 · 还有 N 分钟响铃」/「光唤醒中 · 即将响铃」，与响铃共用通知 ID 1001；提供 canPostNotifications 与 cancelNotification
  src/main/java/com/liyifan/onewake/platform/WakePresentation.kt: 唤醒呈现决策：WakePresentationPolicy.decide(appInForeground, screenInteractive, keyguardLocked) 熄屏或锁屏一律 BACKGROUND_FULL_SCREEN、前台点亮 FOREGROUND_DIRECT、后台点亮 BACKGROUND_DIRECT_FALLBACK，并提供 usesSilentNotification / attemptsDirectLaunch / attemptsBackgroundDirectLaunch；AppForegroundTracker 由 Activity 生命周期维护当前恢复 Activity；Context.isKeyguardLocked、Context.isScreenInteractive（PowerManager.isInteractive）与 Context.startActivityBestEffort 吞掉直拉失败
  src/main/java/com/liyifan/onewake/platform/LightWakeEvents.kt: 光唤醒事件常量（LIGHT_WAKE_STARTED/LIGHT_WAKE_ENDED/LIGHT_WAKE_SKIPPED）、跳过与终止原因（手动停止/到达响铃/关闭闹钟/删除闹钟/调整时间/光唤醒已关闭/超时未响铃 END_TIMEOUT）及 startedDetail 提前量详情
  src/main/java/com/liyifan/onewake/platform/AlarmOutput.kt: 输出抽象接口（start/stopAll/vibrateOnce/restoreRaisedVolume），供 TrialSession 注入与测试
  src/main/java/com/liyifan/onewake/platform/AlarmMediaPlayer.kt: 播放器抽象与真实 MediaPlayer 实现，供 AlarmOutputController 绑定设备与读取 routedDevice
  src/main/java/com/liyifan/onewake/platform/AlarmVolumeManager.kt: R5 音量策略执行器，记录原值并支持 restore() 恢复试跑前音量
  src/main/java/com/liyifan/onewake/platform/AlarmOutputController.kt: 耳机/扬声器/震动输出执行器，经 AlarmMediaPlayer 绑定与校验路由（R10/R11），自定义铃声 URI 优先、读取失败回退内置渐强音、再回退系统默认闹铃，R5 音量策略与试跑音量恢复
  src/main/java/com/liyifan/onewake/platform/RingingSessionRecovery.kt: 响铃会话恢复守卫，reconcile 按 core SessionRecovery 时效丢弃过期/闹钟缺失/闹钟停用的持久化会话并写 SESSION_EXPIRED 事件、清空贪睡，仅一次闹钟过期同步停用并取消调度，返回仍在时效内的会话列表
  src/main/java/com/liyifan/onewake/platform/AlarmRingingService.kt: 前台响铃服务，按 alarmId 维护多个并发响铃会话（LinkedHashMap 按开始时间先进先出驱动唯一输出，确认/贪睡/停用仅影响该会话并在驱动会话结束时切到下一条，全部结束才停止服务），T_start/T_deadline 触发时先 endForRinging 结束同闹钟光唤醒会话，先 startForeground 再停止（合法触发首条占位通知按呈现模式携带 full-screen intent），按屏幕亮灭 × 前台后台 × 锁屏切换静默通知与全屏通知，前台点亮直接 startActivity 拉起响铃页，后台点亮保留 heads-up 兜底全屏通知，熄屏或锁屏保留 full-screen intent 与「我醒了」动作，无通知权限直接拉起（R14），按 intent alarmId 重新加载闹钟并驱动对应会话引擎与 EngineEffect（含 R9 兜底阶段切回耳机/再断开回外放与 ScheduleSnooze），支持 ACTION_SERVICE_RESUME 按持久化 activeChannel 与兜底阶段恢复响铃、已过 deadline 立即升级、复核过期写 SESSION_EXPIRED，支持 ACTION_SERVICE_CONFIRM_ALL 一次确认全部、ACTION_SERVICE_RING_MINIMIZED 记录最小化并在静默通知附加「我醒了」动作且抑制自动拉起；持久化每条会话的 activeChannel 与首次外放时间戳、记录 SNOOZED 与切换输出事件，确认/关闭后清空该闹钟贪睡计数并始终广播 ACTION_RING_STATE_CHANGED（含 ringing=false 与响铃 alarmId 列表）
  src/main/java/com/liyifan/onewake/platform/AlarmTriggerReceiver.kt: T_start/T_deadline 广播入口启动响铃服务（光唤醒会话由响铃服务在建立响铃会话前结束，避免提前清空导致光唤醒页误退出），后台点亮时在广播临时白名单内 best-effort 直接 startActivity 拉起 RingActivity；光唤醒广播入口校验时段与闹钟状态、经 LightWakeController 写 LIGHT_WAKE_STARTED 或 LIGHT_WAKE_SKIPPED（含原因），同一闹钟同一开始时刻的重复广播只刷新通知不重复拉起，按前台点亮直拉 / 后台点亮直拉加横幅兜底 / 熄屏或锁屏 full-screen intent 分支呈现，直拉失败不崩溃不阻塞通知；处理通知「停止光唤醒」动作与分钟刷新广播，刷新广播在宽限期终点兜底写 END_TIMEOUT（超时未响铃）并取消通知，同闹钟已响铃写 END_RINGING（不取消响铃通知），闹钟停用/删除写 END_ALARM_DISABLED
  src/main/java/com/liyifan/onewake/platform/LightWakeController.kt: 光唤醒后台会话协调器（session StateFlow），start/stop/endForRinging/onAlarmSaved/onAlarmRemoved/reconcile/updateNotification：同一闹钟同一开始时刻重复 start 返回 false 不重复事件，停止/到达响铃/关闭闹钟/删除/调整时间/光唤醒关闭写 LIGHT_WAKE_ENDED，调整时间按新时间重算并可在新窗口内重开会话，T_start 后把分钟刷新改排到宽限期终点广播作为服务侧兜底，reconcile 仅在宽限期满且未响铃时写 END_TIMEOUT 超时结束（已响铃写 END_RINGING 不取消响铃通知）
  src/main/java/com/liyifan/onewake/platform/LightWakeBrightness.kt: 光唤醒窗口亮度执行器，读取当前系统亮度、窗口级 screenBrightness 渐升到 1.0 并回读验证（失败返回 false）、恢复 BRIGHTNESS_OVERRIDE_NONE 与 KEEP_SCREEN_ON
  src/main/java/com/liyifan/onewake/platform/LightWakeControlIntents.kt: 光唤醒停止动作与分钟刷新广播的 PendingIntent 工厂（显式 AlarmTriggerReceiver + data URI）
  src/main/java/com/liyifan/onewake/platform/LightWakeTickScheduler.kt: 光唤醒通知分钟刷新调度器（整分钟边界精确触发，无精确权限时 60 秒窗口）
  src/main/java/com/liyifan/onewake/platform/BootCompletedReceiver.kt: 开机、时区变化、时间变化与应用更新后先经 ringingRecovery 丢弃过期响铃会话，再重排所有启用闹钟
  src/main/java/com/liyifan/onewake/platform/DisconnectAlertReceiver.kt: 耳机断开广播入口，仅处理 HEADSET_PLUG 与 A2DP 连接状态广播，按窗口排期防抖复查
  src/main/java/com/liyifan/onewake/platform/DisconnectRecheckReceiver.kt: 防抖到期复查并用引擎 R4 判定，按持久化标记保证同一周期只提醒一次；开启间隔重复时到 N 分钟后再提醒，直到 T_start 或耳机重连
  src/main/java/com/liyifan/onewake/update/UpdateConfig.kt: 自动更新常量（仓库 URL、超时、重试/退避、检查周期与节流、进度节流、WorkManager 唯一任务名、文件名、HTTP 状态码）
  src/main/java/com/liyifan/onewake/update/UpdateModels.kt: UpdateStatus/UpdateTrigger/UpdateReadyMarker/UpdateSnapshot 与 VerificationFailure/VerificationResult 数据模型
  src/main/java/com/liyifan/onewake/update/VersionContract.kt: 版本号三段数字比较（去 v、忽略预发布后缀、解析失败不是新版本）、Location 提取 tag、资产 URL 与 User-Agent 纯函数
  src/main/java/com/liyifan/onewake/update/UpdateErrorPolicy.kt: 错误分级（可重试/永久/安装不兼容）、HTTP 状态归类、校验失败映射与单次 4 次 / WorkManager 3 次重试判定纯函数
  src/main/java/com/liyifan/onewake/update/CheckPolicy.kt: 检查响应分类纯函数（302 读 /releases/tag/<tag>、404 或无 tag 尚无发布、其余按错误分级）
  src/main/java/com/liyifan/onewake/update/ResumePolicy.kt: 断点续传纯策略（ETag 优先的 If-Range、Range 头、206/200/416/412 分类，412 只重启一次）
  src/main/java/com/liyifan/onewake/update/UpdatePromptPolicy.kt: 提示策略（横幅/就绪弹层/通知引导、响铃中不弹模态、稍后 24h、忽略此版本、取消下载同版本自动不再下载）、通知准入与进度/前台检查节流纯函数
  src/main/java/com/liyifan/onewake/update/UpdateFilePolicy.kt: canonical 目录边界断言与 state=VERIFIED + 文件长度 + 修改时间就绪标记匹配纯函数
  src/main/java/com/liyifan/onewake/update/UpdateStore.kt: SharedPreferences 持久化 UpdateSnapshot 并暴露 StateFlow（状态、进度、错误、ETag、就绪标记、skippedVersion、稍后 24h、cancelledDownloadVersion、pending_install、上次检查时间分开保存）
  src/main/java/com/liyifan/onewake/update/ReleaseChecker.kt: GET releases/latest 不跟随重定向，连接 10s / 读取 15s，带 User-Agent，只读 302 Location 的 tag
  src/main/java/com/liyifan/onewake/update/UpdateDownloader.kt: 断点续传下载器（Range + If-Range，206 追加/200 重写/416 直接校验/412 重启一次，连接 30s / 读取 60s，单次内最多 4 次重试，失败/取消保留临时文件）
  src/main/java/com/liyifan/onewake/update/UpdateVerifier.kt: 六条全查校验器（非空、可解析、包名、versionCode 严格更大、versionName 等于 tag 版本、签名证书 SHA-256 集合一致）
  src/main/java/com/liyifan/onewake/update/UpdateFiles.kt: updates 目录与 app-release.apk.part/app-release.apk 路径、版本切换清理与临时文件转正
  src/main/java/com/liyifan/onewake/update/UpdateInstaller.kt: 未知来源权限检查与设置跳转、pending_install 返回续装、canonical 断言与安装前复核、FileProvider URI + ACTION_VIEW + flags/clipData、AtomicBoolean 防重入
  src/main/java/com/liyifan/onewake/update/UpdateWorkScheduler.kt: WorkManager 唯一任务 update_periodic_check（6h、首次 15min、CONNECTED、UPDATE）与 update_pending_download（CONNECTED 或 UNMETERED、指数退避 10min）及取消
  src/main/java/com/liyifan/onewake/update/UpdatePeriodicWorker.kt: 周期检查 Worker 调用 UpdateManager.checkNow(AUTO) 并按错误分级 Result.retry()
  src/main/java/com/liyifan/onewake/update/UpdateDownloadWorker.kt: 下载 Worker（DATA_SYNC 前台服务 + 独立通知 ID、进度节流、一级校验、就绪标记、校验失败删除临时文件、可重试错误按上限 Result.retry()）
  src/main/java/com/liyifan/onewake/update/UpdateManager.kt: 自动更新协调器（前台 60s 节流检查、手动检查清 skippedVersion、自动下载/等待 Wi-Fi、确认移动网络、取消下载、重试、稍后、忽略、安装与续装、清理已安装版本就绪标记）
  src/main/java/com/liyifan/onewake/ui/AlarmFormatting.kt: 时间与兜底时刻格式化、闹钟时间占位符、有序星期与下一启用闹钟选择纯函数
  src/main/java/com/liyifan/onewake/ui/AlarmSummaryText.kt: 闹钟摘要文案唯一来源：重复紧凑写法（工作日、周一三五）、列表三行摘要「重复 · 模式短句」（严格静音/兜底唤醒/自定义）、状态卡规则芯片（严格静音与无兜底统一显示「永不外放」，其余显示「兜底 7:40」）与 alarmNeverExternal 纯函数，供列表与状态卡共用
  src/main/java/com/liyifan/onewake/ui/ModeLinkedControl.kt: 模式联动判定纯函数（ModeLinkedControl 三控件、isControlEnabled 与 showsStrictSilentNote：严格静音时兜底分钟与自动音量置灰、重连耳机自动切回可用），已接入 AlarmEditScreen 高级设置安全区控件与唤醒方式模式卡提示
  src/main/java/com/liyifan/onewake/ui/AlarmListActions.kt: 列表页回调集合数据类（开关、新建、编辑、权限降级直达、设置、试跑、重置存储、回到光唤醒、停止光唤醒、打开系统通知设置）
  src/main/java/com/liyifan/onewake/ui/BedtimeStatusUi.kt: 睡前状态卡数据类（耳机连接、耳机设备名、下一个闹钟、音量、降级标记、光唤醒进行中 LightWakeActiveUi、通知不可用原因 NotificationBlocked.PERMISSION_MISSING/SYSTEM_DISABLED）
  src/main/java/com/liyifan/onewake/ui/BedtimeStatusCard.kt: 睡前状态卡（时间琥珀 40sp + 备注文字主色；光唤醒进行中显示「光唤醒中 · 还有 N 分钟响铃」/「光唤醒中 · 即将响铃」与次按钮「回到光唤醒」「停止光唤醒」并隐藏重复的光唤醒芯片；单行可横向滚动芯片行只放实时状态：耳机 · 设备名 / 未连耳机 · 只震动 / 永不外放或兜底时刻（文字次色）/ 音量（无对勾，40→60% 或百分比）/ 光唤醒 · 屏幕需朝上（已布防时），溢出右侧渐隐并按安全/文字层级分色；精确闹钟降级提示 + 次按钮「去开启」；通知不可用告警「系统通知已关闭 · 锁屏失效」/「未授通知权限 · 锁屏失效」+ 次按钮「去开启」（NOTIFICATION_FIX_ACTION_TAG）；次按钮「试跑」），无启用闹钟时只显示单行提示与禁用试跑
  src/main/java/com/liyifan/onewake/ui/BottomOverlayHost.kt: 页面底部浮层队列（横向 16dp、手势条安全区 + 底部 8dp + bottomClearance、项间距 8dp），承载更新横幅与光唤醒页内状态条；不参与页面内容布局
  src/main/java/com/liyifan/onewake/ui/LightWakeStatusBar.kt: 紧凑光唤醒状态条（剩余分钟「光唤醒中 · 还有 N 分钟响铃」/「光唤醒中 · 即将响铃」+ 次按钮「停止光唤醒」，LIGHT_WAKE_STATUS_BAR_TAG）；与睡前状态卡共用 lightWakeActiveText；MainActivity 在设置/编辑/权限/事件页显示
  src/main/java/com/liyifan/onewake/ui/AlarmListScreen.kt: 首页顶栏只留标题「独醒」与 48dp 设置图标按钮（响铃中保持可点）；bottomContentInset 追加到列表末尾内边距（响铃列表同时补 88dp）；响铃态只保留滚动列表首项「正在响铃」卡（传入主闹钟输出通道供状态词分级、通道状态行含兜底外放「正在外放」、多闹钟时合并列出附加响铃闹钟与「全部确认」、含贪睡与危险操作）、全部响铃闹钟不在下方列表重复出现、隐藏睡前状态卡/试跑/新建按钮、滚动裁切顶部加渐隐；非响铃态无启用闹钟时隐藏状态卡，空列表只留空状态「新建闹钟」主按钮（无 FAB），存储错误由错误卡接管页面，否则显示状态卡与三行闹钟列表（关闭态整卡 50% 不透明度）
  src/main/java/com/liyifan/onewake/ui/AlarmEditScreen.kt: 新建/编辑页，顶栏固定（页面底色 + 底部分隔 + 返回 48dp + 主按钮保存 40dp/48dp 热区/右端距 8dp），下方裁切滚动内容底部留 24dp + bottomContentInset；六组卡片：时间与重复（可点时间区含「点击修改」、备注填充输入（已填文字主色，占位与首页默认备注「该起床了」一致）、重复芯片）、唤醒方式（模式三选一、随选中变化的解释与严格静音时唯一一处「严格静音下不生效」、光唤醒开关与提前量、铃声值行与次按钮「选择铃声」「恢复内置渐强音」同左缘且保底说明仅在自定义铃声时以文字弱色小字显示）、高级设置默认折叠且标题「高级设置（N 项）」展开内容并入同一张卡、16dp 箭头，内部兜底与安全（严格静音只置灰禁用兜底分钟滑杆与自动音量，重连耳机自动切回可用；兜底唤醒显示「兜底分钟 10 分钟 ›」可点行点击进入自定义；自定义滑杆）/提醒/贪睡三组（滑杆用 OneWakeSlider、开关用 OneWakeSwitch 均 ≥48dp、贪睡上限标签为「贪睡次数上限」）、危险区删除闹钟走 OneWakeDangerButton 二次确认；时间对话框 12 小时制加上午/下午（AM/PM）、取消文字次色、确定琥珀；芯片间距 12dp；草稿 rememberSaveable 保留，系统返回键回到首页；导出 EDIT_HEADER_TAG/EDIT_SCROLL_TAG/ADVANCED_CHEVRON_TAG 供实测
  src/main/java/com/liyifan/onewake/ui/LightWakeScreen.kt: 光唤醒页纯展示组件：全屏浅色暖白背景 #EADBC6→#FFF1DC、深色文字对比度 ≥4.5:1、内容垂直居中、阶段标识「光唤醒」与剩余时间「还有 N 分钟响铃」/「即将响铃」、带图标的屏幕朝上提示、「回到闹钟」次按钮、长按 1 秒「停止光唤醒」与亮度失败提示；导出 lightBackgroundColor/lightContentColor/lightSecondaryColor/isBrightLightBackground
  src/main/java/com/liyifan/onewake/ui/PermissionGuideItem.kt: 权限引导条目数据类（标题、说明、是否已授予、按钮文案、是否必需）
  src/main/java/com/liyifan/onewake/ui/PermissionGuideScreen.kt: 权限引导页纯展示组件（顶栏返回、汇总只统计必需项并写明缺失项名称「还差 N 项」或完成态「必需权限已全部授予」、必需/可选分组各一张卡、可选项标「可选」且不计入汇总、已授予项安全色 ✓ 无按钮、未授予项警戒色「未授予」与次按钮「去设置」（描边 + 文字主色，不用警戒色）），系统返回键回到来源页，bottomContentInset 追加到滚动内容末尾
  src/main/java/com/liyifan/onewake/ui/UpdateText.kt: 自动更新状态文案与错误分级文案映射唯一来源（状态词统一：发现新版本/下载中/等待 Wi-Fi/更新就绪/更新失败）；失败原因收敛为「网络 / 校验 / 存储」三类（updateErrorReason 统一供状态文本与横幅单行原因使用）并提供 formatUpdateBytes 字节格式化纯函数
  src/main/java/com/liyifan/onewake/ui/UpdateBanner.kt: 全局更新横幅（OneWakeCard 卡片表面色，失败警戒色、就绪安全色，UPDATE_BANNER_TAG；发现新版本态为主按钮「下载」（实心琥珀 40dp）/次按钮「稍后」（描边）/文字按钮「忽略此版本」（最低权重）分别带 UPDATE_ACTION_*_TAG 并以 FlowRow 自动换行，下载中含轨道底进度条与已下载/总量，等待 Wi-Fi/失败单行原因/就绪五态统一左对齐，其余动作全部为次按钮且与标题同左缘（含取消与开启通知），支持通知引导）
  src/main/java/com/liyifan/onewake/ui/UpdateReadyDialog.kt: 就绪弹层（主按钮「立即更新」或「去开启安装权限」、次按钮「稍后」、次按钮「忽略此版本」带二次确认弹窗）
  src/main/java/com/liyifan/onewake/ui/UpdateSettingsCard.kt: 设置页软件更新卡（当前版本、六种状态文案与按状态一致的动作：检查更新/下载/取消（次按钮）/用流量下载/重试/立即更新或去开启安装权限，检查中禁用检查）
  src/main/java/com/liyifan/onewake/ui/SettingsScreen.kt: 设置页纯展示组件（顶栏返回、权限/软件更新/诊断/关于分组；权限引导入口带必需项缺失汇总并显示「必需权限已全部授予」、事件记录直达入口、关于只保留来源 GitHub 可点并回调打开系统浏览器，版本号只在软件更新卡出现一次，热区 ≥48dp），bottomContentInset 追加到滚动内容末尾
  src/main/java/com/liyifan/onewake/ui/EventLogScreen.kt: 事件记录页（bottomContentInset 追加到列表末尾内边距）：顶栏箭头返回 + 危险描边按钮「清空记录」二次确认、横向滚动渐隐筛选芯片（视觉高 40dp、热区 48dp、间距 12dp）、紧凑事件列表（每行时间 + 事件 + 闹钟，正常文字主色/降级与异常警戒色（含跳过光唤醒与 SESSION_EXPIRED 会话已过期）/试跑文字次色，分隔线带 testTag 并与行内文字共用 16dp 左内边距），同一秒内显示文案完全相同的事件经 mergeSameSecondEvents 合并为一条；alarmId 显示为时间 + 备注，详情 to=N 本地化为「音量调到 N%」，事件术语与光唤醒标签统一映射
  src/main/java/com/liyifan/onewake/ui/RingingNowCard.kt: 首页「正在响铃」卡（状态词颜色随输出通道分级并导出 ringingStatusColor 纯函数；通道状态行自带图标文案；时间与备注、多闹钟时「还有 N 个闹钟在响」附加列表与长按 1 秒「全部确认」、长按 1 秒「我醒了」、次按钮「再睡 N 分钟（剩 M 次）」、危险「停用这个闹钟」二次确认），动作区间距 16dp
  src/main/java/com/liyifan/onewake/ui/TrialPhase.kt: 试跑阶段枚举、10 秒倒计时常量与预测通道纯函数（耳机路由→耳机响，其余→只震动）
  src/main/java/com/liyifan/onewake/ui/TrialScreen.kt: 试跑页纯展示组件（阶段标题、闹钟摘要、环形倒计时数字带「秒」单位（60sp 数字 + 22sp 单位）与「10 秒后自动开始 / 结束后自动停止」两行说明、预测「将按：耳机响/只震动」、试跑中安全状态带 24dp 图标（ic_headphone/ic_vibrate/ic_speaker，带 TRIAL_STATUS_ICON_TAG）、试跑中提供次按钮「取消」出口且无手动结束按钮、试跑完成页「返回」为次按钮，「试跑不会外放兜底」为文字次色小字说明）
  src/main/java/com/liyifan/onewake/ui/RingingStatusBar.kt: 紧凑响铃状态条（通道文案「正在响铃 · 耳机/只震动/正在外放/无法确认是否外放」+ 长按 1 秒「我醒了」确认入口，RINGING_STATUS_BAR_TAG；OneWakeCard 同构 LightWakeStatusBar），MainActivity 在设置/编辑/权限/事件页显示，首页沿用「正在响铃」卡
  src/main/java/com/liyifan/onewake/ui/RingingScreen.kt: 响铃页纯展示组件、RingingScreenBackground/ringingBackdropColor 与 RingingAlarmSummary：安全状态三级同位置同字号（耳机安全色+耳机图标+设备名、震动文字次色+震动图标、兜底警戒色+喇叭图标+已外放秒数与呼吸），实心琥珀圆「我醒了」+深色字（1 秒线性进度环、减少动画即时），多闹钟时合并列出附加闹钟与长按 1 秒「全部确认」，动作区三档与备注重复规则，亮暗共享同一信息结构
  src/main/java/com/liyifan/onewake/ui/theme/OneWakeTheme.kt: 主题入口与语义色 token（品牌强调 #F2B36B 只用于主按钮填充/选中态（含开关 ON）/唯一主信息、安全 #8FBF9F、警戒 #E8826B、文字三层、表面四层、选中容器），映射到 Material3 darkColorScheme
  src/main/java/com/liyifan/onewake/ui/theme/OneWakeMotion.kt: 动效基础（时长/曲线常量、rememberReducedMotion 读系统动画缩放、按压 100ms scale 0.98、兜底呼吸 1.2s 周期 α 0.70→1、页面 300ms Emphasized 滑动转场、横幅 250ms 上滑淡入淡出）
  src/main/java/com/liyifan/onewake/ui/components/OneWakeButtons.kt: 按钮四档（主按钮实心琥珀默认 56dp 可缩至 40dp 且热区 ≥48dp、次按钮描边 48dp、文字按钮 OneWakeTextButton 无描边无填充文字次色最低权重 48dp 热区、危险按钮警戒色描边 48dp 必须经 OneWakeDangerConfirm 二次确认），另有 OneWakeHoldButton 描边长按 1 秒确认（用于「全部确认」，语义与触摸共用 ConfirmPolicy 门槛），所有按钮统一 48dp 热区与 100ms 按压反馈
  src/main/java/com/liyifan/onewake/ui/components/OneWakeCards.kt: 卡片（圆角 20dp、内边距 16dp、间距 12dp，可点击按压缩放）与分组标题（13sp 文字次色）
  src/main/java/com/liyifan/onewake/ui/components/HoldPressState.kt: 长按 1 秒门槛基础组件：HoldPressState、rememberHoldPressState、HoldPressTimerEffect（逐帧线性进度）与 Modifier.holdPressGesture，RingingScreen「我醒了」与 LightWakeScreen「停止光唤醒」共用
  src/main/java/com/liyifan/onewake/ui/components/OneWakeChips.kt: 芯片（视觉高 40dp、热区 48dp、间距 OneWakeChipSpacing=12dp；选中实心 #3A2F20 + 琥珀字、未选中描边 + 文字次色，150ms 过渡）、无描边状态芯片（视觉高 40dp）与横向溢出滚动加右侧渐隐的 OneWakeChipRow
  src/main/java/com/liyifan/onewake/ui/components/OneWakeInputs.kt: 表单控件（OneWakeSlider 去刻度点、4dp 轨道、24dp 圆形 thumb、当前值右侧标签、禁用态置灰；OneWakeSwitch 视觉 52x32、触控热区 52x48、150ms 过渡，ON 选中态琥珀轨 + 深色球，OFF 轨 #3A3530 + 球 #A39B90，禁用态 surfaceControl+textTertiary，导出 switchTrackColor/switchThumbColor；OneWakeTextField 无描边填充式输入可传容器色）
  src/main/java/com/liyifan/onewake/ui/components/OneWakeTopBar.kt: 顶栏（箭头返回图标 + 标题 + 最多一个 40dp 主按钮或 48dp 图标动作，可传 trailingContent 自定义动作如危险按钮，返回热区 48dp）
  src/main/java/com/liyifan/onewake/ui/components/OneWakeTopBarAction.kt: 顶栏动作数据类（标签、点击回调与可选图标资源）
  src/main/res/values/strings.xml: 全局字符串资源（含响铃三级状态与未知输出「无法确认是否外放」及已外放秒数、响铃状态条「正在响铃 · 耳机/只震动/正在外放/无法确认是否外放」、多闹钟「还有 N 个闹钟在响」与「全部确认」、四个破坏性确认弹窗后果文案无句末标点、贪睡剩余次数、光唤醒阶段/剩余时间/回到闹钟/停止入口/进行中文案与亮度失败提示、首页状态卡时间与实时芯片含光唤醒/通知不可用告警「系统通知已关闭 · 锁屏失效」「未授通知权限 · 锁屏失效」与修复入口「去开启」、空状态、存储重置确认、列表摘要重复 · 模式、编辑页分组/点击修改/模式解释/严格静音置灰说明/高级设置标题/贪睡上限标签/删除确认/备注占位与首页默认备注一致、权限必需项汇总与缺失项/可选标记/系统通知关闭说明「系统通知已关闭」、设置页分组、试跑倒计时带秒单位与自动开始/停止两行说明及预测、事件术语与紧凑页、更新横幅五态统一词/AVAILABLE 稍后与忽略此版本/单行失败原因/弹层）
  src/main/res/values/colors.xml: 自适应图标背景纯色 ic_launcher_background（#14110F）
  src/main/res/xml/update_file_paths.xml: FileProvider 唯一路径配置，只暴露 filesDir/updates/
  src/main/res/drawable/ic_launcher_foreground.xml: 自适应图标前景 vector（108dp 画布，概念 J「独醒之眼」眼形描边 #EDE3D6 + 琥珀瞳孔 #F2B36B + 内瞳 #14110F，收进 66dp 安全圆内）
  src/main/res/drawable/ic_launcher_monochrome.xml: 自适应图标 Android 13 主题单色层 vector（白色眼形描边 + 实心瞳孔）
  src/main/res/drawable/ic_settings.xml: 首页顶栏「设置」图标按钮的 24dp 单色齿轮 vector（Icon tint 上色）
  src/main/res/drawable/ic_headphone.xml: 响铃页耳机安全状态图标（24dp 单色耳机轮廓，Icon tint 上色）
  src/main/res/drawable/ic_screen_up.xml: 光唤醒页屏幕朝上提示图标（24dp 单色手机向上箭头）
  src/main/res/drawable/ic_speaker.xml: 响铃页兜底外放警戒状态图标（24dp 单色喇叭与声波）
  src/main/res/drawable/ic_vibrate.xml: 响铃页只震动状态图标（24dp 单色手机与震动波纹）
  src/main/res/drawable/ic_stat_onewake.xml: 通知小图标 vector（24dp 白色单色眼形 + 瞳孔）
  src/main/res/mipmap-anydpi-v26/ic_launcher.xml: 默认自适应图标（背景 #14110F + 独醒之眼前景 vector + Android 13 主题单色层）
  src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml: 圆形自适应图标（背景 #14110F + 独醒之眼前景 vector + Android 13 主题单色层）
  src/main/res/mipmap-mdpi/ic_launcher.png: 48px legacy 兜底图标
  src/main/res/mipmap-mdpi/ic_launcher_round.png: 48px round 兜底图标
  src/main/res/mipmap-hdpi/ic_launcher.png: 72px legacy 兜底图标
  src/main/res/mipmap-hdpi/ic_launcher_round.png: 72px round 兜底图标
  src/main/res/mipmap-xhdpi/ic_launcher.png: 96px legacy 兜底图标
  src/main/res/mipmap-xhdpi/ic_launcher_round.png: 96px round 兜底图标
  src/main/res/mipmap-xxhdpi/ic_launcher.png: 144px legacy 兜底图标
  src/main/res/mipmap-xxhdpi/ic_launcher_round.png: 144px round 兜底图标
  src/main/res/mipmap-xxxhdpi/ic_launcher.png: 192px legacy 兜底图标
  src/main/res/mipmap-xxxhdpi/ic_launcher_round.png: 192px round 兜底图标
  src/main/res/raw/ring_crescendo.wav: 内置渐强闹铃音（16kHz 单声道，6 段递增振幅）
  src/test/java/com/liyifan/onewake/update/VersionContractTest.kt: 版本比较、tag 解析、预发布后缀忽略与 Location 提取测试
  src/test/java/com/liyifan/onewake/update/CheckPolicyTest.kt: 检查响应分类测试（302 tag、无 tag、缺失/非法重定向、404/403 与可重试状态码）
  src/test/java/com/liyifan/onewake/update/ResumePolicyTest.kt: 续传头（Range/If-Range ETag 优先）与 206/200/416/412 响应分类测试
  src/test/java/com/liyifan/onewake/update/UpdateErrorPolicyTest.kt: 错误分级、HTTP 状态归类、校验失败映射与单次 4 次 / WorkManager 3 次重试判定测试
  src/test/java/com/liyifan/onewake/update/UpdatePromptPolicyTest.kt: 提示策略（AVAILABLE 稍后 24h 后隐藏与到期重现、忽略此版本隐藏、取消下载）、响铃中不弹模态、通知准入与进度/前台节流测试
  src/test/java/com/liyifan/onewake/update/UpdateFilePolicyTest.kt: canonical 目录边界断言与就绪标记长度/修改时间匹配测试
  src/test/java/com/liyifan/onewake/update/UpdateStoreTest.kt: UpdateStore 持久化往返与 skippedVersion / 稍后 24h / 取消下载版本 / pending_install 分开存储测试
  src/test/java/com/liyifan/onewake/platform/OutputRouteClassifierTest.kt: 输出路由分类、R11 耳机设备定位/类型校验与蓝牙作音箱规则测试
  src/test/java/com/liyifan/onewake/platform/SpeakerRouteSelectorTest.kt: R10 内置扬声器选择测试
  src/test/java/com/liyifan/onewake/platform/RouteDetectorTest.kt: 蓝牙作音箱开关下的实际路由与耳机设备检测测试
  src/test/java/com/liyifan/onewake/platform/AlarmOutputControllerTest.kt: R10/R11 输出执行器测试（setPreferredDevice 调用、routedDevice 不符停声转震动、蓝牙开关、自定义铃声优先与读取失败回退内置渐强音）
  src/test/java/com/liyifan/onewake/platform/AlarmVolumeManagerTest.kt: R5 音量调高与试跑恢复原值测试
  src/test/java/com/liyifan/onewake/platform/NoisyPolicyTest.kt: R15 becoming noisy 停声判定测试
  src/test/java/com/liyifan/onewake/platform/DisconnectAlertReceiverTest.kt: 断连广播 action 白名单与排期复查测试
  src/test/java/com/liyifan/onewake/platform/NotificationPermissionPolicyTest.kt: 通知权限状态判定测试（Android 13+ 运行时拒绝优先、Android 12 及以下放行、系统通知总开关关闭、闹钟响铃渠道关闭与渠道缺失视为可用）
  src/test/java/com/liyifan/onewake/ui/TrialScreenTest.kt: 试跑页环形倒计时带「秒」单位与自动开始/停止两行说明、预测「将按：耳机响/只震动」、文案合并（试跑最多 2 次）、倒计时与试跑中「取消」次按钮 48dp、说明非按钮、试跑中无结束按钮与完成态「返回」次按钮 48dp 测试
  src/test/java/com/liyifan/onewake/ui/UpdateBannerTest.kt: 更新横幅五态文案与回调、动作与标题同左缘、48dp 热区（取消为次按钮）、AVAILABLE 态主按钮下载/次按钮稍后/文字按钮忽略此版本层级与关闭回调、下载轨道与已下载/总量、失败单行原因收敛为网络/校验/存储三类去重、就绪统一词与字节格式化测试
  src/test/java/com/liyifan/onewake/ui/LightWakeStatusBarTest.kt: 紧凑光唤醒状态条测试（剩余分钟文案「光唤醒中 · 还有 4 分钟响铃」、即将响铃文案、停止光唤醒回调与 48dp 热区）
  src/test/java/com/liyifan/onewake/TrialSessionTest.kt: 试跑会话模拟输出、预测通道规则、结束与后台停止恢复音量测试
  src/test/java/com/liyifan/onewake/TrialRouteLifecycleTest.kt: 试跑页 ON_STOP 即停止与倒计时后 10 秒自动结束测试
  src/test/java/com/liyifan/onewake/RingActivitySpeakerElapsedTest.kt: 响铃页已外放秒数读取服务层首次外放时间戳（Activity 打开即显示 12 秒，不从页面打开起算）测试
  src/test/java/com/liyifan/onewake/LightWakeActivityEventTest.kt: 离开光唤醒页不结束后台会话（会话存续且不写 LIGHT_WAKE_ENDED）与到达响铃写结束原因测试
  src/test/java/com/liyifan/onewake/LightWakeM23Test.kt: M23 光唤醒回归测试（离开光唤醒页后连续 5 次导航设置/编辑/权限/事件不被跳回且不登记过去光唤醒触发、状态卡回到光唤醒与停止、关闭闹钟立即停止、调整时间按新时间重算、通知停止动作写结束、熄屏与锁屏 full-screen intent 与唤醒标志、窗口亮度随时间上升）
  src/test/java/com/liyifan/onewake/M24UpdateBannerTest.kt: M24 F-01 测试（横幅存在时编辑页保存/返回不被遮挡且可点保存、首页新建按钮不被遮挡、横幅出现消失不重排编辑页与可见内容、AVAILABLE 用稍后与忽略此版本关闭后重开不再自动弹出、横幅可见时滚动末尾追加等于横幅高度的内边距使最后一项滚到横幅上方）
  src/test/java/com/liyifan/onewake/M24PermissionFlowTest.kt: M24 F-05 测试（系统通知总开关关闭与响铃渠道关闭时权限页显示未授予与「系统通知已关闭」、首次点击发起运行时请求、永久拒绝去设置直达通知设置、运行时被拒回调立即打开通知设置、蓝牙永久拒绝回退应用详情、渠道关闭首页告警与修复入口直达通知设置）
  src/test/java/com/liyifan/onewake/M24LightWakeBarTest.kt: M24 光唤醒页内状态条测试（设置页、编辑页、权限页与事件记录页显示剩余分钟与停止按钮、不遮挡返回/保存/去设置/清空记录且可点、出现消失不重排编辑页、停止后状态条消失且写手动停止事件）
  src/test/java/com/liyifan/onewake/platform/WakePresentationTest.kt: 屏幕亮灭 × 锁屏 × App 前台后台呈现决策矩阵与响铃、光唤醒通知构建（前台静默 ongoing 无 full-screen 且带「停止光唤醒」动作、后台点亮保留 heads-up 兜底 full-screen intent、熄屏与锁屏全屏、占位通知后台携带 full-screen intent）契约测试
  src/test/java/com/liyifan/onewake/platform/AlarmRingingServicePresentationTest.kt: 响铃服务四态测试（前台点亮直接 startActivity 且通知静默无动作；前台熄屏、后台点亮/熄屏与锁屏不直接启动且保留 full-screen intent 与「我醒了」动作）
  src/test/java/com/liyifan/onewake/platform/LightWakeTriggerTest.kt: 光唤醒四态触发测试（前台点亮直拉与静默通知、后台点亮直拉加 full-screen intent 兜底、熄屏与锁屏仅 full-screen intent、直拉被系统拦截不崩溃、同开始时刻重复广播不重复拉起与不重复事件、通知正文剩余分钟与「停止光唤醒」动作、LIGHT_WAKE_STARTED 含提前量、时段已过与光唤醒关闭写 LIGHT_WAKE_SKIPPED）
  src/test/java/com/liyifan/onewake/platform/AlarmTriggerReceiverPresentationTest.kt: 响铃广播入口测试（后台点亮在广播白名单内直接拉起 RingActivity 并启动服务、前台/熄屏/锁屏不直拉、直拉被拦截不崩溃且服务仍启动）
  src/test/java/com/liyifan/onewake/RingActivityWakeFlagsTest.kt: 响铃与光唤醒入口均调用 setShowWhenLocked(true) 与 setTurnScreenOn(true) 的亮屏与锁屏显示标志测试
  src/test/java/com/liyifan/onewake/PermissionGuideFlowTest.kt: 经设置进入权限引导与事件记录测试：五项标题（含后台运行（电池优化））与一行短说明、全屏通知/后台运行申请跳转、设置页直达权限与事件且返回回到设置页、设置页 GitHub 来源用 ACTION_VIEW 打开仓库地址测试
  src/test/java/com/liyifan/onewake/ConfigChangeTest.kt: 配置变更后当前页面（经设置进入权限页）与编辑草稿（空状态新建入口）保留测试
  src/test/java/com/liyifan/onewake/ui/AlarmEditScreenTest.kt: 时间区可点提示与 48dp、模式解释随选中变化、六组卡片与高级设置默认折叠及 N 项、危险区删除二次确认、铃声与各控制同左缘及间距且组标题与卡片 16dp 左缘对齐、铃声回退说明仅自定义铃声时显示、贪睡上限标签无括号说明、可点目标 ≥48dp、蓝牙音频设备当作音箱开关、光唤醒默认值与提示及保存测试
  src/test/java/com/liyifan/onewake/ui/AlarmListScreenTest.kt: 存储错误错误卡接管页面且唯一动作危险「重置数据」二次确认、无启用闹钟隐藏状态卡但保留列表、顶栏仅标题与 48dp 设置图标且响铃中可点、空态隐藏状态卡只留新建按钮且无 FAB、首页「正在响铃」卡长按 1 秒确认与状态词颜色随通道分级、未知通道警戒色与「无法确认是否外放」、兜底外放显示「正在外放」、同 id 闹钟不再重复、响铃态隐藏状态卡/试跑/新建按钮与贪睡/停用二次确认、响铃列表滚动、非响铃滚动到底 FAB 不遮挡最后一张卡、三行摘要「重复 · 模式」与首页 40sp/24sp 时间层级测试
  src/test/java/com/liyifan/onewake/HomeRingingStateTest.kt: 首页响铃状态色真源测试（不发送广播时兜底外放/耳机/震动通道颜色与文案一致、Activity 重建与进程重建从会话文件恢复兜底外放警戒色、旧会话通道未知保守显示警戒色与「无法确认是否外放」）
  src/test/java/com/liyifan/onewake/ui/EventLogScreenTest.kt: 事件记录紧凑行距与本地化术语（音量调到 60%/外放兜底/外放失败/闹钟已设定/试跑开始）、同秒重复事件合并、分隔线左缘与行内文字 16dp 对齐、按闹钟筛选（含横向滚动芯片）、顶栏返回与危险「清空记录」确认对话框及 48dp 热区测试
  src/test/java/com/liyifan/onewake/platform/AlarmSchedulerTest.kt: R13 调度测试（刷新跳过响铃闹钟、Start 登记下次重复、deadline 槽位轮换）与光唤醒 T_start − L 登记/取消、已进入窗口不登记过去触发测试
  src/test/java/com/liyifan/onewake/platform/AlarmRingingServiceTest.kt: 响铃服务测试（R12 会话持久化与恢复与当前输出通道 activeChannel 持久化及兜底升级更新、先 startForeground、R14 直接拉起响铃页、贪睡顺延/上限/严格静音/SNOOZED 事件/确认清空计数、R9 兜底耳机重连切回耳机与再断开回外放事件记录、首次开始外放时记录首次外放时间戳）
  src/test/java/com/liyifan/onewake/platform/DisconnectRecheckReceiverTest.kt: R4 断连复查去重、单条事件日志与间隔重复（到点重提醒、T_start 停止、耳机重连取消）测试
  src/test/java/com/liyifan/onewake/platform/BootCompletedReceiverTest.kt: 四类系统广播重排与非白名单动作忽略测试
  src/test/java/com/liyifan/onewake/ui/AlarmFormattingTest.kt: 兜底时刻、显式时区下一闹钟、闹钟显示名、事件标签（含外放兜底与试跑本地化）、详情 to=N 本地化与事件分色（正常/警戒/试跑）测试
  src/test/java/com/liyifan/onewake/ui/StringsTest.kt: 严格静音短文案、权限新短说明与「必需权限已全部授予」、音量无对勾与光唤醒芯片、重连耳机文案 9 字、严格静音提示、编辑页模式解释/分组/删除确认短文案、四个破坏性确认弹窗后果文案统一无句末标点且标题保留问号、M19 备注占位与首页默认一致/试跑秒单位与两行说明/事件术语（外放失败、闹钟已设定、试跑开始）、光唤醒通知标题与光唤醒开始/结束/跳过事件标签、试跑与更新失败原因三类（网络/校验/存储）12 字上限（不计标点）、贪睡上限去括号与降级提示压缩测试
  src/test/java/com/liyifan/onewake/ui/BedtimeStatusCardTest.kt: 无启用闹钟时单条提示、时间 40sp 琥珀与备注文字主色分列、单行不换行芯片行、兜底时刻文字次色、音量无对勾、光唤醒布防芯片、光唤醒进行中剩余/即将响铃与「回到光唤醒」「停止光唤醒」回调、非全宽次按钮试跑与降级次按钮回调及 48dp 热区、芯片行（耳机 · 设备名、未连耳机 · 只震动、永不外放、无兜底统一永不外放、音量 40→60%）测试
  src/test/java/com/liyifan/onewake/ui/ModeLinkageTest.kt: 模式联动测试（严格静音时兜底分钟与自动音量置灰、重连耳机自动切回可用；兜底唤醒与自定义全可用；严格静音提示文案与组件禁用语义）
  src/test/java/com/liyifan/onewake/ui/M18MeasurementsTest.kt: M18 相对边界实测测试（360/400/411dp 与字号 1.15 下首页/权限页/事件记录/设置的左缘、字号、芯片 40/48/12dp、48dp 热区与溢出，打印 M18MEASURE 行）
  src/test/java/com/liyifan/onewake/ui/M19BehaviorTest.kt: M19 行为契约测试（顶栏固定与保存/返回 48dp 热区、严格静音禁用兜底分钟与自动音量且保留自动切回、兜底分钟可点行进入自定义、高级设置并入同卡与 16dp 箭头、时间对话框 12 小时制与按钮颜色、备注主色与占位、试跑单位/两行说明/安全状态图标、事件去 jargon 与同秒合并、全部可点目标 ≥48dp）
  src/test/java/com/liyifan/onewake/ui/M19MeasurementsTest.kt: M19 相对边界实测测试（400dp/360dp×字号 1.15 下编辑页顶栏 57dp、保存 40dp 视觉/48dp 热区/右端距 8dp、内容底部 24dp、高级同卡 32dp 左缘与 16dp 箭头、严格静音禁用态、时间对话框 48dp 按钮与 12 小时制不溢出、试跑倒计时与安全图标、备注主色、事件同秒合并，打印 M19MEASURE 行）
  src/test/java/com/liyifan/onewake/ui/screenshots/M19ScreenshotTest.kt: Roborazzi M19 证据截图测试（编辑页顶/中/底/高级展开/严格静音、时间对话框、试跑三态、事件记录同秒去重共 10 张 m19_ 深色截图）
  src/test/java/com/liyifan/onewake/ui/UiTestSupport.kt: 测试辅助（SemanticsNode.textLayoutResult 读取节点文本字号与颜色）
  src/test/java/com/liyifan/onewake/ui/components/M18ComponentsTest.kt: M18 组件契约测试（芯片视觉高 40dp/热区 48dp/间距 12dp、开关与滑杆 48dp 热区及禁用语义）
  src/test/java/com/liyifan/onewake/ui/RingingStatusBarTest.kt: 紧凑响铃状态条测试（三通道与未知通道文案「正在响铃 · 耳机/只震动/正在外放/无法确认是否外放」、长按 1 秒「我醒了」门槛与 48dp 热区）
  src/test/java/com/liyifan/onewake/ui/RingingScreenTest.kt: 无障碍语义确认需完整长按 1 秒、安全状态三级文案与设备名/已外放秒数、备注与重复规则、贪睡剩余次数单击/隐藏、停用二次确认文案含以后不再响、亮暗同信息结构、动作区间距 ≥16dp 与热区 ≥48dp 测试
  src/test/java/com/liyifan/onewake/ui/LightWakeScreenTest.kt: 光唤醒页浅色暖白背景（#EADBC6→#FFF1DC 全程浅色）与深色文字对比度 ≥4.5:1、「回到闹钟」入口、亮度失败提示、阶段标识与剩余时间（还有 N 分钟响铃/即将响铃）、屏幕朝上提示、长按 1 秒停止光唤醒语义门槛与 48dp 热区测试
  src/test/java/com/liyifan/onewake/ui/BackNavigationTest.kt: 编辑页与权限引导页系统返回键测试
  src/test/java/com/liyifan/onewake/ui/screenshots/ComponentOverviewContent.kt: 组件总览截图内容（按钮三档与顶栏主按钮、芯片两态与状态色、横向溢出芯片、滑杆、开关、填充式输入框同屏）
  src/test/java/com/liyifan/onewake/ui/theme/OneWakeThemeTest.kt: 设计系统契约测试（语义色值、开关 ON/OFF/禁用与芯片选中 token、M18/M19 对比度实测打印（保存/弹窗取消确定/严格静音说明/占位/试跑/事件警戒/禁用）、主按钮与状态色对比度、响铃暗/亮主按钮边界与状态色对比度、兜底呼吸最小透明度对比度、光唤醒浅色背景与深色文字对比度、50% 降暗卡片关闭态开关对比度、动效时长/按压缩放）
  src/test/java/com/liyifan/onewake/ui/PermissionGuideScreenTest.kt: 权限页汇总只统计必需项并写明缺失项名称、可选项标「可选」且不计入、必需/可选分组、已授予 ✓ 无按钮、未授予「去设置」次按钮高度 48dp 与标题/说明同左缘及 6dp 间距、回调与 48dp 热区、必需项全授予完成态「必需权限已全部授予」测试
  src/test/java/com/liyifan/onewake/ui/SettingsScreenTest.kt: 设置页分组与权限/事件直达回调及 48dp 热区、关于只留来源且版本号只在软件更新卡出现一次、GitHub 来源可点、必需权限全授予汇总「必需权限已全部授予」、六种更新状态动作一致（发现版本显示「下载」而非「检查更新」）与失败原因「存储」测试
  src/test/java/com/liyifan/onewake/ui/screenshots/ScreenshotTest.kt: Roborazzi 截图测试，记录 31 张深色页面截图（首页各态含空状态/响铃态与滚动、编辑含折叠/展开六组/光唤醒开启、响铃暗亮与长按进度、光唤醒三阶段、试跑倒计时/试跑中/试跑完成、事件记录紧凑列表、更新横幅五态）与 component_overview_dark 组件总览共 32 张
  src/test/java/com/liyifan/onewake/ui/screenshots/DialogScreenshotTest.kt: Roborazzi 补充证据截图测试，记录四个破坏性操作二次确认弹窗（删除闹钟/停用闹钟/清空记录/重置数据）、编辑页「严格静音」解释行与首页正在响铃卡兜底外放通道配色共 6 张深色截图
  src/test/java/com/liyifan/onewake/ui/screenshots/SettingsScreenshotTest.kt: Roborazzi 权限与设置截图测试，记录 permission_guide_dark、permission_guide_all_granted_dark、settings_dark 与 update_settings_card_dark 4 张深色截图
  src/test/java/com/liyifan/onewake/ui/screenshots/MultiConfigScreenshotTest.kt: Roborazzi 多配置截图测试（首页/编辑页/权限页 × 360/400/411dp × 字号 1.0/1.15 共 18 张 m18_ 深色基线）
  src/test/java/com/liyifan/onewake/ui/screenshots/M20ScreenshotTest.kt: Roborazzi M20 证据截图测试（前台响铃页、兜底外放响铃页、光唤醒页、首页响铃态、首页兜底外放态共 5 张 m20_ 深色截图）
  src/test/java/com/liyifan/onewake/ui/screenshots/M21ScreenshotTest.kt: Roborazzi M21 证据截图测试（熄屏响铃页、熄屏光唤醒页、后台点亮 heads-up 横幅兜底态共 3 张 m21_ 深色截图）
  src/test/java/com/liyifan/onewake/ui/screenshots/M23ScreenshotTest.kt: Roborazzi M23 证据截图测试（光唤醒页浅色、光唤醒进行中首页状态卡、光唤醒进行中设置页、锁屏光唤醒页共 4 张 m23_ 截图）
  src/test/java/com/liyifan/onewake/ui/screenshots/M24ScreenshotTest.kt: Roborazzi M24 证据截图测试（更新横幅 AVAILABLE 主/次/文字按钮层级在编辑页/设置页底部队列与编辑页滚动到底末尾内边距、光唤醒页内状态条在设置页/编辑页/权限页/事件记录页、关键渠道关闭首页告警、权限页「系统通知已关闭」共 9 张 m24_ 截图）
  src/test/java/com/liyifan/onewake/M26RingPageAlwaysOnTest.kt: M26 响铃页常亮测试（全通道展示期间 FLAG_KEEP_SCREEN_ON、确认/贪睡/停用后移除常亮并结束页面、多闹钟确认主闹钟后继续响铃仍常亮）
  src/test/java/com/liyifan/onewake/M26RingPageMinimizeTest.kt: M26 响铃页返回最小化测试（系统返回拉起首页回家意图并通知服务最小化、保留响铃会话与移除常亮、MainActivity 收到 EXTRA_NAVIGATE_HOME 从设置页回到首页）
  src/test/java/com/liyifan/onewake/M26RingingBarTest.kt: M26 二级页响铃状态条测试（设置/编辑/权限/事件页显示通道文案与长按 1 秒「我醒了」、不遮挡返回/保存/去设置/清空记录、编辑页不重排、确认后清除状态条、首页不重复）
  src/test/java/com/liyifan/onewake/M26LightWakeToRingingHandoffTest.kt: M26 光唤醒到响铃真实交接回归测试（真实服务触发 T_start 结束光唤醒并开始响铃后 RingActivity 仍前台且显示响铃页、OPEN_RING 复用 onNewIntent 不结束页面、会话结束先于响铃广播的时刻不误 finish、背景保持光唤醒亮色）
  src/test/java/com/liyifan/onewake/M26RingingTransitionTest.kt: M26 光唤醒转响铃逐帧亮度测试（真实 RingActivity 转场 200ms 逐帧背景亮度 ≥ 转场前 90%，打印 M26TRANSITION 采样行）
  src/test/java/com/liyifan/onewake/platform/M26MinimizedNotificationTest.kt: M26 最小化通知动作测试（最小化后前台静默通知带「我醒了」动作打开响铃页、抑制自动拉起含后续新闹钟、全部确认后复位并恢复直拉）
  src/test/java/com/liyifan/onewake/M25SessionUiTest.kt: M25 会话界面测试（过期会话丢弃后首页无幻影响铃与 SESSION_EXPIRED 事件、时效内会话重新发送 RESUME 服务并在响铃页显示真实外放秒数、无活动会话时「我醒了」清除首页响铃态、多闹钟合并首页与响铃页及全部确认、RingActivity onNewIntent 完整重置上一闹钟状态）
  src/test/java/com/liyifan/onewake/M25LightWakeTimeoutTest.kt: M25 光唤醒超时测试（宽限期终点兜底广播排定、宽限期内保留会话与即将响铃通知、超时 tick 写 END_TIMEOUT 并取消通知、停用闹钟 tick 结束、reconcile 不在 T_start 误结束、光唤醒页 ticker 超时退出、onResume 超时退出、ACTION_ALARMS_CHANGED 停用立即退出、onResume 删除立即退出）
  src/test/java/com/liyifan/onewake/platform/M25MultiAlarmTest.kt: M25 多闹钟重叠测试（A/B 独立 deadline 与 activeChannel、事件归属正确、确认 A 不影响 B 且迟到 deadline 不复活、deadline 按 intent alarmId 加载规则、confirm all 清空全部并逐个写 CONFIRMED）
  src/test/java/com/liyifan/onewake/platform/M25RingingSessionRecoveryTest.kt: M25 会话恢复测试（RingingSessionRecovery 丢弃过期会话写 SESSION_EXPIRED 并停用仅一次闹钟、保留新鲜会话、缺失闹钟原因；服务 RESUME 恢复扬声器/震动/旧未知通道、已过 deadline 升级、过期丢弃、无会话确认广播 ringing=false、内存无会话确认清理存储）
  src/test/java/com/liyifan/onewake/ui/screenshots/M25ScreenshotTest.kt: Roborazzi M25 证据截图测试（过期会话丢弃后的首页、时效内恢复的兜底外放响铃页、多闹钟重叠的响铃页、光唤醒超时退出事件页共 4 张 m25_ 截图）
  src/test/java/com/liyifan/onewake/ui/screenshots/M26ScreenshotTest.kt: Roborazzi M26 证据截图测试（响铃页耳机/只震动/兜底外放三态、响铃中的设置页与编辑页状态条、光唤醒转响铃 100ms 中间帧共 6 张 m26_ 截图）
  src/test/screenshots/: Roborazzi 截图基线（alarm_list_headphone_dark、alarm_list_no_headphone_dark、alarm_list_degraded_dark、alarm_list_storage_error_dark、alarm_list_empty_dark、alarm_list_ringing_dark、alarm_list_ringing_speaker_dark、alarm_list_ringing_scrolled_bottom_dark、alarm_edit_new_dark、alarm_edit_strict_silent_dark、alarm_edit_advanced_dark、alarm_edit_light_wake_dark、dialog_delete_alarm_dark、dialog_disarm_alarm_dark、dialog_clear_events_dark、dialog_reset_storage_dark、permission_guide_dark、permission_guide_all_granted_dark、ringing_headphone_dark、ringing_vibrate_dark、ringing_speaker_dark、ringing_snooze_dark、ringing_hold_progress_dark、ringing_light_wake_bright_dark、ringing_light_wake_speaker_dark、ringing_light_wake_snooze_dark、ringing_light_wake_hold_progress_dark、light_wake_early_dark、light_wake_mid_dark、light_wake_full_dark、trial_countdown_dark、trial_simulating_dark、trial_finished_dark、event_log_dark、update_banner_available_dark、update_banner_downloading_dark、update_banner_waiting_wifi_dark、update_banner_error_dark、update_banner_ready_dark、update_settings_card_dark、settings_dark、component_overview_dark 共 42 张；另含 M18 多配置 18 张：m18_home/edit/permission_w360|w400|w411_f100|f115；M19 证据 10 张：m19_edit_top_dark、m19_edit_mid_dark、m19_edit_bottom_dark、m19_edit_advanced_dark、m19_edit_strict_silent_dark、m19_time_dialog_dark、m19_trial_countdown_dark、m19_trial_simulating_dark、m19_trial_finished_dark、m19_event_log_dark；M20 证据 5 张：m20_ringing_foreground_dark、m20_ringing_speaker_fallback_dark、m20_light_wake_dark、m20_home_ringing_dark、m20_home_ringing_speaker_fallback_dark；M21 证据 3 张：m21_ringing_lockscreen_dark、m21_light_wake_lockscreen_dark、m21_background_heads_up_fallback_dark；M23 证据 4 张：m23_light_wake_light、m23_home_light_wake_active、m23_settings_light_wake_active、m23_light_wake_lockscreen；M24 证据 9 张：m24_update_banner_available_edit、m24_update_banner_available_settings、m24_update_banner_edit_scrolled_bottom、m24_light_wake_bar_settings、m24_light_wake_bar_edit、m24_light_wake_bar_permissions、m24_light_wake_bar_events、m24_home_notification_off、m24_permission_notification_off 共 95 张；M25 证据 4 张：m25_home_expired_session_cleared、m25_ringing_recovered_in_time、m25_ringing_multi_alarm、m25_light_wake_timeout_exit；M26 证据 6 张：m26_ringing_headphone、m26_ringing_vibrate、m26_ringing_speaker、m26_ringing_bar_settings、m26_ringing_bar_edit、m26_ringing_transition_mid 共 101 张）

protocol: 变更时更新此头部，然后检查 CLAUDE.md
