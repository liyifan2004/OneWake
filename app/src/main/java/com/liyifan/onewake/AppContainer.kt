// [INPUT]: 依赖 storage 包的 JsonAlarmRepository/EventLog/WakeSessionStore、platform 包的 AlarmScheduler/RouteDetector/NotificationHelper、update 包的 UpdateStore/UpdateFiles/UpdateVerifier/UpdateDownloader/UpdateManager/UpdateWorkScheduler 与 java.io.File
// [OUTPUT]: 提供 OneWakeApplication 与 Context.appContainer() 扩展，统一持有闹钟仓库、事件记录、会话存储、调度器、路由检测器、通知助手与自动更新的状态存储、文件、校验器、下载器、管理器；Application 启动时登记周期检查任务
// [POS]: app 模块的依赖容器。Application 启动时创建单例，Activity、Service、Worker 与 Receiver 通过 appContainer() 取用；调度器通过会话存储跳过正在响铃的闹钟（R13）并保留贪睡顺延的 T_start。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import com.liyifan.onewake.core.storage.AlarmRepository
import com.liyifan.onewake.core.storage.EventLog
import com.liyifan.onewake.core.storage.JsonAlarmRepository
import com.liyifan.onewake.core.storage.WakeSessionStore
import com.liyifan.onewake.platform.AlarmScheduler
import com.liyifan.onewake.platform.NotificationHelper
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
    val scheduler: AlarmScheduler = AlarmScheduler(
        context = appContext,
        ringingAlarmId = { sessionStore.activeRingingSession()?.alarmId },
        snoozedStartMillis = { alarmId -> sessionStore.snoozeState(alarmId)?.nextStartMillis },
    )
    val routeDetector: RouteDetector = RouteDetector(appContext)
    val notifications: NotificationHelper = NotificationHelper(appContext)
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
        UpdateWorkScheduler.schedulePeriodic(this)
    }
}

fun Context.appContainer(): AppContainer = (applicationContext as OneWakeApplication).container
