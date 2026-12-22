module: app/
level: L2
parent: ../CLAUDE.md

members:
  build.gradle.kts: Android 应用模块构建（applicationId com.liyifan.onewake，compileSdk 36，minSdk 26，targetSdk 36），依赖 :core 与 Compose，启用 Roborazzi
  src/main/AndroidManifest.xml: 应用清单，声明 10 项权限（无 INTERNET）、MainActivity、RingActivity、AlarmRingingService 与四个 Receiver
  src/main/java/com/liyifan/onewake/AppContainer.kt: OneWakeApplication 与 Context.appContainer() 依赖容器
  src/main/java/com/liyifan/onewake/MainActivity.kt: 入口 Activity（M1 占位，后续接入 Compose 首页）
  src/main/java/com/liyifan/onewake/RingActivity.kt: 锁屏可见的响铃页宿主，长按确认后向服务发送 Confirm
  src/main/java/com/liyifan/onewake/platform/AlarmIntents.kt: 闹钟动作常量、extra 键与 PendingIntent 工厂
  src/main/java/com/liyifan/onewake/platform/AlarmScheduler.kt: AlarmManager 调度器，登记 T_start/T_deadline，缺精确权限时降级 setWindow
  src/main/java/com/liyifan/onewake/platform/OutputRouteClassifier.kt: 以输出设备类型集合判定 HEADPHONE/SPEAKER 的纯规则
  src/main/java/com/liyifan/onewake/platform/RouteDetector.kt: 每次查询 GET_DEVICES_OUTPUTS 的实际路由检测器
  src/main/java/com/liyifan/onewake/platform/Vibrations.kt: 一次性震动与震动器获取封装
  src/main/java/com/liyifan/onewake/platform/NotificationHelper.kt: 静音通知渠道、响铃全屏通知与断连提醒通知
  src/main/java/com/liyifan/onewake/platform/AlarmOutputController.kt: 耳机/扬声器/震动输出执行器，R5 音量策略与 R10 内置扬声器路由
  src/main/java/com/liyifan/onewake/platform/AlarmRingingService.kt: 前台响铃服务，驱动引擎并落地 EngineEffect
  src/main/java/com/liyifan/onewake/platform/AlarmTriggerReceiver.kt: T_start/T_deadline 广播入口，启动响铃服务
  src/main/java/com/liyifan/onewake/platform/BootCompletedReceiver.kt: 开机重排所有启用闹钟
  src/main/java/com/liyifan/onewake/platform/DisconnectAlertReceiver.kt: 耳机断开广播入口，按窗口排期防抖复查
  src/main/java/com/liyifan/onewake/platform/DisconnectRecheckReceiver.kt: 防抖到期复查并用引擎 R4 判定，震动一次 + 通知
  src/main/java/com/liyifan/onewake/ui/RingingScreen.kt: 响铃页纯展示组件与长按 1 秒确认按钮
  src/main/java/com/liyifan/onewake/ui/theme/OneWakeTheme.kt: 深色暖调 Compose 主题
  src/main/res/values/strings.xml: 全局字符串资源
  src/test/java/com/liyifan/onewake/platform/OutputRouteClassifierTest.kt: 输出路由分类测试

protocol: 变更时更新此头部，然后检查 CLAUDE.md
