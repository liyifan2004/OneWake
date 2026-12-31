// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/SessionRecovery/EngineLogEvent/Alarm/AlarmRepository/SnoozePolicy/SnoozePlan、AlarmOutputController、RouteDetector、NoisyPolicy、AlarmScheduler、NotificationHelper、WakePresentationPolicy/AppForegroundTracker、WakeSessionStore、EventLog、AlarmIntents 与 RingActivity
// [OUTPUT]: 提供 AlarmRingingService 前台服务：收到 T_start/T_deadline 时先结束同闹钟光唤醒会话（LIGHT_WAKE_ENDED 到达响铃）、驱动唤醒引擎、逐条落地 EngineEffect、持久化响铃会话（R12）与当前输出通道 activeChannel 与贪睡计数、在首次开始外放时记录首次外放时间戳、按屏幕亮灭 × 前台后台 × 锁屏切换静默通知与直接拉起或全屏通知、处理路由广播并在确认/贪睡/关闭后收尾
// [POS]: platform 包的响铃执行中心。响铃会话落盘时写入引擎当前 activeChannel，每次 RINGING 状态变化先持久化通道再发广播，作为首页状态色的唯一真源；首次开始外放时把首次外放时间戳写入 WakeSessionStore 的响铃会话，供 RingActivity 计时。所有路径先 startForeground 再停止；前台点亮直接 startActivity 拉起 RingActivity 且通知为 ongoing 静默无动作；后台点亮保留 heads-up 兜底全屏通知（直拉由闹钟广播入口负责）；熄屏或锁屏保留 full-screen intent 与「我醒了」动作，首条占位通知也携带 full-screen intent 以免更新通知被系统忽略；无通知权限时直接拉起（R14）；每次输出前重新判定路由；断连立即停声转震动（R15 兜底阶段除外）；R9 兜底阶段耳机重连/再断开通过引擎效果的 StopOutput/StartOutput 切换输出并记录 HEADPHONE_RESUMED/DEADLINE_ESCALATED；Start 时持久化会话并登记下一次重复（R13）；贪睡时立即停输出、取消兜底、记录 SNOOZED 并登记顺延后的 T_start/T_deadline；确认或关闭后清空贪睡计数。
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
import com.liyifan.onewake.core.storage.StorageException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AlarmRingingService : Service() {
    private lateinit var container: com.liyifan.onewake.AppContainer
    private lateinit var outputController: AlarmOutputController
    private var wakeLock: PowerManager.WakeLock? = null
    private var engineState: SessionState = SessionState()
    private var currentAlarm: Alarm? = null
    private var sessionStartAtMillis = 0L
    private var routeReceiverRegistered = false
    private var foregroundStarted = false

    private val routeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                if (NoisyPolicy.shouldStopAudio(engineState.activeChannel)) {
                    outputController.stopAudioImmediately()
                }
                handleRouteChange(RouteState.SPEAKER)
            } else {
                handleRouteChange(container.routeDetector.currentRoute(currentAlarm?.bluetoothDevicesAreSpeakers == true))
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
        val presentationMode = currentPresentationMode()
        val isTrigger = action == AlarmIntents.ACTION_SERVICE_START || action == AlarmIntents.ACTION_SERVICE_DEADLINE
        val triggerAlarm = if (isTrigger && alarmId != null) loadAlarm(alarmId) else null
        if (isTrigger && triggerAlarm?.enabled == true) {
            container.lightWake.endForRinging(triggerAlarm.id)
        }
        ensureForegroundForCommand(
            presentationMode,
            alarmId.takeIf { triggerAlarm?.enabled == true },
        )
        if (action == null || alarmId == null) {
            stopRinging()
            return START_NOT_STICKY
        }
        handleServiceAction(action, alarmId, triggerAlarm)
        if (engineState.phase == SessionPhase.CONFIRMED || engineState.phase == SessionPhase.IDLE) {
            stopRinging()
        }
        return START_NOT_STICKY
    }

    private fun handleServiceAction(action: String, alarmId: String, triggerAlarm: Alarm?) {
        when (action) {
            AlarmIntents.ACTION_SERVICE_START, AlarmIntents.ACTION_SERVICE_DEADLINE ->
                handleTriggerAction(action, alarmId, triggerAlarm)
            AlarmIntents.ACTION_SERVICE_CONFIRM -> handleConfirm(alarmId)
            AlarmIntents.ACTION_SERVICE_DISARM -> handleDisarm(alarmId)
            AlarmIntents.ACTION_SERVICE_SNOOZE -> handleSnooze(alarmId)
            else -> stopRinging()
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
        currentAlarm = alarm
        val presentationMode = currentPresentationMode()
        startForeground(
            NotificationHelper.RINGING_NOTIFICATION_ID,
            container.notifications.buildRingingNotification(alarm, OutputChannel.NONE, presentationMode),
        )
        foregroundStarted = true
        acquireWakeLock()
        if (action == AlarmIntents.ACTION_SERVICE_START) {
            startSession(alarm)
        } else {
            handleDeadline(alarmId)
        }
        ensureConfirmEntry(alarm)
    }

    private fun ensureConfirmEntry(alarm: Alarm) {
        if (engineState.phase != SessionPhase.RINGING) {
            return
        }
        val presentationMode = currentPresentationMode()
        val shouldLaunch = presentationMode == WakePresentationMode.FOREGROUND_DIRECT ||
            !container.notifications.canPostNotifications()
        if (!shouldLaunch) {
            return
        }
        startActivity(AlarmIntents.ringActivityIntent(this, alarm.id, engineState.activeChannel.name))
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
        broadcastRingState(ringing = false)
        foregroundStarted = false
        super.onDestroy()
    }

    private fun startSession(alarm: Alarm) {
        engineState = SessionState()
        val snoozeCount = container.sessionStore.snoozeState(alarm.id)?.count ?: 0
        dispatch(EngineEvent.Arm(alarm, snoozeCount))
        dispatch(EngineEvent.RouteChanged(container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers)))
        sessionStartAtMillis = System.currentTimeMillis()
        dispatch(EngineEvent.Start)
        if (engineState.phase != SessionPhase.RINGING) {
            return
        }
        container.sessionStore.startRingingSession(alarm.id, sessionStartAtMillis, engineState.activeChannel)
        container.scheduler.onSessionStarted(alarm, sessionStartAtMillis)
        broadcastRingState(ringing = true)
    }

    private fun handleDeadline(alarmId: String) {
        val alarm = currentAlarm ?: return
        if (alarm.id == alarmId && engineState.phase == SessionPhase.RINGING) {
            dispatch(EngineEvent.Deadline)
            scheduleAfterDeadline(alarm)
            return
        }
        recoverFromDeadline(alarm, alarmId)
    }

    private fun recoverFromDeadline(alarm: Alarm, alarmId: String) {
        val stored = container.sessionStore.activeRingingSession()
        sessionStartAtMillis = stored?.takeIf { it.alarmId == alarmId }?.startAtMillis ?: System.currentTimeMillis()
        if (!SessionRecovery.canEscalateAtDeadline(alarm)) {
            container.eventLog.record(EngineLogEvent.DEADLINE_IGNORED.name, alarm.id)
            container.sessionStore.clearRingingSession()
            engineState = SessionState()
            return
        }
        engineState = SessionRecovery.restoreRingingState(alarm, container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers))
        container.sessionStore.startRingingSession(alarm.id, sessionStartAtMillis)
        dispatch(EngineEvent.Deadline)
        scheduleAfterDeadline(alarm)
    }

    private fun scheduleAfterDeadline(alarm: Alarm) {
        container.scheduler.onDeadlineElapsed(alarm, System.currentTimeMillis())
    }

    private fun handleConfirm(alarmId: String) {
        val alarm = currentAlarm
        if (alarm == null || alarm.id != alarmId) {
            handleConfirmWithoutSession(alarmId)
            return
        }
        dispatch(EngineEvent.Confirm())
        if (engineState.phase == SessionPhase.CONFIRMED) {
            container.sessionStore.clearRingingSession()
            container.sessionStore.clearSnooze(alarm.id)
            finishAlarmAfterConfirm(alarm)
        }
    }

    private fun handleConfirmWithoutSession(alarmId: String) {
        val stored = container.sessionStore.activeRingingSession()
        if (stored?.alarmId != alarmId) {
            handleNoActiveSession()
            return
        }
        container.sessionStore.clearRingingSession()
        container.sessionStore.clearSnooze(alarmId)
        val alarm = loadAlarm(alarmId) ?: return
        container.eventLog.record(EngineLogEvent.CONFIRMED.name, alarm.id)
        finishAlarmAfterConfirm(alarm)
    }

    private fun handleSnooze(alarmId: String) {
        val activeAlarm = currentAlarm?.takeIf { it.id == alarmId }
        if (activeAlarm != null && engineState.phase == SessionPhase.RINGING) {
            dispatch(EngineEvent.Snooze(System.currentTimeMillis()))
            return
        }
        val alarm = activeAlarm ?: loadAlarm(alarmId)
        if (alarm == null) {
            handleNoActiveSession()
            return
        }
        val snoozeCount = container.sessionStore.snoozeState(alarmId)?.count ?: 0
        val plan = SnoozePolicy.plan(alarm, System.currentTimeMillis(), snoozeCount) ?: return
        outputController.stopAll()
        container.scheduler.cancelDeadline(alarmId)
        applySnoozePlan(alarm, plan)
        engineState = SessionState()
    }

    private fun applySnoozePlan(alarm: Alarm, plan: SnoozePlan) {
        container.sessionStore.recordSnooze(alarm.id, plan.nextStartMillis, plan.snoozeCount)
        container.sessionStore.clearRingingSession()
        container.scheduler.schedule(alarm)
        container.eventLog.record(EngineLogEvent.SNOOZED.name, alarm.id, formatSnoozeDetail(plan))
    }

    private fun formatSnoozeDetail(plan: SnoozePlan): String {
        val nextStart = Instant.ofEpochMilli(plan.nextStartMillis).atZone(ZoneId.systemDefault()).format(SNOOZE_TIME_FORMATTER)
        return "第${plan.snoozeCount}次 · 新 T_start $nextStart"
    }

    private fun handleDisarm(alarmId: String) {
        val active = currentAlarm?.takeIf { it.id == alarmId }
        val alarm = active ?: loadAlarm(alarmId)
        if (alarm == null) {
            handleNoActiveSession()
            return
        }
        if (active != null) {
            dispatch(EngineEvent.Disarm)
        } else {
            engineState = SessionState()
        }
        container.sessionStore.clearRingingSession()
        container.sessionStore.clearSnooze(alarm.id)
        disableAlarm(alarm)
    }

    private fun handleNoActiveSession() {
        if (engineState.phase == SessionPhase.IDLE) {
            stopSelf()
        }
    }

    private fun handleRouteChange(route: RouteState) {
        if (engineState.phase != SessionPhase.RINGING) {
            return
        }
        dispatch(EngineEvent.RouteChanged(route))
    }

    private fun dispatch(event: EngineEvent) {
        val (nextState, effects) = reduce(engineState, event)
        engineState = nextState
        applyEffects(effects)
        syncNotificationAndBroadcast()
    }

    private fun applyEffects(effects: List<EngineEffect>) {
        val alarm = currentAlarm ?: return
        for (effect in effects) {
            when (effect) {
                is EngineEffect.StartOutput -> startOutput(effect.channel, alarm)
                EngineEffect.StopOutput -> outputController.stopAll()
                EngineEffect.DisconnectAlert -> {
                    outputController.vibrateOnce()
                    container.notifications.showDisconnectAlert(alarm)
                }
                is EngineEffect.Log -> container.eventLog.record(effect.event.name, alarm.id)
                EngineEffect.CancelDeadline -> container.scheduler.cancelDeadline(alarm.id)
                is EngineEffect.ScheduleSnooze -> applySnoozePlan(alarm, effect.plan)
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

    private fun syncNotificationAndBroadcast() {
        val alarm = currentAlarm ?: return
        if (engineState.phase == SessionPhase.RINGING) {
            persistActiveChannel(alarm)
            container.notifications.updateRingingNotification(
                alarm,
                engineState.activeChannel,
                currentPresentationMode(),
            )
            broadcastRingState(ringing = true)
        }
    }

    private fun persistActiveChannel(alarm: Alarm) {
        try {
            container.sessionStore.recordActiveChannel(alarm.id, engineState.activeChannel)
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", alarm.id, error.message.orEmpty())
        }
    }

    private fun broadcastRingState(ringing: Boolean) {
        val alarmId = currentAlarm?.id ?: return
        val intent = Intent(AlarmIntents.ACTION_RING_STATE_CHANGED).apply {
            setPackage(packageName)
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmIntents.EXTRA_CHANNEL, engineState.activeChannel.name)
            putExtra(AlarmIntents.EXTRA_RINGING, ringing)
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
        broadcastRingState(ringing = false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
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
