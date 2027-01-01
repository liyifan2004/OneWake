// [INPUT]: 依赖 storage 包的 JsonAlarmRepository/EventLog/WakeSessionStore/LightWakeSessionStore、platform 包的 AlarmScheduler/RouteDetector/AppForegroundTracker/NotificationHelper/LightWakeNotifier/LightWakeController、update 包的 UpdateStore/UpdateFiles/UpdateVerifier/UpdateDownloader/UpdateManager/UpdateWorkScheduler 与 java.io.File
// [OUTPUT]: 提供 OneWakeApplication 与 Context.appContainer() 扩展，统一持有闹钟仓库、事件记录、会话存储、光唤醒会话存储、调度器、路由检测器、前景追踪器、响铃页最小化标记 ringingMinimized、通知助手、光唤醒通知器、光唤醒会话协调器（lightWake）、响铃会话恢复守卫（ringingRecovery）、自动更新的状态存储、文件、校验器、下载器、管理器；Application 启动时登记 Activity 生命周期追踪与周期检查任务
// [POS]: app 模块的依赖容器。Application 启动时创建单例，Activity、Service、Worker 与 Receiver 通过 appContainer() 取用；前景追踪器记录当前恢复的 Activity 供唤醒呈现决策；调度器通过会话存储的 ringingAlarmIds 跳过全部正在响铃的闹钟（R13）并保留贪睡顺延的 T_start；ringingRecovery 供启动时校验时效并恢复会话。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.work.Configuration
import com.liyifan.onewake.core.storage.AlarmRepository
import com.liyifan.onewake.core.storage.EventLog
import com.liyifan.onewake.core.storage.JsonAlarmRepository
import com.liyifan.onewake.core.storage.LightWakeSessionStore
import com.liyifan.onewake.core.storage.WakeSessionStore
import com.liyifan.onewake.core.storage.activeRingingSession
import com.liyifan.onewake.platform.AlarmScheduler
import com.liyifan.onewake.platform.AppForegroundTracker
import com.liyifan.onewake.platform.LightWakeController
import com.liyifan.onewake.platform.LightWakeNotifier
import com.liyifan.onewake.platform.NotificationHelper
import com.liyifan.onewake.platform.RingingSessionRecovery
import com.liyifan.onewake.platform.RouteDetector
import com.liyifan.onewake.update.UpdateAppInfo
import com.liyifan.onewake.update.UpdateDownloader
import com.liyifan.onewake.update.UpdateFiles
import com.liyifan.onewake.update.UpdateManager
import com.liyifan.onewake.update.UpdateStore
import com.liyifan.onewake.update.UpdateVerifier
import com.liyifan.onewake.update.UpdateWorkScheduler
import com.liyifan.onewake.update.VersionContract
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val alarmRepository: AlarmRepository = JsonAlarmRepository(File(appContext.filesDir, ALARMS_FILE_NAME))
    val eventLog: EventLog = EventLog(File(appContext.filesDir, EVENTS_FILE_NAME))
    val sessionStore: WakeSessionStore = WakeSessionStore(File(appContext.filesDir, SESSION_FILE_NAME))
    val lightWakeSessionStore: LightWakeSessionStore = LightWakeSessionStore(File(appContext.filesDir, LIGHT_WAKE_SESSION_FILE_NAME))
    val scheduler: AlarmScheduler = AlarmScheduler(
        context = appContext,
        ringingAlarmId = { sessionStore.activeRingingSession()?.alarmId },
        snoozedStartMillis = { alarmId -> sessionStore.snoozeState(alarmId)?.nextStartMillis },
        ringingAlarmIds = { sessionStore.activeRingingSessions().map { it.alarmId }.toSet() },
    )
    val ringingRecovery: RingingSessionRecovery = RingingSessionRecovery(
        sessionStore = sessionStore,
        alarmRepository = alarmRepository,
        scheduler = scheduler,
        eventLog = eventLog,
    )
    val routeDetector: RouteDetector = RouteDetector(appContext)
    val foregroundTracker: AppForegroundTracker = AppForegroundTracker()

    @Volatile
    var ringingMinimized: Boolean = false

    val notifications: NotificationHelper = NotificationHelper(appContext)
    val lightWakeNotifier: LightWakeNotifier = LightWakeNotifier(appContext)
    val lightWake: LightWakeController = LightWakeController(
        context = appContext,
        sessionStore = sessionStore,
        lightWakeStore = lightWakeSessionStore,
        eventLog = eventLog,
        lightWakeNotifier = lightWakeNotifier,
        foregroundTracker = foregroundTracker,
    )
    val updateStore: UpdateStore = UpdateStore(appContext)
    val updateFiles: UpdateFiles = UpdateFiles(appContext.filesDir)
    val updateVerifier: UpdateVerifier = UpdateVerifier(appContext)
    val updateDownloader: UpdateDownloader = UpdateDownloader(
        VersionContract.userAgent(UpdateAppInfo.versionName(appContext)),
    )
    val updateManager: UpdateManager = UpdateManager(
        context = appContext,
        store = updateStore,
        files = updateFiles,
        verifier = updateVerifier,
        downloader = updateDownloader,
        notifications = notifications,
    )

    init {
        notifications.ensureChannels()
    }

    companion object {
        const val ALARMS_FILE_NAME = "alarms.json"
        const val EVENTS_FILE_NAME = "events.log"
        const val SESSION_FILE_NAME = "wake_session.json"
        const val LIGHT_WAKE_SESSION_FILE_NAME = "light_wake_session.json"
    }
}

class OneWakeApplication :
    Application(),
    Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerForegroundTracking()
        UpdateWorkScheduler.schedulePeriodic(this)
    }

    private fun registerForegroundTracking() {
        val tracker = container.foregroundTracker
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) {
                tracker.onActivityResumed(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                tracker.onActivityPaused(activity)
            }

            override fun onActivityStopped(activity: Activity) {
                tracker.onActivityPaused(activity)
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) {
                tracker.onActivityPaused(activity)
            }
        })
    }
}

fun Context.appContainer(): AppContainer = (applicationContext as OneWakeApplication).container
