// [INPUT]: 依赖 Compose 运行时/animation/core/graphicsLayer、OneWakeTheme/OneWakeMotion/rememberReducedMotion、RingingScreen、LightWakeScreen、core 包 Alarm/OutputChannel/LightRamp/SnoozePolicy、AlarmIntents、LightWakeEvents、appContainer()、AlarmRepository 与 StorageException
// [OUTPUT]: 提供 RingActivity：锁屏可见的响铃与光唤醒宿主，创建与复用 Intent 时调用 setShowWhenLocked(true) 与 setTurnScreenOn(true) 确保熄屏点亮与锁屏显示，响铃页进入 200ms 淡入（尊重减少动画），支持 T_start − L 的光唤醒页（全屏沉浸、窗口亮度 0.02f→1.0f、背景渐变、剩余时间与长按 1 秒停止光唤醒）在 T_start 后不关闭直接承接响铃页，记录光唤醒结束事件（含终止原因）与无效启动跳过事件，兜底外放秒数从会话存储读取服务层记录的首次外放时间戳（不从页面打开起算），以及「再睡 N 分钟（剩 M 次）」贪睡按钮（读取会话存储计数，达上限隐藏）
// [POS]: app 模块的响铃与光唤醒页宿主。光唤醒由 AlarmTriggerReceiver 按前台点亮直拉 / 后台点亮直拉加横幅兜底 / 熄屏或锁屏 full-screen intent 拉起，响铃由服务前台点亮直拉、广播后台点亮直拉或熄屏/锁屏 full-screen intent 拉起；创建与复用 Intent 时均请求锁屏显示与点亮屏幕；监听服务广播切换通道并在到达响铃时写 LIGHT_WAKE_ENDED；兜底外放秒数只读取 WakeSessionStore 中服务层写入的首次外放时间戳并在离开时恢复系统亮度；确认、贪睡或关闭后结束 Activity 并交还系统熄屏。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.rules.SnoozePolicy
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmRingingService
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.theme.OneWakeMotion
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

@Composable
private fun RingingScreenFade(ringing: Boolean, content: @Composable () -> Unit) {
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
    Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = ringingAlpha.value }) {
        content()
    }
}

class RingActivity : ComponentActivity() {
    private var alarmId: String = ""
    private var alarm by mutableStateOf<Alarm?>(null)
    private var channel by mutableStateOf(OutputChannel.NONE)
    private var headphoneDeviceName by mutableStateOf<String?>(null)
    private var ringing by mutableStateOf(false)
    private var snoozeCount by mutableIntStateOf(0)
    private var lightStartMillis: Long? by mutableStateOf(null)
    private var lightTotalMillis: Long = 0L
    private var lightProgress by mutableFloatStateOf(0f)
    private var lightRemainingMillis by mutableLongStateOf(0L)
    private var speakerStartedAtMillis by mutableStateOf<Long?>(null)
    private var speakerElapsedSeconds by mutableIntStateOf(0)
    private var lightEventActive = false
    private var lightSkippedLogged = false
    private var receiverRegistered = false

    private val lightMode: Boolean
        get() = lightStartMillis != null

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) != alarmId) {
                return
            }
            updateChannel(parseChannel(intent.getStringExtra(AlarmIntents.EXTRA_CHANNEL)))
            refreshHeadphoneDeviceName()
            val isRinging = intent.getBooleanExtra(AlarmIntents.EXTRA_RINGING, true)
            if (isRinging) {
                endLightEvent(LightWakeEvents.END_RINGING)
            }
            ringing = isRinging
            refreshSnoozeCount()
            if (!isRinging && !isFinishing) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOnLockScreen()
        applyIntent(intent)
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
        val currentAlarm = alarm
        if (lightMode && !ringing) {
            LightWakeScreen(
                progress = lightProgress,
                alarm = currentAlarm,
                remainingMillis = lightRemainingMillis,
                onStopLight = ::stopLightWake,
            )
        } else {
            RingingScreenFade(ringing = ringing) {
                RingingScreen(
                    alarm = currentAlarm,
                    channel = channel,
                    onConfirmed = ::confirmAlarm,
                    onDisarm = ::disarmAlarm,
                    headphoneDeviceName = headphoneDeviceName,
                    lightProgress = if (lightMode) lightProgress else null,
                    snoozeMinutes = currentAlarm?.snoozeMinutes ?: 0,
                    snoozeRemaining = ((currentAlarm?.snoozeMaxCount ?: 0) - snoozeCount).coerceAtLeast(0),
                    canSnooze = currentAlarm != null && SnoozePolicy.canSnooze(currentAlarm, snoozeCount),
                    onSnooze = ::snoozeAlarm,
                    speakerElapsedSeconds = speakerElapsedSeconds,
                )
            }
        }
        RingLightTicker()
        RingSpeakerTicker()
    }

    @Composable
    private fun RingLightTicker() {
        val startMillis = lightStartMillis ?: return
        LaunchedEffect(startMillis, lightTotalMillis) {
            while (true) {
                updateLightState()
                if (lightProgress >= 1f) {
                    break
                }
                delay(LIGHT_REFRESH_INTERVAL_MILLIS)
            }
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
        enterLightModeIfNeeded()
        refreshHeadphoneDeviceName()
        if (lightMode && alarmId.isNotBlank()) {
            lightEventActive = true
        }
        refreshRingingState()
        if (ringing) {
            endLightEvent(LightWakeEvents.END_RINGING)
        }
        refreshSnoozeCount()
        refreshSpeakerStartedAtMillis()
    }

    private fun registerStateReceiver() {
        ContextCompat.registerReceiver(
            this,
            stateReceiver,
            IntentFilter(AlarmIntents.ACTION_RING_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    override fun onResume() {
        super.onResume()
        refreshRingingState()
        refreshSnoozeCount()
        refreshSpeakerStartedAtMillis()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showOnLockScreen()
        setIntent(intent)
        applyIntent(intent)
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
        val changingConfigurations = isChangingConfigurations
        if (!changingConfigurations) {
            if (lightMode && !ringing) {
                appContainer().notifications.cancelRingingNotification()
            }
            endLightEvent(LightWakeEvents.END_CLOSED)
        }
        restoreSystemBrightness()
        if (receiverRegistered) {
            unregisterReceiver(stateReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun applyIntent(intent: Intent?) {
        val nextAlarmId = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID).orEmpty()
        if (nextAlarmId != alarmId) {
            speakerStartedAtMillis = null
            speakerElapsedSeconds = 0
            snoozeCount = 0
        }
        alarmId = nextAlarmId
        updateChannel(parseChannel(intent?.getStringExtra(AlarmIntents.EXTRA_CHANNEL)))
        if (intent?.action == AlarmIntents.ACTION_OPEN_LIGHT_WAKE) {
            val nextLightStart = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, 0L)
            val nextLightTotal = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 0L)
            if (nextLightStart != lightStartMillis || nextLightTotal != lightTotalMillis) {
                lightEventActive = false
                lightSkippedLogged = false
            }
            lightStartMillis = nextLightStart
            lightTotalMillis = nextLightTotal
        }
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
            appContainer().sessionStore.activeRingingSession()
                ?.takeIf { session -> session.alarmId == alarmId }
                ?.speakerStartedAtMillis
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
        val startMillis = lightStartMillis ?: return LightWakeEvents.SKIP_LIGHT_OFF
        if (System.currentTimeMillis() >= startMillis + lightTotalMillis) {
            return LightWakeEvents.SKIP_WINDOW_PASSED
        }
        return null
    }

    private fun hasActiveRingingSession(): Boolean = try {
        appContainer().sessionStore.activeRingingSession()?.alarmId == alarmId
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

    private fun endLightEvent(reason: String) {
        if (!lightEventActive) {
            return
        }
        lightEventActive = false
        recordLightEvent(LightWakeEvents.ENDED, reason)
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
        if (!lightMode) {
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enterImmersive()
        updateLightState()
    }

    private fun updateLightState() {
        val start = lightStartMillis ?: return
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        lightProgress = LightRamp.progress(elapsed, lightTotalMillis)
        lightRemainingMillis = (lightTotalMillis - elapsed).coerceAtLeast(0L)
        applyWindowBrightness(lightProgress)
    }

    private fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun applyWindowBrightness(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        val brightness = MIN_WINDOW_BRIGHTNESS + (MAX_WINDOW_BRIGHTNESS - MIN_WINDOW_BRIGHTNESS) * clamped
        val attributes = window.attributes
        if (attributes.screenBrightness != brightness) {
            attributes.screenBrightness = brightness
            window.attributes = attributes
        }
    }

    private fun restoreSystemBrightness() {
        val attributes = window.attributes
        if (attributes.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = attributes
        }
    }

    private fun refreshRingingState() {
        if (alarmId.isBlank() || ringing) {
            return
        }
        val active = try {
            appContainer().sessionStore.activeRingingSession()?.alarmId == alarmId
        } catch (_: StorageException) {
            false
        }
        if (active) {
            endLightEvent(LightWakeEvents.END_RINGING)
            ringing = true
        }
    }

    private fun refreshSnoozeCount() {
        if (alarmId.isBlank()) {
            return
        }
        snoozeCount = try {
            appContainer().sessionStore.snoozeState(alarmId)?.count ?: 0
        } catch (_: StorageException) {
            0
        }
    }

    private fun loadAlarm(id: String): Alarm? = try {
        appContainer().alarmRepository.loadAll().firstOrNull { it.id == id }
    } catch (_: StorageException) {
        null
    }

    private fun confirmAlarm() {
        endLightEvent(LightWakeEvents.END_CONFIRMED)
        if (alarmId.isNotBlank()) {
            val confirmIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmIntents.ACTION_SERVICE_CONFIRM
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            }
            startService(confirmIntent)
        }
        finish()
    }

    private fun disarmAlarm() {
        endLightEvent(LightWakeEvents.END_DISARMED)
        if (alarmId.isNotBlank()) {
            val disarmIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmIntents.ACTION_SERVICE_DISARM
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            }
            startService(disarmIntent)
        }
        finish()
    }

    private fun stopLightWake() {
        endLightEvent(LightWakeEvents.END_STOPPED)
        appContainer().notifications.cancelRingingNotification()
        finish()
    }

    private fun snoozeAlarm() {
        endLightEvent(LightWakeEvents.END_SNOOZED)
        if (alarmId.isNotBlank()) {
            val snoozeIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmIntents.ACTION_SERVICE_SNOOZE
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            }
            startService(snoozeIntent)
        }
        finish()
    }

    private fun showOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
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
        private const val MIN_WINDOW_BRIGHTNESS = 0.02f
        private const val MAX_WINDOW_BRIGHTNESS = 1.0f
        private const val LIGHT_REFRESH_INTERVAL_MILLIS = 100L
    }
}

internal fun speakerElapsedSeconds(startedAtMillis: Long, nowMillis: Long): Int = ((nowMillis - startedAtMillis) / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)

private const val MILLIS_PER_SECOND = 1000L
