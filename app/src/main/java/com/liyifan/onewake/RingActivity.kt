// [INPUT]: 依赖 Compose 运行时/animation/core/graphicsLayer、OneWakeTheme/OneWakeMotion/rememberReducedMotion、RingingScreen、LightWakeScreen、core 包 Alarm/OutputChannel/LightRamp/SnoozePolicy/LightWakeSession、AlarmIntents、LightWakeEvents、LightWakeController（appContainer().lightWake）、LightWakeBrightness、AlarmRepository 与 StorageException
// [OUTPUT]: 提供 RingActivity：锁屏可见的响铃与光唤醒宿主，创建与复用 Intent 时调用 setShowWhenLocked(true) 与 setTurnScreenOn(true)（onResume 再次兜底）确保熄屏点亮与锁屏显示；光唤醒页以持久化 LightWakeSession 为真源，离开/返回不结束会话也不取消通知，外部停止或关闭闹钟时自动结束；光唤醒页全屏浅色深字、窗口亮度从当前系统亮度渐升到 1.0（写入失败时如实显示提示）、「回到闹钟」入口与长按 1 秒「停止光唤醒」；T_start 后不关闭直接承接响铃页；兜底外放秒数从会话存储读取服务层记录的首次外放时间戳
// [POS]: app 模块的响铃与光唤醒页宿主。光唤醒自动拉起只发生在 AlarmTriggerReceiver 收到触发广播的那一刻一次；用户离开页面后不再自动跳回，只能由首页状态卡、通知或用户主动打开；通知与会话生命周期归 LightWakeController，本 Activity 只观察会话状态并渲染；响铃由服务前台点亮直拉、广播后台点亮直拉或熄屏/锁屏 full-screen intent 拉起。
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.rules.SnoozePolicy
import com.liyifan.onewake.core.storage.LightWakeSession
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmRingingService
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.platform.applyWindowBrightness
import com.liyifan.onewake.platform.keepScreenOn
import com.liyifan.onewake.platform.readCurrentScreenBrightness
import com.liyifan.onewake.platform.releaseKeepScreenOn
import com.liyifan.onewake.platform.restoreWindowBrightness
import com.liyifan.onewake.platform.windowBrightnessFor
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

    private val lightMode: Boolean
        get() = lightOrigin

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) != alarmId) {
                return
            }
            updateChannel(parseChannel(intent.getStringExtra(AlarmIntents.EXTRA_CHANNEL)))
            refreshHeadphoneDeviceName()
            val isRinging = intent.getBooleanExtra(AlarmIntents.EXTRA_RINGING, true)
            ringing = isRinging
            if (isRinging) {
                appContainer().lightWake.endForRinging(alarmId)
            }
            refreshSnoozeCount()
            if (!isRinging && !hasActiveLightSession() && !isFinishing) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOnLockScreen()
        appContainer().lightWake.refreshFromStore()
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
            if (!showLightPage) {
                return@LaunchedEffect
            }
            if (activeLight == null && !isFinishing) {
                finish()
            }
        }
    }

    @Composable
    private fun LightWakeTicker(session: LightWakeSession?) {
        LaunchedEffect(session?.lightStartMillis, session?.lightTotalMillis) {
            val current = session ?: return@LaunchedEffect
            while (true) {
                updateLightState(current)
                if (lightProgress >= 1f) {
                    break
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
        val currentAlarm = alarm
        RingingScreenFade(ringing = ringing) {
            RingingScreen(
                alarm = currentAlarm,
                channel = channel,
                onConfirmed = ::confirmAlarm,
                onDisarm = ::disarmAlarm,
                headphoneDeviceName = headphoneDeviceName,
                lightProgress = if (lightOrigin) lightProgress else null,
                snoozeMinutes = currentAlarm?.snoozeMinutes ?: 0,
                snoozeRemaining = ((currentAlarm?.snoozeMaxCount ?: 0) - snoozeCount).coerceAtLeast(0),
                canSnooze = currentAlarm != null && SnoozePolicy.canSnooze(currentAlarm, snoozeCount),
                onSnooze = ::snoozeAlarm,
                speakerElapsedSeconds = speakerElapsedSeconds,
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
        if (lightOrigin) {
            if (activeLight != null) {
                lightStartMillis = activeLight.lightStartMillis
                lightTotalMillis = activeLight.lightTotalMillis
            }
        }
        refreshHeadphoneDeviceName()
        refreshRingingState()
        refreshSnoozeCount()
        refreshSpeakerStartedAtMillis()
        enterLightModeIfNeeded()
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
        showOnLockScreen()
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
        if (!isChangingConfigurations) {
            restoreWindowBrightness(window)
            releaseKeepScreenOn(window)
        }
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
            lightOrigin = false
            lightStartMillis = null
            lightTotalMillis = 0L
        }
        alarmId = nextAlarmId
        updateChannel(parseChannel(intent?.getStringExtra(AlarmIntents.EXTRA_CHANNEL)))
        if (intent?.action == AlarmIntents.ACTION_OPEN_LIGHT_WAKE) {
            lightOrigin = true
            lightSkippedLogged = false
            val nextLightStart = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, 0L)
            val nextLightTotal = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 0L)
            lightStartMillis = nextLightStart.takeIf { it > 0L }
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
        val session = activeLightSession()
        if (session == null) {
            return LightWakeEvents.SKIP_LIGHT_OFF
        }
        if (System.currentTimeMillis() >= session.lightStartMillis + session.lightTotalMillis) {
            return LightWakeEvents.SKIP_WINDOW_PASSED
        }
        return null
    }

    private fun activeLightSession(): LightWakeSession? = try {
        appContainer().lightWake.activeSession()?.takeIf { it.alarmId == alarmId }
    } catch (_: StorageException) {
        null
    }

    private fun hasActiveLightSession(): Boolean = activeLightSession() != null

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
        keepScreenOn(window)
        enterImmersive()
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

    private fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
            appContainer().lightWake.endForRinging(alarmId)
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

    private fun snoozeAlarm() {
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
        private const val LIGHT_REFRESH_INTERVAL_MILLIS = 100L
    }
}

internal fun speakerElapsedSeconds(startedAtMillis: Long, nowMillis: Long): Int = ((nowMillis - startedAtMillis) / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)

private const val MILLIS_PER_SECOND = 1000L
