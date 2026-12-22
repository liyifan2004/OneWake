// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/Alarm/AlarmRepository、AlarmOutputController、RouteDetector、AlarmScheduler、NotificationHelper、EventLog 与 AlarmIntents
// [OUTPUT]: 提供 AlarmRingingService 前台服务：驱动唤醒引擎、逐条落地 EngineEffect、处理路由广播并在确认/关闭后收尾
// [POS]: platform 包的响铃执行中心。持有一次响铃会话的 SessionState；每次输出前重新判定路由；断连立即停声转震动；确认后停止输出、取消兜底并重排下次闹钟。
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
import com.liyifan.onewake.core.engine.SessionState
import com.liyifan.onewake.core.engine.reduce
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.storage.StorageException

class AlarmRingingService : Service() {
    private lateinit var container: com.liyifan.onewake.AppContainer
    private lateinit var outputController: AlarmOutputController
    private var wakeLock: PowerManager.WakeLock? = null
    private var engineState: SessionState = SessionState()
    private var currentAlarm: Alarm? = null
    private var routeReceiverRegistered = false

    private val routeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                outputController.stopAudioImmediately()
                handleRouteChange(RouteState.SPEAKER)
            } else {
                handleRouteChange(container.routeDetector.currentRoute())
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
        if (action == null || alarmId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (action) {
            AlarmIntents.ACTION_SERVICE_START, AlarmIntents.ACTION_SERVICE_DEADLINE -> {
                val alarm = loadAlarm(alarmId)
                if (alarm == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentAlarm = alarm
                startForeground(
                    NotificationHelper.RINGING_NOTIFICATION_ID,
                    container.notifications.buildRingingNotification(alarm, OutputChannel.NONE),
                )
                acquireWakeLock()
                if (action == AlarmIntents.ACTION_SERVICE_START) {
                    startSession(alarm)
                } else {
                    handleDeadline(alarmId)
                }
            }
            AlarmIntents.ACTION_SERVICE_CONFIRM -> handleConfirm(alarmId)
            AlarmIntents.ACTION_SERVICE_DISARM -> handleDisarm(alarmId)
            else -> stopSelf()
        }
        if (engineState.phase == SessionPhase.CONFIRMED || engineState.phase == SessionPhase.IDLE) {
            stopRinging()
        }
        return START_NOT_STICKY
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
        super.onDestroy()
    }

    private fun startSession(alarm: Alarm) {
        engineState = SessionState()
        dispatch(EngineEvent.Arm(alarm))
        dispatch(EngineEvent.RouteChanged(container.routeDetector.currentRoute()))
        dispatch(EngineEvent.Start)
    }

    private fun handleDeadline(alarmId: String) {
        if (currentAlarm?.id != alarmId || engineState.phase != SessionPhase.RINGING) {
            handleNoActiveSession()
            return
        }
        dispatch(EngineEvent.Deadline)
    }

    private fun handleConfirm(alarmId: String) {
        val alarm = currentAlarm
        if (alarm == null || alarm.id != alarmId) {
            handleNoActiveSession()
            return
        }
        dispatch(EngineEvent.Confirm())
        if (engineState.phase == SessionPhase.CONFIRMED) {
            finishAlarmAfterConfirm(alarm)
        }
    }

    private fun handleDisarm(alarmId: String) {
        val alarm = currentAlarm
        if (alarm == null || alarm.id != alarmId) {
            handleNoActiveSession()
            return
        }
        dispatch(EngineEvent.Disarm)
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
                    container.eventLog.record(EngineLogEvent.DISCONNECT_ALERT.name, alarm.id)
                }
                is EngineEffect.Log -> container.eventLog.record(effect.event.name, alarm.id)
                EngineEffect.CancelDeadline -> container.scheduler.cancelDeadline(alarm.id)
            }
        }
    }

    private fun startOutput(channel: OutputChannel, alarm: Alarm) {
        if (channel == OutputChannel.HEADPHONE && container.routeDetector.currentRoute() != RouteState.HEADPHONE) {
            handleRouteChange(RouteState.SPEAKER)
            return
        }
        outputController.start(channel, alarm)
    }

    private fun syncNotificationAndBroadcast() {
        val alarm = currentAlarm ?: return
        if (engineState.phase == SessionPhase.RINGING) {
            container.notifications.updateRingingNotification(alarm, engineState.activeChannel)
            broadcastRingState(ringing = true)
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
    }
}
