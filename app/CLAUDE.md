module: app/
level: L2
parent: ../CLAUDE.md

members:
  build.gradle.kts: Android 应用模块构建（applicationId com.liyifan.onewake，compileSdk 36，minSdk 26，targetSdk 36），依赖 :core
  src/main/AndroidManifest.xml: 应用清单，注册 MainActivity，不声明任何权限
  src/main/java/com/liyifan/onewake/MainActivity.kt: M1 最小启动壳，显示应用名
  src/main/res/values/strings.xml: 字符串资源 app_name

protocol: 变更时更新此头部，然后检查 CLAUDE.md
