// [INPUT]: 依赖 Compose 运行时/animation/core/graphicsLayer、OneWakeTheme/OneWakeMotion/rememberReducedMotion、RingingScreen/RingingAlarmSummary、LightWakeScreen、core 包 Alarm/OutputChannel/LightRamp/SnoozePolicy/LightWakeSession/StorageException、AlarmIntents、LightWakeEvents、LightWakeController（appContainer().lightWake）、LightWakeBrightness、AlarmRepository 与 WakeSessionStore
// [OUTPUT]: 提供 RingActivity：锁屏可见的响铃与光唤醒宿主，创建与复用 Intent 时调用 setShowWhenLocked(true) 与 setTurnScreenOn(true)；响铃页在全部输出通道展示期间持有窗口 FLAG_KEEP_SCREEN_ON，确认、贪睡、停用或离开页面后移除；响铃页系统返回最小化到首页并保留后台响铃（通知服务最小化以附加「我醒了」动作且不再自动拉起）；光唤醒转响铃时背景层 RingingScreenBackground 常驻不参与透明度动画，只淡入前景内容且窗口底色始终跟随当前背景；光唤醒会话结束或校验为空时先读取响铃会话真源，响铃已到达则转入响铃态而不结束页面；onNewIntent 先捕获旧光唤醒状态再重置会话，不覆盖启动 Intent，仅按参数 Intent 重建，同闹钟 OPEN_RING 保留光唤醒亮色背景延续；按 WakeSessionStore 全部响铃会话合并展示（最早开始为主闹钟，额外闹钟列出并提供长按 1 秒「全部确认」，逐个确认主闹钟后自动切到下一条）；光唤醒页以持久化 LightWakeSession 为真源，T_start 加宽限期后仍未进入响铃自动写超时事件并退出，监听闹钟变化广播与 onResume 重新校验，闹钟被停用/删除立即退出；兜底外放秒数读取服务层记录的首次外放时间戳；窗口亮度渐升到 1.0
// [POS]: app 模块的响铃与光唤醒页宿主。光唤醒自动拉起只发生在 AlarmTriggerReceiver 收到触发广播的那一刻一次；用户离开页面后不再自动跳回；通知与会话生命周期归 LightWakeController，本 Activity 只观察会话与闹钟真源并渲染；响铃由服务前台点亮直拉、广播后台点亮直拉或熄屏/锁屏 full-screen intent 拉起；多闹钟状态按 alarmId 隔离，页面不持有音频状态。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.content.ContextCompat
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.rules.SnoozePolicy
import com.liyifan.onewake.core.storage.LightWakeSession
import com.liyifan.onewake.core.storage.RingingSession
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.platform.applyWindowBrightness
import com.liyifan.onewake.platform.readCurrentScreenBrightness
import com.liyifan.onewake.platform.restoreWindowBrightness
import com.liyifan.onewake.platform.windowBrightnessFor
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.RingingAlarmSummary
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.RingingScreenBackground
import com.liyifan.onewake.ui.theme.OneWakeMotion
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

@Composable
internal fun RingingScreenFade(
    ringing: Boolean,
    lightProgress: Float?,
    content: @Composable () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val ringingAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(ringing, reducedMotion) {
        if (ringing) {
            if (reducedMotion) {
                ringingAlpha.snapTo(1f)
            } else {
                ringingAlpha.snapTo(0f)
                ringingAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = OneWakeMotion.RINGING_ENTER_MILLIS,
                        easing = OneWakeMotion.StandardEasing,
                    ),
                )
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        RingingScreenBackground(lightProgress = lightProgress)
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ringingAlpha.value }) {
            content()
        }
    }
}

private data class ActiveRingingView(
    val alarm: Alarm,
    val storedChannel: OutputChannel?,
    val speakerStartedAtMillis: Long?,
) {
    val channel: OutputChannel
        get() = storedChannel ?: OutputChannel.NONE
}

class RingActivity : ComponentActivity() {
    private var alarmId: String = ""
    private var alarm by mutableStateOf<Alarm?>(null)
    private var channel by mutableStateOf(OutputChannel.NONE)
    private var headphoneDeviceName by mutableStateOf<String?>(null)
    private var ringing by mutableStateOf(false)
    private var ringingEntries by mutableStateOf<List<ActiveRingingView>>(emptyList())
    private var snoozeCount by mutableIntStateOf(0)
    private var lightOrigin = false
    private var lightStartMillis: Long? by mutableStateOf(null)
    private var lightTotalMillis: Long = 0L
    private var lightProgress by mutableFloatStateOf(0f)
    private var lightRemainingMillis by mutableLongStateOf(0L)
    private var brightnessFailed by mutableStateOf(false)
    private var brightnessBase: Float? = null
    private var speakerStartedAtMillis by mutableStateOf<Long?>(null)
    private var speakerElapsedSeconds by mutableIntStateOf(0)
    private var lightSkippedLogged = false
    private var receiverRegistered = false
    private val windowPresenter by lazy { RingWindowPresenter(this) }

    private val lightMode: Boolean
        get() = lightOrigin

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                AlarmIntents.ACTION_ALARMS_CHANGED -> {
                    if (!revalidateLightWake()) {
                        refreshRingingSessions()
                    }
                }
                else -> handleRingStateChanged(intent)
            }
        }
    }

    private fun handleRingStateChanged(intent: Intent) {
        val broadcastAlarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID)
        val broadcastChannel = parseChannel(intent.getStringExtra(AlarmIntents.EXTRA_CHANNEL))
        val broadcastRinging = intent.getBooleanExtra(AlarmIntents.EXTRA_RINGING, true)
        endLightWakeIfRingingArrives(broadcastAlarmId, broadcastRinging)
        if (broadcastAlarmId == alarmId) {
            updateChannel(broadcastChannel)
        }
        val hasSessions = refreshRingingSessions()
        if (applyDirectRingingFallback(hasSessions, broadcastAlarmId, broadcastRinging)) {
            return
        }
        finishIfRingingStopped()
    }

    private fun endLightWakeIfRingingArrives(broadcastAlarmId: String?, broadcastRinging: Boolean) {
        if (!broadcastRinging || broadcastAlarmId != alarmId) {
            return
        }
        if (lightOrigin && !ringing) {
            appContainer().lightWake.endForRinging(alarmId)
        }
    }

    private fun applyDirectRingingFallback(
        hasSessions: Boolean,
        broadcastAlarmId: String?,
        broadcastRinging: Boolean,
    ): Boolean {
        if (hasSessions || !broadcastRinging) {
            return false
        }
        if (broadcastAlarmId != alarmId || lightOrigin || alarm == null) {
            return false
        }
        ringingEntries = emptyList()
        ringing = true
        windowPresenter.syncRingingKeepScreenOn(ringing, lightOrigin)
        return true
    }

    private fun finishIfRingingStopped() {
        if (ringing || isFinishing) {
            return
        }
        if (lightOrigin && (hasActiveLightSession() || hasActiveRingingSession())) {
            return
        }
        windowPresenter.releaseKeepScreenOn()
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        windowPresenter.showOnLockScreen()
        resetSessionState()
        appContainer().lightWake.refreshFromStore()
        applyIntent(intent)
        windowPresenter.updateBackdrop(lightOrigin, lightProgress)
        alarm = loadAlarm(alarmId)
        val invalidReason = lightInvalidReason()
        if (invalidReason != null) {
            recordLightSkipped(invalidReason)
            finish()
            return
        }
        prepareState()
        registerStateReceiver()
        setContent {
            OneWakeTheme {
                RingContent()
            }
        }
    }

    @Composable
    private fun RingContent() {
        val sessionFlow by appContainer().lightWake.session.collectAsState()
        val activeLight = sessionFlow?.takeIf { it.alarmId == alarmId }
        val showLightPage = lightOrigin && !ringing
        val currentLight = if (showLightPage) activeLight else null
        SyncLightSession(showLightPage = showLightPage, activeLight = activeLight)
        LightWakeTicker(session = currentLight)
        if (showLightPage) {
            if (currentLight != null) {
                LightWakePage()
            }
        } else {
            RingingPage()
        }
        RingSpeakerTicker()
    }

    @Composable
    private fun SyncLightSession(showLightPage: Boolean, activeLight: LightWakeSession?) {
        LaunchedEffect(showLightPage, activeLight) {
            if (!showLightPage || activeLight != null || isFinishing) {
                return@LaunchedEffect
            }
            if (refreshRingingSessions()) {
                return@LaunchedEffect
            }
            finish()
        }
    }

    @Composable
    private fun LightWakeTicker(session: LightWakeSession?) {
        LaunchedEffect(session?.alarmId, session?.lightStartMillis, session?.lightTotalMillis) {
            val current = session ?: return@LaunchedEffect
            while (true) {
                updateLightState(current)
                val timedOut = LightRamp.isRingTimedOut(
                    nowMillis = System.currentTimeMillis(),
                    lightStartMillis = current.lightStartMillis,
                    lightTotalMillis = current.lightTotalMillis,
                )
                if (timedOut) {
                    appContainer().lightWake.stop(alarmId, LightWakeEvents.END_TIMEOUT)
                    if (!isFinishing) {
                        finish()
                    }
                    return@LaunchedEffect
                }
                delay(LIGHT_REFRESH_INTERVAL_MILLIS)
            }
        }
    }

    @Composable
    private fun LightWakePage() {
        BackHandler { leaveLightWake() }
        LightWakeScreen(
            progress = lightProgress,
            alarm = alarm,
            remainingMillis = lightRemainingMillis,
            onStopLight = ::stopLightWake,
            onBackToAlarm = ::backToAlarm,
            brightnessFailed = brightnessFailed,
        )
    }

    @Composable
    private fun RingingPage() {
        BackHandler { minimizeToHome() }
        val currentAlarm = alarm
        val backdropProgress = if (lightOrigin) lightProgress else null
        val additional = ringingEntries.drop(1).map { entry ->
            RingingAlarmSummary(entry.alarm, entry.channel)
        }
        RingingScreenFade(ringing = ringing, lightProgress = backdropProgress) {
            RingingScreen(
                alarm = currentAlarm,
                channel = channel,
                onConfirmed = ::confirmAlarm,
                onDisarm = ::disarmAlarm,
                headphoneDeviceName = headphoneDeviceName,
                lightProgress = backdropProgress,
                snoozeMinutes = currentAlarm?.snoozeMinutes ?: 0,
                snoozeRemaining = ((currentAlarm?.snoozeMaxCount ?: 0) - snoozeCount).coerceAtLeast(0),
                canSnooze = currentAlarm != null && SnoozePolicy.canSnooze(currentAlarm, snoozeCount),
                onSnooze = ::snoozeAlarm,
                speakerElapsedSeconds = speakerElapsedSeconds,
                additionalAlarms = additional,
                onConfirmedAll = if (additional.isNotEmpty()) ::confirmAllRinging else null,
            )
        }
    }

    @Composable
    private fun RingSpeakerTicker() {
        val speakerStart = speakerStartedAtMillis
        LaunchedEffect(channel, speakerStart) {
            if (channel == OutputChannel.SPEAKER && speakerStart != null) {
                while (true) {
                    speakerElapsedSeconds = speakerElapsedSeconds(speakerStart, System.currentTimeMillis())
                    delay(MILLIS_PER_SECOND)
                }
            }
        }
    }

    private fun prepareState() {
        val controller = appContainer().lightWake
        controller.refreshFromStore()
        val activeLight = controller.activeSession()?.takeIf { it.alarmId == alarmId }
        if (lightOrigin && activeLight != null) {
            lightStartMillis = activeLight.lightStartMillis
            lightTotalMillis = activeLight.lightTotalMillis
        }
        refreshHeadphoneDeviceName()
        refreshSnoozeCount()
        refreshRingingSessions()
        refreshSpeakerStartedAtMillis()
        enterLightModeIfNeeded()
        windowPresenter.syncRingingKeepScreenOn(ringing, lightOrigin)
    }

    private fun registerStateReceiver() {
        val filter = IntentFilter().apply {
            addAction(AlarmIntents.ACTION_RING_STATE_CHANGED)
            addAction(AlarmIntents.ACTION_ALARMS_CHANGED)
        }
        ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    override fun onResume() {
        super.onResume()
        windowPresenter.showOnLockScreen()
        if (!revalidateLightWake()) {
            refreshAfterResume()
        }
        refreshSnoozeCount()
        refreshSpeakerStartedAtMillis()
        windowPresenter.syncRingingKeepScreenOn(ringing, lightOrigin)
    }

    private fun refreshAfterResume() {
        val hadRinging = ringing
        val hasRinging = refreshRingingSessions()
        if (!hadRinging || hasRinging || lightOrigin) {
            return
        }
        if (!isFinishing) {
            windowPresenter.releaseKeepScreenOn()
            finish()
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        windowPresenter.showOnLockScreen()
        val wasLight = lightOrigin
        val previousAlarmId = alarmId
        val previousLightProgress = lightProgress
        resetSessionState()
        // RingActivity 不读取 getIntent，onNewIntent 只消费参数 intent，避免覆盖启动 Intent。
        val keepsLightBackdrop = wasLight &&
            intent.action == AlarmIntents.ACTION_OPEN_RING &&
            previousAlarmId.isNotBlank() &&
            intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == previousAlarmId
        if (wasLight && !keepsLightBackdrop) {
            leaveLightWindow()
        }
        applyIntent(intent)
        if (keepsLightBackdrop) {
            lightOrigin = true
            lightProgress = previousLightProgress
        }
        windowPresenter.updateBackdrop(lightOrigin, lightProgress)
        alarm = loadAlarm(alarmId)
        val invalidReason = lightInvalidReason()
        if (invalidReason != null) {
            recordLightSkipped(invalidReason)
            finish()
            return
        }
        prepareState()
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            restoreWindowBrightness(window)
            windowPresenter.releaseKeepScreenOn()
        }
        if (receiverRegistered) {
            unregisterReceiver(stateReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun resetSessionState() {
        alarmId = ""
        alarm = null
        channel = OutputChannel.NONE
        headphoneDeviceName = null
        ringing = false
        ringingEntries = emptyList()
        snoozeCount = 0
        lightOrigin = false
        lightStartMillis = null
        lightTotalMillis = 0L
        lightProgress = 0f
        lightRemainingMillis = 0L
        brightnessFailed = false
        brightnessBase = null
        speakerStartedAtMillis = null
        speakerElapsedSeconds = 0
        lightSkippedLogged = false
    }

    private fun leaveLightWindow() {
        restoreWindowBrightness(window)
        windowPresenter.releaseKeepScreenOn()
        brightnessBase = null
        brightnessFailed = false
    }

    private fun applyIntent(intent: Intent?) {
        alarmId = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID).orEmpty()
        channel = parseChannel(intent?.getStringExtra(AlarmIntents.EXTRA_CHANNEL))
        if (intent?.action == AlarmIntents.ACTION_OPEN_LIGHT_WAKE) {
            lightOrigin = true
            lightSkippedLogged = false
            val nextLightStart = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, 0L)
            val nextLightTotal = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 0L)
            lightStartMillis = nextLightStart.takeIf { it > 0L }
            lightTotalMillis = nextLightTotal
        }
    }

    private fun refreshRingingSessions(): Boolean {
        val sessions: List<RingingSession> = try {
            appContainer().sessionStore.activeRingingSessions()
        } catch (_: StorageException) {
            emptyList()
        }
        if (sessions.isEmpty()) {
            ringingEntries = emptyList()
            ringing = false
            return false
        }
        val alarms = try {
            appContainer().alarmRepository.loadAll()
        } catch (_: StorageException) {
            emptyList()
        }
        val entries = sessions.mapNotNull { session ->
            alarms.firstOrNull { it.id == session.alarmId }?.let { alarm ->
                ActiveRingingView(
                    alarm = alarm,
                    storedChannel = session.activeChannel,
                    speakerStartedAtMillis = session.speakerStartedAtMillis,
                )
            }
        }
        if (entries.isEmpty()) {
            ringingEntries = emptyList()
            ringing = false
            return false
        }
        ringingEntries = entries
        val matching = if (lightOrigin) entries.firstOrNull { it.alarm.id == alarmId } else null
        if (lightOrigin && matching == null) {
            lightOrigin = false
            leaveLightWindow()
            windowPresenter.updateBackdrop(lightOrigin, lightProgress)
        }
        val primary = matching ?: entries.first()
        if (lightOrigin) {
            appContainer().lightWake.endForRinging(primary.alarm.id)
        }
        applyPrimaryRinging(primary)
        return true
    }

    private fun applyPrimaryRinging(primary: ActiveRingingView) {
        val previousAlarmId = alarmId
        val previousChannel = channel
        alarmId = primary.alarm.id
        alarm = primary.alarm
        channel = when {
            primary.storedChannel != null -> primary.storedChannel
            primary.alarm.id == previousAlarmId -> previousChannel
            else -> OutputChannel.NONE
        }
        speakerStartedAtMillis = primary.speakerStartedAtMillis
        speakerElapsedSeconds = primary.speakerStartedAtMillis?.let { startedAt ->
            speakerElapsedSeconds(startedAt, System.currentTimeMillis())
        } ?: 0
        snoozeCount = readSnoozeCount(primary.alarm.id)
        ringing = true
        refreshHeadphoneDeviceName()
        windowPresenter.syncRingingKeepScreenOn(ringing, lightOrigin)
    }

    private fun updateChannel(nextChannel: OutputChannel) {
        channel = nextChannel
        refreshSpeakerStartedAtMillis()
    }

    private fun refreshSpeakerStartedAtMillis() {
        if (channel != OutputChannel.SPEAKER) {
            speakerStartedAtMillis = null
            speakerElapsedSeconds = 0
            return
        }
        if (alarmId.isBlank()) {
            return
        }
        val storedStartedAt = try {
            appContainer().sessionStore.activeRingingSessions().firstOrNull { it.alarmId == alarmId }?.speakerStartedAtMillis
        } catch (_: StorageException) {
            null
        }
        speakerStartedAtMillis = storedStartedAt
        speakerElapsedSeconds = if (storedStartedAt == null) {
            0
        } else {
            speakerElapsedSeconds(storedStartedAt, System.currentTimeMillis())
        }
    }

    private fun lightInvalidReason(): String? {
        if (!lightMode) {
            return null
        }
        val current = alarm ?: return LightWakeEvents.SKIP_ALARM_DISABLED
        if (!current.enabled) {
            return LightWakeEvents.SKIP_ALARM_DISABLED
        }
        if (current.effectiveLightWakeLeadMinutes() <= 0) {
            return LightWakeEvents.SKIP_LIGHT_OFF
        }
        if (ringing || hasActiveRingingSession()) {
            return null
        }
        val session = activeLightSession()
        if (session == null) {
            return LightWakeEvents.SKIP_LIGHT_OFF
        }
        if (LightRamp.isRingTimedOut(System.currentTimeMillis(), session.lightStartMillis, session.lightTotalMillis)) {
            return LightWakeEvents.SKIP_WINDOW_PASSED
        }
        return null
    }

    private fun revalidateLightWake(): Boolean {
        if (!lightOrigin || ringing) {
            return false
        }
        alarm = loadAlarm(alarmId)
        val currentAlarm = alarm
        if (currentAlarm == null || !currentAlarm.enabled || currentAlarm.effectiveLightWakeLeadMinutes() <= 0) {
            stopInvalidLightWake(currentAlarm)
            return true
        }
        val session = activeLightSession()
        if (session == null) {
            if (refreshRingingSessions()) {
                return true
            }
            finish()
            return true
        }
        return handleRevalidatedLightSession(session)
    }

    private fun stopInvalidLightWake(currentAlarm: Alarm?) {
        val endReason = when {
            currentAlarm == null -> LightWakeEvents.END_ALARM_REMOVED
            !currentAlarm.enabled -> LightWakeEvents.END_ALARM_DISABLED
            else -> LightWakeEvents.END_LIGHT_OFF
        }
        if (activeLightSession() != null) {
            appContainer().lightWake.stop(alarmId, endReason)
        }
        finish()
    }

    private fun handleRevalidatedLightSession(session: LightWakeSession): Boolean {
        if (hasActiveRingingSession()) {
            appContainer().lightWake.endForRinging(alarmId)
            refreshRingingSessions()
            return false
        }
        if (LightRamp.isRingTimedOut(System.currentTimeMillis(), session.lightStartMillis, session.lightTotalMillis)) {
            appContainer().lightWake.stop(alarmId, LightWakeEvents.END_TIMEOUT)
            finish()
            return true
        }
        return false
    }

    private fun activeLightSession(): LightWakeSession? = try {
        appContainer().lightWake.activeSession()?.takeIf { it.alarmId == alarmId }
    } catch (_: StorageException) {
        null
    }

    private fun hasActiveLightSession(): Boolean = activeLightSession() != null

    private fun hasActiveRingingSession(): Boolean = try {
        appContainer().sessionStore.activeRingingSessions().any { it.alarmId == alarmId }
    } catch (_: StorageException) {
        false
    }

    private fun recordLightSkipped(reason: String) {
        if (lightSkippedLogged || alarmId.isBlank()) {
            return
        }
        lightSkippedLogged = true
        recordLightEvent(LightWakeEvents.SKIPPED, reason)
    }

    private fun recordLightEvent(type: String, detail: String) {
        if (alarmId.isBlank()) {
            return
        }
        try {
            appContainer().eventLog.record(type, alarmId, detail)
        } catch (_: StorageException) {
            // 事件记录失败不阻塞光唤醒页生命周期。
        }
    }

    private fun enterLightModeIfNeeded() {
        if (!lightMode || ringing) {
            return
        }
        windowPresenter.holdKeepScreenOn()
        windowPresenter.enterImmersive()
        activeLightSession()?.let(::updateLightState)
    }

    private fun updateLightState(session: LightWakeSession) {
        val now = System.currentTimeMillis()
        val elapsed = (now - session.lightStartMillis).coerceAtLeast(0L)
        lightProgress = LightRamp.progress(elapsed, session.lightTotalMillis)
        lightRemainingMillis = (session.lightTotalMillis - elapsed).coerceAtLeast(0L)
        val base = brightnessBase ?: readCurrentScreenBrightness(this).also { brightnessBase = it }
        val target = windowBrightnessFor(base, lightProgress)
        brightnessFailed = !applyWindowBrightness(window, target)
    }

    private fun refreshSnoozeCount() {
        if (alarmId.isBlank()) {
            return
        }
        snoozeCount = readSnoozeCount(alarmId)
    }

    private fun readSnoozeCount(alarmId: String): Int = try {
        appContainer().sessionStore.snoozeState(alarmId)?.count ?: 0
    } catch (_: StorageException) {
        0
    }

    private fun loadAlarm(id: String): Alarm? = try {
        appContainer().alarmRepository.loadAll().firstOrNull { it.id == id }
    } catch (_: StorageException) {
        null
    }

    private fun confirmAlarm() {
        sendRingingAction(AlarmIntents.ACTION_SERVICE_CONFIRM)
    }

    private fun disarmAlarm() {
        sendRingingAction(AlarmIntents.ACTION_SERVICE_DISARM)
    }

    private fun snoozeAlarm() {
        sendRingingAction(AlarmIntents.ACTION_SERVICE_SNOOZE)
    }

    private fun sendRingingAction(action: String) {
        if (alarmId.isNotBlank()) {
            startService(AlarmIntents.ringingServiceIntent(this, action, alarmId))
        }
        if (ringingEntries.size <= 1) {
            windowPresenter.releaseKeepScreenOn()
            finish()
        }
    }

    private fun confirmAllRinging() {
        windowPresenter.releaseKeepScreenOn()
        startService(AlarmIntents.ringingServiceIntent(this, AlarmIntents.ACTION_SERVICE_CONFIRM_ALL))
        finish()
    }

    private fun minimizeToHome() {
        if (isFinishing) {
            return
        }
        windowPresenter.releaseKeepScreenOn()
        appContainer().ringingMinimized = true
        startActivity(MainActivity.homeIntent(this))
        if (alarmId.isNotBlank()) {
            startService(AlarmIntents.ringingServiceIntent(this, AlarmIntents.ACTION_SERVICE_RING_MINIMIZED, alarmId))
        }
        finish()
    }

    private fun stopLightWake() {
        appContainer().lightWake.stop(alarmId, LightWakeEvents.END_STOPPED)
        finish()
    }

    private fun leaveLightWake() {
        // 用户主动离开：光唤醒在后台继续，仅关闭页面本身。
        finish()
    }

    private fun backToAlarm() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
        finish()
    }

    private fun refreshHeadphoneDeviceName() {
        val currentAlarm = alarm
        headphoneDeviceName = if (channel == OutputChannel.HEADPHONE && currentAlarm != null) {
            appContainer().routeDetector.currentHeadphoneDeviceName(currentAlarm.bluetoothDevicesAreSpeakers)
        } else {
            null
        }
    }

    private fun parseChannel(raw: String?): OutputChannel = OutputChannel.entries.firstOrNull { it.name == raw } ?: OutputChannel.NONE

    companion object {
        private const val LIGHT_REFRESH_INTERVAL_MILLIS = 100L
    }
}

internal fun speakerElapsedSeconds(startedAtMillis: Long, nowMillis: Long): Int = ((nowMillis - startedAtMillis) / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)

private const val MILLIS_PER_SECOND = 1000L
