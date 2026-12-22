module: app/
level: L2
parent: ../CLAUDE.md

members:
  build.gradle.kts: Android 应用模块构建（applicationId com.liyifan.onewake，compileSdk 36，minSdk 26，targetSdk 36），依赖 :core 与 Compose，启用 Roborazzi
  src/main/AndroidManifest.xml: 应用清单，声明 10 项权限（无 INTERNET）、MainActivity、RingActivity、AlarmRingingService 与四个 Receiver
  src/main/java/com/liyifan/onewake/AppContainer.kt: OneWakeApplication 与 Context.appContainer() 依赖容器
  src/main/java/com/liyifan/onewake/MainActivity.kt: 入口 Activity，Compose 首页/编辑页/权限引导页状态机与持久化调度回调
  src/main/java/com/liyifan/onewake/RingActivity.kt: 锁屏可见的响铃页宿主，长按确认后向服务发送 Confirm
  src/main/java/com/liyifan/onewake/platform/AlarmIntents.kt: 闹钟动作常量、extra 键与 PendingIntent 工厂
  src/main/java/com/liyifan/onewake/platform/AlarmScheduler.kt: AlarmManager 调度器，登记 T_start/T_deadline，缺精确权限时降级 setWindow
  src/main/java/com/liyifan/onewake/platform/OutputRouteClassifier.kt: 以输出设备类型集合判定 HEADPHONE/SPEAKER 的纯规则
  src/main/java/com/liyifan/onewake/platform/RouteDetector.kt: 每次查询 GET_DEVICES_OUTPUTS 的实际路由检测器
  src/main/java/com/liyifan/onewake/platform/SpeakerRouteSelector.kt: R10 纯规则，在输出设备列表中定位内置扬声器下标
  src/main/java/com/liyifan/onewake/platform/Vibrations.kt: 一次性震动与震动器获取封装
  src/main/java/com/liyifan/onewake/platform/NotificationHelper.kt: 静音通知渠道、响铃全屏通知与断连提醒通知
  src/main/java/com/liyifan/onewake/platform/AlarmOutputController.kt: 耳机/扬声器/震动输出执行器，R5 音量策略与 R10 内置扬声器路由
  src/main/java/com/liyifan/onewake/platform/AlarmRingingService.kt: 前台响铃服务，驱动引擎并落地 EngineEffect
  src/main/java/com/liyifan/onewake/platform/AlarmTriggerReceiver.kt: T_start/T_deadline 广播入口，启动响铃服务
  src/main/java/com/liyifan/onewake/platform/BootCompletedReceiver.kt: 开机重排所有启用闹钟
  src/main/java/com/liyifan/onewake/platform/DisconnectAlertReceiver.kt: 耳机断开广播入口，按窗口排期防抖复查
  src/main/java/com/liyifan/onewake/platform/DisconnectRecheckReceiver.kt: 防抖到期复查并用引擎 R4 判定，震动一次 + 通知
  src/main/java/com/liyifan/onewake/ui/AlarmFormatting.kt: 时间与兜底时刻纯格式化函数
  src/main/java/com/liyifan/onewake/ui/AlarmListActions.kt: 列表页回调集合数据类
  src/main/java/com/liyifan/onewake/ui/AlarmListScreen.kt: 首页闹钟列表、规则一句话、开关、精确闹钟降级提示与新建按钮
  src/main/java/com/liyifan/onewake/ui/AlarmEditScreen.kt: 新建/编辑页，时间、重复、模式三选一与进阶折叠参数
  src/main/java/com/liyifan/onewake/ui/PermissionGuideItem.kt: 权限引导条目数据类
  src/main/java/com/liyifan/onewake/ui/PermissionGuideScreen.kt: 权限引导页纯展示组件
  src/main/java/com/liyifan/onewake/ui/RingingScreen.kt: 响铃页纯展示组件与长按 1 秒确认按钮
  src/main/java/com/liyifan/onewake/ui/theme/OneWakeTheme.kt: 深色暖调 Compose 主题
  src/main/res/values/strings.xml: 全局字符串资源
  src/test/java/com/liyifan/onewake/platform/OutputRouteClassifierTest.kt: 输出路由分类测试
  src/test/java/com/liyifan/onewake/platform/SpeakerRouteSelectorTest.kt: R10 内置扬声器选择测试
  src/test/java/com/liyifan/onewake/ui/screenshots/ScreenshotTest.kt: Roborazzi 截图测试，记录 7 张深色页面截图
  src/test/screenshots/: Roborazzi 截图基线（alarm_list_dark、alarm_list_degraded_dark、alarm_edit_new_dark、alarm_edit_advanced_dark、permission_guide_dark、ringing_headphone_dark、ringing_speaker_dark）

protocol: 变更时更新此头部，然后检查 CLAUDE.md
