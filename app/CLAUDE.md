module: app/
level: L2
parent: ../CLAUDE.md

members:
  build.gradle.kts: Android 应用模块构建（applicationId com.liyifan.onewake，compileSdk 36，minSdk 26，targetSdk 36），依赖 :core 与 Compose，启用 Roborazzi
  src/main/AndroidManifest.xml: 应用清单，声明 10 项权限（无 INTERNET）、MainActivity、RingActivity、AlarmRingingService 与四个 Receiver（系统重排含开机/时区/时间/应用更新四类广播）
  src/main/java/com/liyifan/onewake/AppContainer.kt: OneWakeApplication 与 Context.appContainer() 依赖容器，持有闹钟仓库、事件记录、会话存储、调度器、路由检测器与通知助手
  src/main/java/com/liyifan/onewake/MainActivity.kt: 入口 Activity，Compose 首页/编辑页/权限引导页/事件记录页/试跑页状态机，实时路由刷新与持久化调度回调
  src/main/java/com/liyifan/onewake/RingActivity.kt: 锁屏可见的响铃页宿主，长按确认后发送 Confirm，次要动作发送 Disarm
  src/main/java/com/liyifan/onewake/TrialRoute.kt: 试跑页宿主，监听路由广播转交 TrialSession 并按阶段渲染 TrialScreen
  src/main/java/com/liyifan/onewake/TrialSession.kt: 试跑会话状态持有者，10 秒倒计时后用严格静音引擎模拟输出，绝不触发兜底扬声器
  src/main/java/com/liyifan/onewake/platform/AlarmIntents.kt: 闹钟动作常量、extra 键与 PendingIntent 工厂
  src/main/java/com/liyifan/onewake/platform/AlarmScheduler.kt: AlarmManager 调度器，登记 T_start/T_deadline，常规刷新跳过响铃中闹钟并保护其 deadline（R13），Start 时登记下次重复
  src/main/java/com/liyifan/onewake/platform/OutputRouteClassifier.kt: 以输出设备类型集合判定 HEADPHONE/SPEAKER、定位耳机设备与校验 routedDevice 类型的纯规则
  src/main/java/com/liyifan/onewake/platform/RouteDetector.kt: 每次查询 GET_DEVICES_OUTPUTS 的实际路由检测器，返回内置扬声器与耳机设备
  src/main/java/com/liyifan/onewake/platform/SpeakerRouteSelector.kt: R10 纯规则，在输出设备列表中定位内置扬声器下标
  src/main/java/com/liyifan/onewake/platform/NoisyPolicy.kt: R15 纯规则，becoming noisy 广播仅在耳机通道停声
  src/main/java/com/liyifan/onewake/platform/Vibrations.kt: 一次性震动与震动器获取封装
  src/main/java/com/liyifan/onewake/platform/NotificationHelper.kt: 静音通知渠道、响铃全屏通知（仅「我醒了」动作）、占位前台通知、POST_NOTIFICATIONS 检查与断连提醒通知
  src/main/java/com/liyifan/onewake/platform/AlarmOutputController.kt: 耳机/扬声器/震动输出执行器，内置渐强音优先、系统默认闹铃兜底、R5 音量策略、R10 扬声器路由与 R11 耳机绑定校验
  src/main/java/com/liyifan/onewake/platform/AlarmRingingService.kt: 前台响铃服务，先 startForeground 再停止，驱动引擎并落地 EngineEffect，持久化 R12 会话与无通知权限直接拉起响铃页（R14）
  src/main/java/com/liyifan/onewake/platform/AlarmTriggerReceiver.kt: T_start/T_deadline 广播入口，启动响铃服务
  src/main/java/com/liyifan/onewake/platform/BootCompletedReceiver.kt: 开机、时区变化、时间变化与应用更新后重排所有启用闹钟
  src/main/java/com/liyifan/onewake/platform/DisconnectAlertReceiver.kt: 耳机断开广播入口，按窗口排期防抖复查
  src/main/java/com/liyifan/onewake/platform/DisconnectRecheckReceiver.kt: 防抖到期复查并用引擎 R4 判定，按持久化标记保证窗口内只提醒一次
  src/main/java/com/liyifan/onewake/ui/AlarmFormatting.kt: 时间与兜底时刻格式化、有序星期与下一启用闹钟选择纯函数
  src/main/java/com/liyifan/onewake/ui/AlarmListActions.kt: 列表页回调集合数据类
  src/main/java/com/liyifan/onewake/ui/BedtimeStatusUi.kt: 睡前状态卡数据类（耳机连接、下一个闹钟、音量、降级标记）
  src/main/java/com/liyifan/onewake/ui/BedtimeStatusCard.kt: 睡前状态卡（实时路由、将如何响、音量状态、降级提示、试跑按钮），无启用闹钟时只显示一次提示
  src/main/java/com/liyifan/onewake/ui/AlarmListScreen.kt: 首页闹钟列表、条件句规则、开关与新建按钮
  src/main/java/com/liyifan/onewake/ui/AlarmEditScreen.kt: 新建/编辑页，时间、重复、模式三选一与进阶折叠参数，系统返回键回到首页
  src/main/java/com/liyifan/onewake/ui/PermissionGuideItem.kt: 权限引导条目数据类
  src/main/java/com/liyifan/onewake/ui/PermissionGuideScreen.kt: 权限引导页纯展示组件，系统返回键回到首页
  src/main/java/com/liyifan/onewake/ui/EventLogScreen.kt: 事件记录页（最近 200 条倒序）与事件时间/类型标签格式化
  src/main/java/com/liyifan/onewake/ui/TrialPhase.kt: 试跑阶段枚举
  src/main/java/com/liyifan/onewake/ui/TrialScreen.kt: 试跑页纯展示组件（倒计时、试跑中、试跑完成）
  src/main/java/com/liyifan/onewake/ui/RingingScreen.kt: 响铃页纯展示组件、触摸与无障碍语义共用 1 秒长按门槛的「我醒了」按钮与「关闭并停用此闹钟」次要动作
  src/main/java/com/liyifan/onewake/ui/theme/OneWakeTheme.kt: 深色暖调 Compose 主题
  src/main/res/values/strings.xml: 全局字符串资源
  src/main/res/raw/ring_crescendo.wav: 内置渐强闹铃音（16kHz 单声道，6 段递增振幅）
  src/test/java/com/liyifan/onewake/platform/OutputRouteClassifierTest.kt: 输出路由分类与 R11 耳机设备定位/类型校验测试
  src/test/java/com/liyifan/onewake/platform/SpeakerRouteSelectorTest.kt: R10 内置扬声器选择测试
  src/test/java/com/liyifan/onewake/platform/NoisyPolicyTest.kt: R15 becoming noisy 停声判定测试
  src/test/java/com/liyifan/onewake/platform/AlarmSchedulerTest.kt: R13 调度测试（刷新跳过响铃闹钟、Start 登记下次重复、deadline 槽位轮换）
  src/test/java/com/liyifan/onewake/platform/AlarmRingingServiceTest.kt: 响铃服务测试（R12 会话持久化与恢复、先 startForeground、R14 直接拉起响铃页）
  src/test/java/com/liyifan/onewake/platform/DisconnectRecheckReceiverTest.kt: R4 断连复查去重与单条事件日志测试
  src/test/java/com/liyifan/onewake/platform/BootCompletedReceiverTest.kt: 四类系统广播重排与非白名单动作忽略测试
  src/test/java/com/liyifan/onewake/ui/AlarmFormattingTest.kt: 兜底时刻、下一闹钟与事件标签格式化测试
  src/test/java/com/liyifan/onewake/ui/StringsTest.kt: 严格静音与通知权限降级文案测试
  src/test/java/com/liyifan/onewake/ui/BedtimeStatusCardTest.kt: 无启用闹钟时单条提示测试
  src/test/java/com/liyifan/onewake/ui/RingingScreenTest.kt: 无障碍语义确认需完整长按 1 秒测试
  src/test/java/com/liyifan/onewake/ui/BackNavigationTest.kt: 编辑页与权限引导页系统返回键测试
  src/test/java/com/liyifan/onewake/ui/screenshots/ScreenshotTest.kt: Roborazzi 截图测试，记录 11 张深色页面截图
  src/test/screenshots/: Roborazzi 截图基线（alarm_list_headphone_dark、alarm_list_no_headphone_dark、alarm_list_degraded_dark、alarm_edit_new_dark、alarm_edit_advanced_dark、permission_guide_dark、ringing_headphone_dark、ringing_speaker_dark、trial_countdown_dark、trial_simulating_dark、event_log_dark）

protocol: 变更时更新此头部，然后检查 CLAUDE.md
