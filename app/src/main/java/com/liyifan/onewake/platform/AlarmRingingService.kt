// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/SessionRecovery/EngineLogEvent/Alarm/AlarmSchedule/AlarmRepository/SnoozePolicy/SnoozePlan/WakeSessionStore、AlarmOutputController、RouteDetector、NoisyPolicy、AlarmScheduler、NotificationHelper、WakePresentationPolicy/AppForegroundTracker、EventLog、AlarmIntents 与 RingActivity
// [OUTPUT]: 提供 AlarmRingingService 前台服务：按 alarmId 维护多个并发响铃会话（LinkedHashMap 按开始时间先进先出驱动唯一输出，合并广播全部响铃闹钟 id），收到 T_start/T_deadline 时按 intent 的 alarmId 重新加载闹钟并驱动对应会话，支持 ACTION_SERVICE_RESUME 按持久化会话通道与兜底阶段恢复响铃、ACTION_SERVICE_CONFIRM_ALL 一次确认全部、ACTION_SERVICE_RING_MINIMIZED 记录响铃页最小化并在静默通知附加「我醒了」动作且抑制自动拉起响铃页，逐条落地 EngineEffect 且只在驱动会话上启停输出，持久化每条会话的 activeChannel 与首次外放时间戳，按屏幕亮灭 × 前台后台 × 锁屏切换通知与直接拉起，处理路由广播并始终广播响铃状态变化
// [POS]: platform 包的响铃执行中心。多闹钟重叠时各会话独立保存引擎状态与兜底截止；A 的 deadline 只作用于 A，确认 A 只结束 A 并把输出切换给下一条会话，全部结束才停止前台服务；首次开始外放时把首次外放时间戳写入 WakeSessionStore 的对应会话，供 RingActivity 计时。所有路径先 startForeground 再停止；前台点亮直接 startActivity 拉起 RingActivity 且通知为 ongoing 静默无动作；后台点亮保留 heads-up 兜底全屏通知；熄屏或锁屏保留 full-screen intent 与「我醒了」动作；无通知权限时直接拉起（R14）；每次输出前重新判定路由；断连立即停声转震动（R15 兜底阶段除外）；确认或关闭后清空该闹钟的贪睡计数。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.liyifan.onewake.OneWakeApplication
import com.liyifan.onewake.core.engine.EngineEffect
import com.liyifan.onewake.core.engine.EngineEvent
import com.liyifan.onewake.core.engine.EngineLogEvent
import com.liyifan.onewake.core.engine.SessionPhase
import com.liyifan.onewake.core.engine.SessionRecovery
import com.liyifan.onewake.core.engine.SessionState
import com.liyifan.onewake.core.engine.reduce
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.rules.SnoozePlan
import com.liyifan.onewake.core.rules.SnoozePolicy
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.StorageException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AlarmRingingService : Service() {
    private data class ActiveSession(
        val alarm: Alarm,
        val startAtMillis: Long,
        var state: SessionState,
    )

    private lateinit var container: com.liyifan.onewake.AppContainer
    private lateinit var outputController: AlarmOutputController
    private var wakeLock: PowerManager.WakeLock? = null
    private val sessions = LinkedHashMap<String, ActiveSession>()
    private var routeReceiverRegistered = false
    private var foregroundStarted = false

    private val driver: ActiveSession?
        get() = sessions.values.firstOrNull()

    private fun isDriver(alarmId: String): Boolean = sessions.keys.firstOrNull() == alarmId

    private val routeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                if (NoisyPolicy.shouldStopAudio(driver?.state?.activeChannel ?: OutputChannel.NONE)) {
                    outputController.stopAudioImmediately()
                }
                handleRouteChange(RouteState.SPEAKER)
            } else {
                handleRouteChange(forcedRoute = null)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = (application as OneWakeApplication).container
        outputController = AlarmOutputController(this, container.eventLog, container.routeDetector)
        registerRouteReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val alarmId = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID)
        if (action == AlarmIntents.ACTION_SERVICE_RING_MINIMIZED) {
            return handleRingPageMinimized()
        }
        val presentationMode = currentPresentationMode()
        val isTrigger = action == AlarmIntents.ACTION_SERVICE_START || action == AlarmIntents.ACTION_SERVICE_DEADLINE
        val triggerAlarm = if (isTrigger && alarmId != null) loadAlarm(alarmId) else null
        if (isTrigger && triggerAlarm?.enabled == true) {
            container.lightWake.endForRinging(triggerAlarm.id)
        }
        ensureForegroundForCommand(
            presentationMode,
            alarmId.takeIf { isTrigger && triggerAlarm?.enabled == true },
        )
        if (action == AlarmIntents.ACTION_SERVICE_CONFIRM_ALL) {
            handleConfirmAll()
            if (sessions.isEmpty()) {
                stopRinging()
            }
            return START_NOT_STICKY
        }
        if (action == null || alarmId == null) {
            if (sessions.isEmpty()) {
                stopRinging()
            }
            return START_NOT_STICKY
        }
        handleServiceAction(action, alarmId, triggerAlarm)
        if (sessions.isEmpty()) {
            stopRinging()
        }
        return START_NOT_STICKY
    }

    private fun handleRingPageMinimized(): Int {
        if (sessions.isEmpty()) {
            if (container.sessionStore.activeRingingSessions().isEmpty()) {
                container.ringingMinimized = false
            }
            stopSelf()
            return START_NOT_STICKY
        }
        container.ringingMinimized = true
        updateDriverNotification()
        return START_NOT_STICKY
    }

    private fun handleServiceAction(action: String, alarmId: String, triggerAlarm: Alarm?) {
        when (action) {
            AlarmIntents.ACTION_SERVICE_START, AlarmIntents.ACTION_SERVICE_DEADLINE ->
                handleTriggerAction(action, alarmId, triggerAlarm)
            AlarmIntents.ACTION_SERVICE_CONFIRM -> handleConfirm(alarmId)
            AlarmIntents.ACTION_SERVICE_DISARM -> handleDisarm(alarmId)
            AlarmIntents.ACTION_SERVICE_SNOOZE -> handleSnooze(alarmId)
            AlarmIntents.ACTION_SERVICE_RESUME -> handleResume(alarmId)
            else -> Unit
        }
    }

    private fun currentPresentationMode(): WakePresentationMode = WakePresentationPolicy.decide(
        appInForeground = container.foregroundTracker.isAppInForeground(),
        screenInteractive = isScreenInteractive(),
        keyguardLocked = isKeyguardLocked(),
    )

    private fun ensureForegroundForCommand(presentationMode: WakePresentationMode, alarmId: String?) {
        if (foregroundStarted) {
            return
        }
        startForeground(
            NotificationHelper.RINGING_NOTIFICATION_ID,
            container.notifications.buildPlaceholderRingingNotification(presentationMode, alarmId),
        )
        foregroundStarted = true
    }

    private fun handleTriggerAction(action: String, alarmId: String, alarm: Alarm?) {
        if (alarm == null || !alarm.enabled) {
            return
        }
        acquireWakeLock()
        if (action == AlarmIntents.ACTION_SERVICE_START) {
            startSession(alarm)
        } else {
            handleDeadline(alarmId, alarm)
        }
        if (sessions.isNotEmpty()) {
            updateDriverNotification()
            ensureConfirmEntry()
        }
    }

    private fun ensureConfirmEntry() {
        val current = driver ?: return
        if (current.state.phase != SessionPhase.RINGING || container.ringingMinimized) {
            return
        }
        val presentationMode = currentPresentationMode()
        val shouldLaunch = presentationMode == WakePresentationMode.FOREGROUND_DIRECT ||
            !container.notifications.canPostNotifications()
        if (!shouldLaunch) {
            return
        }
        startActivity(
            AlarmIntents.ringActivityIntent(this, current.alarm.id, current.state.activeChannel.name),
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (routeReceiverRegistered) {
            unregisterReceiver(routeReceiver)
            routeReceiverRegistered = false
        }
        outputController.stopAll()
        releaseWakeLock()
        container.notifications.cancelRingingNotification()
        broadcastRingingStopped()
        container.ringingMinimized = false
        sessions.clear()
        foregroundStarted = false
        super.onDestroy()
    }

    private fun startSession(alarm: Alarm) {
        val startAtMillis = System.currentTimeMillis()
        val session = ActiveSession(alarm, startAtMillis, SessionState())
        sessions[alarm.id] = session
        val snoozeCount = container.sessionStore.snoozeState(alarm.id)?.count ?: 0
        dispatch(alarm.id, EngineEvent.Arm(alarm, snoozeCount), sync = false)
        dispatch(
            alarm.id,
            EngineEvent.RouteChanged(container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers)),
            sync = false,
        )
        dispatch(alarm.id, EngineEvent.Start, sync = false)
        if (session.state.phase != SessionPhase.RINGING) {
            return
        }
        container.sessionStore.startRingingSession(alarm.id, startAtMillis, session.state.activeChannel)
        container.scheduler.onSessionStarted(alarm, startAtMillis)
        syncNotificationAndBroadcast(session)
    }

    private fun handleDeadline(alarmId: String, alarm: Alarm) {
        val session = sessions[alarmId]
        if (session != null && session.state.phase == SessionPhase.RINGING) {
            dispatch(alarmId, EngineEvent.Deadline)
            scheduleAfterDeadline(session.alarm)
            return
        }
        recoverFromDeadline(alarm, alarmId)
    }

    private fun recoverFromDeadline(alarm: Alarm, alarmId: String) {
        val stored = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == alarmId }
        if (stored == null) {
            broadcastRingState()
            return
        }
        val startAtMillis = stored.startAtMillis
        if (!SessionRecovery.canEscalateAtDeadline(alarm)) {
            container.eventLog.record(EngineLogEvent.DEADLINE_IGNORED.name, alarm.id)
            container.sessionStore.clearRingingSession(alarmId)
            sessions.remove(alarmId)
            if (sessions.isEmpty()) {
                outputController.stopAll()
            }
            broadcastRingState()
            return
        }
        val session = ActiveSession(
            alarm = alarm,
            startAtMillis = startAtMillis,
            state = SessionRecovery.restoreRingingState(
                alarm = alarm,
                route = container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers),
            ),
        )
        addSessionSorted(session)
        dispatch(alarm.id, EngineEvent.Deadline)
        scheduleAfterDeadline(alarm)
    }

    private fun handleResume(alarmId: String) {
        if (sessions.containsKey(alarmId)) {
            broadcastRingState()
            return
        }
        val stored = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == alarmId } ?: return
        val alarm = loadAlarm(alarmId)
        val nowMillis = System.currentTimeMillis()
        val expiredReason = SessionRecovery.expiryReason(alarm, stored.startAtMillis, nowMillis)
        if (alarm == null || expiredReason != null) {
            expireStoredSession(alarmId, alarm, expiredReason ?: SessionRecovery.EXPIRED_ALARM_MISSING)
            broadcastRingState()
            return
        }
        val route = container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers)
        val restoredChannel = resumeChannel(stored.activeChannel, route)
        val session = ActiveSession(
            alarm = alarm,
            startAtMillis = stored.startAtMillis,
            state = SessionRecovery.restoreRingingState(
                alarm = alarm,
                route = route,
                activeChannel = restoredChannel,
                fallbackActive = restoredChannel == OutputChannel.SPEAKER,
            ),
        )
        addSessionSorted(session)
        val deadlineAt = AlarmSchedule.deadlineMillisOrNull(alarm, stored.startAtMillis)
        val deadlinePassed = deadlineAt != null && nowMillis >= deadlineAt
        if (restoredChannel != OutputChannel.SPEAKER && deadlinePassed && SessionRecovery.canEscalateAtDeadline(alarm)) {
            dispatch(alarmId, EngineEvent.Deadline)
            scheduleAfterDeadline(alarm)
        } else {
            if (isDriver(alarmId)) {
                startOutput(restoredChannel, alarm)
            }
            if (restoredChannel == OutputChannel.SPEAKER) {
                if (stored.speakerStartedAtMillis == null) {
                    recordSpeakerStarted(alarm)
                }
                container.scheduler.onDeadlineElapsed(alarm, nowMillis)
            } else {
                container.scheduler.onSessionStarted(alarm, stored.startAtMillis)
            }
            syncNotificationAndBroadcast(session)
        }
        if (sessions.isNotEmpty()) {
            updateDriverNotification()
            ensureConfirmEntry()
        }
    }

    private fun resumeChannel(channel: OutputChannel?, route: RouteState): OutputChannel = when (channel) {
        OutputChannel.SPEAKER -> OutputChannel.SPEAKER
        OutputChannel.HEADPHONE -> if (route == RouteState.HEADPHONE) OutputChannel.HEADPHONE else OutputChannel.VIBRATE
        else -> OutputChannel.VIBRATE
    }

    private fun expireStoredSession(alarmId: String, alarm: Alarm?, reason: String) {
        container.sessionStore.clearRingingSession(alarmId)
        container.sessionStore.clearSnooze(alarmId)
        container.eventLog.record(SessionRecovery.EVENT_SESSION_EXPIRED, alarmId, reason)
        if (alarm != null && alarm.enabled && alarm.days.isEmpty()) {
            disableAlarm(alarm)
        }
    }

    private fun addSessionSorted(session: ActiveSession) {
        sessions[session.alarm.id] = session
        val sorted = sessions.values.sortedBy { it.startAtMillis }
        sessions.clear()
        sorted.forEach { sortedSession -> sessions[sortedSession.alarm.id] = sortedSession }
    }

    private fun scheduleAfterDeadline(alarm: Alarm) {
        container.scheduler.onDeadlineElapsed(alarm, System.currentTimeMillis())
    }

    private fun handleConfirm(alarmId: String) {
        val session = sessions[alarmId]
        if (session == null) {
            handleConfirmWithoutSession(alarmId)
            return
        }
        val wasDriver = isDriver(alarmId)
        dispatch(alarmId, EngineEvent.Confirm(), sync = false)
        if (session.state.phase != SessionPhase.CONFIRMED) {
            broadcastRingState()
            return
        }
        container.sessionStore.clearRingingSession(alarmId)
        container.sessionStore.clearSnooze(alarmId)
        sessions.remove(alarmId)
        finishAlarmAfterConfirm(session.alarm)
        if (wasDriver) {
            onDriverChanged()
        } else {
            broadcastRingState()
        }
    }

    private fun handleConfirmWithoutSession(alarmId: String) {
        val stored = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == alarmId }
        if (stored != null) {
            container.sessionStore.clearRingingSession(alarmId)
            container.sessionStore.clearSnooze(alarmId)
            val alarm = loadAlarm(alarmId)
            if (alarm != null) {
                container.eventLog.record(EngineLogEvent.CONFIRMED.name, alarm.id)
                finishAlarmAfterConfirm(alarm)
            }
        }
        if (sessions.isEmpty()) {
            outputController.stopAll()
        }
        broadcastRingState()
    }

    private fun handleConfirmAll() {
        val finished = mutableListOf<Alarm>()
        val activeIds = sessions.keys.toList()
        for (alarmId in activeIds) {
            val session = sessions[alarmId] ?: continue
            dispatch(alarmId, EngineEvent.Confirm(), sync = false)
            container.sessionStore.clearRingingSession(alarmId)
            container.sessionStore.clearSnooze(alarmId)
            sessions.remove(alarmId)
            finished += session.alarm
        }
        for (stored in container.sessionStore.activeRingingSessions()) {
            container.sessionStore.clearRingingSession(stored.alarmId)
            container.sessionStore.clearSnooze(stored.alarmId)
            val alarm = loadAlarm(stored.alarmId) ?: continue
            container.eventLog.record(EngineLogEvent.CONFIRMED.name, alarm.id)
            finished += alarm
        }
        outputController.stopAll()
        finished.forEach(::finishAlarmAfterConfirm)
        broadcastRingState()
    }

    private fun onDriverChanged() {
        val next = driver
        if (next == null) {
            outputController.stopAll()
            broadcastRingState()
            return
        }
        if (next.state.phase != SessionPhase.RINGING) {
            broadcastRingState()
            return
        }
        startOutput(next.state.activeChannel, next.alarm)
        syncNotificationAndBroadcast(next)
        ensureConfirmEntry()
    }

    private fun handleSnooze(alarmId: String) {
        val session = sessions[alarmId]
        if (session != null && session.state.phase == SessionPhase.RINGING) {
            val wasDriver = isDriver(alarmId)
            dispatch(alarmId, EngineEvent.Snooze(System.currentTimeMillis()), sync = false)
            if (session.state.phase == SessionPhase.CONFIRMED) {
                sessions.remove(alarmId)
                if (wasDriver) {
                    onDriverChanged()
                } else {
                    broadcastRingState()
                }
            } else {
                broadcastRingState()
            }
            return
        }
        val stored = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == alarmId }
        if (stored == null) {
            broadcastRingState()
            return
        }
        val alarm = loadAlarm(alarmId)
        if (alarm == null) {
            container.sessionStore.clearRingingSession(alarmId)
            broadcastRingState()
            return
        }
        val snoozeCount = container.sessionStore.snoozeState(alarmId)?.count ?: 0
        val plan = SnoozePolicy.plan(alarm, System.currentTimeMillis(), snoozeCount) ?: run {
            broadcastRingState()
            return
        }
        container.scheduler.cancelDeadline(alarmId)
        applySnoozePlan(alarm, plan)
        if (sessions.isEmpty()) {
            outputController.stopAll()
        }
        broadcastRingState()
    }

    private fun applySnoozePlan(alarm: Alarm, plan: SnoozePlan) {
        container.sessionStore.recordSnooze(alarm.id, plan.nextStartMillis, plan.snoozeCount)
        container.sessionStore.clearRingingSession(alarm.id)
        container.scheduler.schedule(alarm)
        container.eventLog.record(EngineLogEvent.SNOOZED.name, alarm.id, formatSnoozeDetail(plan))
    }

    private fun formatSnoozeDetail(plan: SnoozePlan): String {
        val nextStart = Instant.ofEpochMilli(plan.nextStartMillis).atZone(ZoneId.systemDefault()).format(SNOOZE_TIME_FORMATTER)
        return "第${plan.snoozeCount}次 · 新 T_start $nextStart"
    }

    private fun handleDisarm(alarmId: String) {
        val session = sessions[alarmId]
        if (session != null) {
            val wasDriver = isDriver(alarmId)
            dispatch(alarmId, EngineEvent.Disarm, sync = false)
            container.sessionStore.clearRingingSession(alarmId)
            container.sessionStore.clearSnooze(alarmId)
            sessions.remove(alarmId)
            disableAlarm(session.alarm)
            if (wasDriver) {
                onDriverChanged()
            } else {
                broadcastRingState()
            }
            return
        }
        val alarm = loadAlarm(alarmId)
        container.sessionStore.clearRingingSession(alarmId)
        container.sessionStore.clearSnooze(alarmId)
        if (alarm != null) {
            disableAlarm(alarm)
        } else if (sessions.isEmpty()) {
            outputController.stopAll()
        }
        broadcastRingState()
    }

    private fun handleRouteChange(forcedRoute: RouteState?) {
        if (sessions.isEmpty()) {
            return
        }
        val ids = sessions.keys.toList()
        for (alarmId in ids) {
            val session = sessions[alarmId] ?: continue
            if (session.state.phase == SessionPhase.RINGING) {
                val route = forcedRoute ?: container.routeDetector.currentRoute(session.alarm.bluetoothDevicesAreSpeakers)
                dispatch(alarmId, EngineEvent.RouteChanged(route), sync = false)
            }
        }
        syncAfterBatch()
    }

    private fun syncAfterBatch() {
        sessions.values.forEach { session ->
            if (session.state.phase == SessionPhase.RINGING) {
                persistActiveChannel(session)
            }
        }
        updateDriverNotification()
        broadcastRingState()
    }

    private fun dispatch(alarmId: String, event: EngineEvent, sync: Boolean = true) {
        val session = sessions[alarmId] ?: return
        val (nextState, effects) = reduce(session.state, event)
        session.state = nextState
        applyEffects(session, effects)
        if (sync) {
            syncNotificationAndBroadcast(session)
        }
    }

    private fun applyEffects(session: ActiveSession, effects: List<EngineEffect>) {
        for (effect in effects) {
            when (effect) {
                is EngineEffect.StartOutput -> if (isDriver(session.alarm.id)) {
                    startOutput(effect.channel, session.alarm)
                }
                EngineEffect.StopOutput -> if (isDriver(session.alarm.id)) {
                    outputController.stopAll()
                }
                EngineEffect.DisconnectAlert -> {
                    outputController.vibrateOnce()
                    container.notifications.showDisconnectAlert(session.alarm)
                }
                is EngineEffect.Log -> container.eventLog.record(effect.event.name, session.alarm.id)
                EngineEffect.CancelDeadline -> container.scheduler.cancelDeadline(session.alarm.id)
                is EngineEffect.ScheduleSnooze -> applySnoozePlan(session.alarm, effect.plan)
            }
        }
    }

    private fun startOutput(channel: OutputChannel, alarm: Alarm) {
        val route = container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers)
        if (channel == OutputChannel.HEADPHONE && route != RouteState.HEADPHONE) {
            handleRouteChange(RouteState.SPEAKER)
            return
        }
        if (channel == OutputChannel.SPEAKER) {
            recordSpeakerStarted(alarm)
        }
        outputController.start(channel, alarm)
    }

    private fun recordSpeakerStarted(alarm: Alarm) {
        try {
            container.sessionStore.recordSpeakerStarted(alarm.id, System.currentTimeMillis())
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", alarm.id, error.message.orEmpty())
        }
    }

    private fun syncNotificationAndBroadcast(session: ActiveSession) {
        if (session.state.phase == SessionPhase.RINGING) {
            persistActiveChannel(session)
            if (isDriver(session.alarm.id)) {
                updateDriverNotification()
            }
        }
        broadcastRingState()
    }

    private fun updateDriverNotification() {
        val current = driver ?: return
        if (current.state.phase != SessionPhase.RINGING) {
            return
        }
        container.notifications.updateRingingNotification(
            current.alarm,
            current.state.activeChannel,
            currentPresentationMode(),
            includeConfirmAction = container.ringingMinimized,
        )
    }

    private fun persistActiveChannel(session: ActiveSession) {
        try {
            container.sessionStore.recordActiveChannel(session.alarm.id, session.state.activeChannel)
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", session.alarm.id, error.message.orEmpty())
        }
    }

    private fun broadcastRingState() {
        val current = driver
        val intent = Intent(AlarmIntents.ACTION_RING_STATE_CHANGED).apply {
            setPackage(packageName)
            if (current != null) {
                putExtra(AlarmIntents.EXTRA_ALARM_ID, current.alarm.id)
                putExtra(AlarmIntents.EXTRA_CHANNEL, current.state.activeChannel.name)
                putExtra(AlarmIntents.EXTRA_RINGING, current.state.phase == SessionPhase.RINGING)
            } else {
                putExtra(AlarmIntents.EXTRA_RINGING, false)
            }
            putStringArrayListExtra(AlarmIntents.EXTRA_RINGING_ALARM_IDS, ArrayList(sessions.keys))
        }
        sendBroadcast(intent)
    }

    private fun broadcastRingingStopped() {
        val intent = Intent(AlarmIntents.ACTION_RING_STATE_CHANGED).apply {
            setPackage(packageName)
            putExtra(AlarmIntents.EXTRA_RINGING, false)
            putStringArrayListExtra(AlarmIntents.EXTRA_RINGING_ALARM_IDS, ArrayList())
        }
        sendBroadcast(intent)
    }

    private fun finishAlarmAfterConfirm(alarm: Alarm) {
        if (alarm.days.isEmpty()) {
            disableAlarm(alarm)
        } else {
            container.scheduler.schedule(alarm)
        }
    }

    private fun disableAlarm(alarm: Alarm) {
        container.scheduler.cancel(alarm.id)
        try {
            val alarms = container.alarmRepository.loadAll()
            val updated = alarms.map { if (it.id == alarm.id) it.copy(enabled = false) else it }
            container.alarmRepository.saveAll(updated)
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", alarm.id, error.message.orEmpty())
        }
    }

    private fun loadAlarm(alarmId: String): Alarm? = try {
        container.alarmRepository.loadAll().firstOrNull { it.id == alarmId }
    } catch (error: StorageException) {
        container.eventLog.record("STORAGE_ERROR", alarmId, error.message.orEmpty())
        null
    }

    private fun stopRinging() {
        outputController.stopAll()
        container.notifications.cancelRingingNotification()
        broadcastRingingStopped()
        container.ringingMinimized = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        releaseWakeLock()
        stopSelf()
    }

    private fun registerRouteReceiver() {
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(Intent.ACTION_HEADSET_PLUG)
        }
        val canReceiveBluetooth = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (canReceiveBluetooth) {
            filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(this, routeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        routeReceiverRegistered = true
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) {
            return
        }
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MILLIS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock -> if (lock.isHeld) lock.release() }
        wakeLock = null
    }

    companion object {
        private const val WAKE_LOCK_TAG = "OneWake:alarm-ringing"
        private const val WAKE_LOCK_TIMEOUT_MILLIS = 30 * 60 * 1000L
        private val SNOOZE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    }
}
