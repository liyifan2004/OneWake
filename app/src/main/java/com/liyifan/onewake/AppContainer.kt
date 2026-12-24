// [INPUT]: 依赖 storage 包的 JsonAlarmRepository/EventLog/WakeSessionStore、platform 包的 AlarmScheduler/RouteDetector/NotificationHelper 与 java.io.File
// [OUTPUT]: 提供 OneWakeApplication 与 Context.appContainer() 扩展，统一持有闹钟仓库、事件记录、会话存储、调度器、路由检测器与通知助手
// [POS]: app 模块的依赖容器。Application 启动时创建单例，Activity、Service 与 Receiver 通过 appContainer() 取用；调度器通过会话存储跳过正在响铃的闹钟（R13）并保留贪睡顺延的 T_start。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Context
import com.liyifan.onewake.core.storage.AlarmRepository
import com.liyifan.onewake.core.storage.EventLog
import com.liyifan.onewake.core.storage.JsonAlarmRepository
import com.liyifan.onewake.core.storage.WakeSessionStore
import com.liyifan.onewake.platform.AlarmScheduler
import com.liyifan.onewake.platform.NotificationHelper
import com.liyifan.onewake.platform.RouteDetector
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

    init {
        notifications.ensureChannels()
    }

    companion object {
        const val ALARMS_FILE_NAME = "alarms.json"
        const val EVENTS_FILE_NAME = "events.log"
        const val SESSION_FILE_NAME = "wake_session.json"
    }
}

class OneWakeApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

fun Context.appContainer(): AppContainer = (applicationContext as OneWakeApplication).container
