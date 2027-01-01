// [INPUT]: 依赖 Compose UI/Material3/animation、AlarmListScreen、AlarmEditScreen、PermissionGuideScreen、EventLogScreen、SettingsScreen、UpdateBanner、UpdateReadyDialog、BottomOverlayHost、LightWakeStatusBar、UpdatePromptPolicy/UpdateNotificationPolicy/UpdateAppInfo、TrialRoute、appContainer()、RouteDetector、AlarmScheduler、EventLog、AlarmIntents、AlarmRingingService、LightWakeController/LightWakeEvents/LightWakeBrightness、NotificationPermissionState 的 readNotificationPermissionStatus/PermissionRequestMemory/notificationSettingsIntent/appDetailsIntent、core 规则 LightRamp、ui/theme 的 OneWakePageTransition/banner 过渡与 Android 权限/设置 Intent
// [OUTPUT]: 提供 MainActivity：Compose 根界面与首页/编辑页/权限引导页（来源可为首页或设置页）/事件记录页（含清空记录，来源可为首页或设置页）/设置页/试跑页切换（300ms 滑动转场按层级前进或反向；底部浮层队列 BottomOverlayHost 承载更新横幅 250ms 上滑淡入淡出与设置/编辑/权限/事件页光唤醒页内状态条，测量横幅高度作为首页/编辑/设置/权限/事件页滚动内容的 bottomContentInset（仅追加末尾内边距，不重排可见内容），首页为右下新建按钮预留 88dp 底部避让且浮层不引起页面重排），负责实时路由与响铃状态刷新（首页正在响铃卡、光唤醒进行中状态卡与「回到光唤醒」「停止光唤醒」入口）、按光唤醒会话在 MainActivity 窗口持续渐升亮度（离开光唤醒页后仍继续）与恢复、闹钟增删改时通知 LightWakeController 停止或重算光唤醒、闹钟持久化、损坏重置、调度、五项权限状态与必需项缺失计数（不含可选蓝牙；通知同时检查运行时权限、系统通知总开关与闹钟响铃渠道，系统关闭时权限页文案为「系统通知已关闭」、首页显示告警与修复入口）、去设置回退（通知不可运行时请求或永久拒绝直达应用通知设置，运行时被拒回调立即打开通知设置，蓝牙永久拒绝回退应用详情）、设置页权限/事件直达与 GitHub 来源用系统浏览器 ACTION_VIEW 打开、自动更新前台检查/底部队列横幅（含 AVAILABLE 稍后/忽略）/就绪弹层/返回续装
// [POS]: app 模块的入口 Activity。当前页面与闹钟列表由 OneWakeViewModel 持有（配置变更不丢失）；响铃中与输出通道只读 WakeSessionStore（activeChannel 为唯一真源，缺失按未知保守呈现）；光唤醒会话由 LightWakeController 的 StateFlow 驱动，首页、设置、编辑均不触发重新拉起；首页进入、onResume 与路由/响铃广播仅触发 refreshTick 重新查询并重排调度。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.bluetooth.BluetoothA2dp
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.storage.LightWakeSession
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmRingingService
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.platform.NotificationPermissionStatus
import com.liyifan.onewake.platform.NotificationPermissionStatus.GRANTED
import com.liyifan.onewake.platform.NotificationPermissionStatus.RINGING_CHANNEL_DISABLED
import com.liyifan.onewake.platform.NotificationPermissionStatus.SYSTEM_DISABLED
import com.liyifan.onewake.platform.PermissionRequestMemory
import com.liyifan.onewake.platform.appDetailsIntent
import com.liyifan.onewake.platform.applyWindowBrightness
import com.liyifan.onewake.platform.keepScreenOn
import com.liyifan.onewake.platform.notificationSettingsIntent
import com.liyifan.onewake.platform.readCurrentScreenBrightness
import com.liyifan.onewake.platform.readNotificationPermissionStatus
import com.liyifan.onewake.platform.releaseKeepScreenOn
import com.liyifan.onewake.platform.restoreWindowBrightness
import com.liyifan.onewake.platform.windowBrightnessFor
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.BottomOverlayHost
import com.liyifan.onewake.ui.EventLogScreen
import com.liyifan.onewake.ui.LightWakeActiveUi
import com.liyifan.onewake.ui.LightWakeStatusBar
import com.liyifan.onewake.ui.NotificationBlocked
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.SettingsScreen
import com.liyifan.onewake.ui.UpdateBanner
import com.liyifan.onewake.ui.UpdateReadyDialog
import com.liyifan.onewake.ui.nextEnabledAlarm
import com.liyifan.onewake.ui.theme.OneWakePageDirection
import com.liyifan.onewake.ui.theme.OneWakePageTransition
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.bannerEnterTransition
import com.liyifan.onewake.ui.theme.bannerExitTransition
import com.liyifan.onewake.ui.theme.rememberReducedMotion
import com.liyifan.onewake.update.UpdateAppInfo
import com.liyifan.onewake.update.UpdateConfig
import com.liyifan.onewake.update.UpdateNotificationPolicy
import com.liyifan.onewake.update.UpdatePromptDecision
import com.liyifan.onewake.update.UpdatePromptPolicy
import com.liyifan.onewake.update.UpdateSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    private var refreshTick by mutableIntStateOf(0)
    private var routeReceiverRegistered = false
    private val permissionMemory by lazy { PermissionRequestMemory(applicationContext) }
    private val store: OneWakeViewModel by lazy {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = OneWakeViewModel(appContainer(), applicationContext) as T
        }
        ViewModelProvider(this, factory)[OneWakeViewModel::class.java]
    }

    private val routeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // 广播只作为刷新触发器；当前响铃与输出通道以 WakeSessionStore 为唯一真源。
            refreshTick++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registerRouteReceiver()
        val permissionCallbacks = PermissionCallbacks(
            openExactAlarm = ::openExactAlarmSettings,
            requestNotification = ::requestNotificationPermission,
            openFullScreenIntent = ::openFullScreenIntentSettings,
            requestBluetooth = ::requestBluetoothPermission,
            openBattery = ::openBatteryOptimizationSettings,
        )
        val ringingCallbacks = RingingCallbacks(
            onConfirm = ::confirmRingingAlarm,
            onSnooze = ::snoozeRingingAlarm,
            onDisarm = ::disarmRingingAlarm,
        )
        setContent {
            OneWakeTheme {
                OneWakeRoot(
                    container = appContainer(),
                    store = store,
                    refreshTick = refreshTick,
                    callbacks = AppCallbacks(
                        permission = permissionCallbacks,
                        ringing = ringingCallbacks,
                        onOpenSource = ::openSourceRepository,
                    ),
                    onRefresh = { refreshTick++ },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++
        appContainer().updateManager.onAppForeground()
    }

    override fun onDestroy() {
        if (routeReceiverRegistered) {
            unregisterReceiver(routeReceiver)
            routeReceiverRegistered = false
        }
        super.onDestroy()
    }

    @Deprecated("兼容旧版权限回调；Activity Result API 迁移在后续卡片处理")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_NOTIFICATIONS && !isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)) {
            openNotificationSettings()
        }
        refreshTick++
    }

    private fun confirmRingingAlarm(alarm: Alarm) {
        sendRingingServiceAction(AlarmIntents.ACTION_SERVICE_CONFIRM, alarm)
    }

    private fun snoozeRingingAlarm(alarm: Alarm) {
        sendRingingServiceAction(AlarmIntents.ACTION_SERVICE_SNOOZE, alarm)
    }

    private fun disarmRingingAlarm(alarm: Alarm) {
        sendRingingServiceAction(AlarmIntents.ACTION_SERVICE_DISARM, alarm)
    }

    private fun sendRingingServiceAction(action: String, alarm: Alarm) {
        val intent = Intent(this, AlarmRingingService::class.java).apply {
            this.action = action
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        }
        startService(intent)
    }

    private fun registerRouteReceiver() {
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(AlarmIntents.ACTION_RING_STATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            isPermissionGranted(Manifest.permission.BLUETOOTH_CONNECT)
        ) {
            filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(this, routeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        routeReceiverRegistered = true
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            openSettings { Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()) }
        } else {
            openAppDetails()
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !isPermissionGranted(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            val canRequestRuntime = !permissionMemory.hasRequested(Manifest.permission.POST_NOTIFICATIONS) ||
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)
            if (canRequestRuntime) {
                permissionMemory.markRequested(Manifest.permission.POST_NOTIFICATIONS)
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_CODE_NOTIFICATIONS,
                )
                return
            }
        }
        openNotificationSettings()
    }

    private fun openNotificationSettings() {
        openSettings { notificationSettingsIntent(this) }
    }

    private fun openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            openSettings { Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri()) }
        } else {
            openAppDetails()
        }
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !isPermissionGranted(Manifest.permission.BLUETOOTH_CONNECT)
        ) {
            val canRequestRuntime = !permissionMemory.hasRequested(Manifest.permission.BLUETOOTH_CONNECT) ||
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.BLUETOOTH_CONNECT)
            if (canRequestRuntime) {
                permissionMemory.markRequested(Manifest.permission.BLUETOOTH_CONNECT)
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                    REQUEST_CODE_BLUETOOTH,
                )
                return
            }
        }
        openAppDetails()
    }

    private fun openBatteryOptimizationSettings() {
        openSettings { Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()) }
    }

    private fun openAppDetails() {
        openSettings { appDetailsIntent(this) }
    }

    private fun openSettings(intentFactory: () -> Intent) {
        try {
            startActivity(intentFactory())
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    private fun openSourceRepository() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(sourceRepositoryUrl()))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // 设备没有浏览器时停留在设置页。
        }
    }

    private fun sourceRepositoryUrl(): String = "https://github.com/${UpdateConfig.REPOSITORY_OWNER}/${UpdateConfig.REPOSITORY_NAME}"

    private fun packageUri(): Uri = Uri.parse("package:$packageName")

    private fun isPermissionGranted(permission: String): Boolean = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        internal const val REQUEST_CODE_NOTIFICATIONS = 100
        internal const val REQUEST_CODE_BLUETOOTH = 101
    }
}

private data class PermissionCallbacks(
    val openExactAlarm: () -> Unit,
    val requestNotification: () -> Unit,
    val openFullScreenIntent: () -> Unit,
    val requestBluetooth: () -> Unit,
    val openBattery: () -> Unit,
)

private data class RingingCallbacks(
    val onConfirm: (Alarm) -> Unit,
    val onSnooze: (Alarm) -> Unit,
    val onDisarm: (Alarm) -> Unit,
)

private data class AppCallbacks(
    val permission: PermissionCallbacks,
    val ringing: RingingCallbacks,
    val onOpenSource: () -> Unit,
)

private enum class AppOrigin { HOME, SETTINGS }

private sealed interface AppScreen {
    data object Home : AppScreen
    data class Edit(val alarm: Alarm?) : AppScreen
    data class Permissions(val origin: AppOrigin = AppOrigin.HOME) : AppScreen
    data class Trial(val alarm: Alarm) : AppScreen
    data class Events(val origin: AppOrigin = AppOrigin.HOME) : AppScreen
    data object Settings : AppScreen
}

private fun AppScreen.depth(): Int = when (this) {
    AppScreen.Home -> 0
    is AppScreen.Permissions -> if (origin == AppOrigin.SETTINGS) 2 else 1
    is AppScreen.Events -> if (origin == AppOrigin.SETTINGS) 2 else 1
    else -> 1
}

private fun AppScreen.backTarget(): AppScreen = when (this) {
    is AppScreen.Permissions -> if (origin == AppOrigin.SETTINGS) AppScreen.Settings else AppScreen.Home
    is AppScreen.Events -> if (origin == AppOrigin.SETTINGS) AppScreen.Settings else AppScreen.Home
    else -> AppScreen.Home
}

private fun AppScreen.showsLightWakeStatusBar(): Boolean = when (this) {
    AppScreen.Settings, is AppScreen.Edit, is AppScreen.Permissions, is AppScreen.Events -> true
    else -> false
}

private class OneWakeViewModel(
    private val container: AppContainer,
    private val context: Context,
) : ViewModel() {
    var screen by mutableStateOf<AppScreen>(AppScreen.Home)
    var alarms by mutableStateOf(emptyList<Alarm>())
    var storageError by mutableStateOf<String?>(null)

    fun loadAndReschedule() {
        try {
            val loaded = container.alarmRepository.loadAll()
            alarms = loaded
            container.scheduler.scheduleAll(loaded)
            container.lightWake.refreshFromStore()
            container.lightWake.reconcile(loaded)
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun resetStorage() {
        try {
            container.alarmRepository.reset()
            container.eventLog.record("STORAGE_RESET")
            container.lightWake.stop(null, LightWakeEvents.END_ALARM_REMOVED)
            alarms = emptyList()
            storageError = null
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun toggleEnabled(alarm: Alarm, enabled: Boolean) {
        try {
            val updated = alarm.copy(enabled = enabled)
            container.alarmRepository.upsert(updated)
            container.scheduler.schedule(updated)
            container.lightWake.onAlarmSaved(updated)
            container.eventLog.record(if (enabled) "ALARM_ENABLED" else "ALARM_DISABLED", alarm.id)
            reload()
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun save(alarm: Alarm) {
        try {
            container.alarmRepository.upsert(alarm)
            container.scheduler.schedule(alarm)
            container.lightWake.onAlarmSaved(alarm)
            container.eventLog.record("ALARM_SAVED", alarm.id)
            reload()
            screen = AppScreen.Home
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun delete(alarm: Alarm) {
        try {
            container.alarmRepository.delete(alarm.id)
            container.scheduler.cancel(alarm.id)
            container.lightWake.onAlarmRemoved(alarm.id)
            container.eventLog.record("ALARM_DELETED", alarm.id)
            reload()
            screen = AppScreen.Home
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun navigate(target: AppScreen) {
        screen = target
    }

    private fun reload() {
        try {
            alarms = container.alarmRepository.loadAll()
            storageError = null
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    private fun setStorageError() {
        storageError = context.getString(R.string.home_storage_error)
    }
}

private data class HomeUi(
    val nextAlarm: Alarm?,
    val ringingAlarm: Alarm?,
    val ringingChannel: OutputChannel,
    val ringingSnoozeRemaining: Int,
    val headphoneConnected: Boolean,
    val headphoneDeviceName: String?,
    val volumePercent: Int,
    val exactAlarmDegraded: Boolean,
    val lightWakeSession: LightWakeSession?,
    val lightWake: LightWakeActiveUi?,
    val notificationBlocked: NotificationBlocked?,
)

private data class UpdateOverlayState(
    val snapshot: UpdateSnapshot,
    val checking: Boolean,
    val canInstall: Boolean,
    val decision: UpdatePromptDecision,
)

@Composable
private fun rememberHomeUi(
    container: AppContainer,
    store: OneWakeViewModel,
    refreshTick: Int,
    lightWakeSession: LightWakeSession?,
    nowMillis: Long,
): HomeUi {
    val context = LocalContext.current
    val nextAlarm = remember(store.alarms, refreshTick) { nextEnabledAlarm(store.alarms) }
    val ringingSession = remember(store.alarms, refreshTick) {
        container.sessionStore.activeRingingSession()
    }
    val ringingAlarm = remember(store.alarms, ringingSession) {
        store.alarms.firstOrNull { it.id == ringingSession?.alarmId }
    }
    val ringingSnoozeRemaining = remember(refreshTick, ringingAlarm) {
        val alarm = ringingAlarm
        if (alarm == null) {
            0
        } else {
            val snoozeCount = container.sessionStore.snoozeState(alarm.id)?.count ?: 0
            (alarm.snoozeMaxCount - snoozeCount).coerceAtLeast(0)
        }
    }
    val bluetoothAsSpeaker = nextAlarm?.bluetoothDevicesAreSpeakers == true
    val headphoneConnected = remember(refreshTick, bluetoothAsSpeaker) {
        container.routeDetector.currentRoute(bluetoothAsSpeaker) == RouteState.HEADPHONE
    }
    val headphoneDeviceName = remember(refreshTick, bluetoothAsSpeaker) {
        container.routeDetector.currentHeadphoneDeviceName(bluetoothAsSpeaker)
    }
    val ringingChannel = remember(ringingAlarm, ringingSession) {
        if (ringingAlarm == null) {
            OutputChannel.NONE
        } else {
            ringingSession?.activeChannel ?: OutputChannel.NONE
        }
    }
    val volumePercent = remember(refreshTick) { currentAlarmVolumePercent(context) }
    val exactAlarmDegraded = remember(refreshTick) { container.scheduler.isExactAlarmDegraded() }
    val lightWake = remember(lightWakeSession, nowMillis) {
        lightWakeSession?.let { session ->
            val elapsed = (nowMillis - session.lightStartMillis).coerceAtLeast(0L)
            LightWakeActiveUi(
                remainingMillis = (session.lightTotalMillis - elapsed).coerceAtLeast(0L),
                progress = LightRamp.progress(elapsed, session.lightTotalMillis),
            )
        }
    }
    val notificationBlocked = rememberNotificationBlocked(refreshTick, context)
    return HomeUi(
        nextAlarm = nextAlarm,
        ringingAlarm = ringingAlarm,
        ringingChannel = ringingChannel,
        ringingSnoozeRemaining = ringingSnoozeRemaining,
        headphoneConnected = headphoneConnected,
        headphoneDeviceName = headphoneDeviceName,
        volumePercent = volumePercent,
        exactAlarmDegraded = exactAlarmDegraded,
        lightWakeSession = lightWakeSession,
        lightWake = lightWake,
        notificationBlocked = notificationBlocked,
    )
}

@Composable
private fun rememberNotificationBlocked(refreshTick: Int, context: Context): NotificationBlocked? = remember(refreshTick) {
    notificationBlockedFor(readNotificationPermissionStatus(context))
}

private fun notificationBlockedFor(status: NotificationPermissionStatus): NotificationBlocked? = when (status) {
    GRANTED -> null
    NotificationPermissionStatus.RUNTIME_DENIED -> NotificationBlocked.PERMISSION_MISSING
    SYSTEM_DISABLED, RINGING_CHANNEL_DISABLED -> NotificationBlocked.SYSTEM_DISABLED
}

@Composable
private fun rememberUpdateOverlayState(
    container: AppContainer,
    refreshTick: Int,
    isRinging: Boolean,
): UpdateOverlayState {
    val context = LocalContext.current
    val snapshot by container.updateStore.snapshot.collectAsState()
    val checking by container.updateManager.checking.collectAsState()
    val canInstall = remember(refreshTick) { container.updateManager.canRequestPackageInstalls() }
    val canPostNotification = remember(refreshTick) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        UpdateNotificationPolicy.canPostNotification(Build.VERSION.SDK_INT, granted)
    }
    val decision = UpdatePromptPolicy.decide(
        snapshot = snapshot,
        nowMillis = System.currentTimeMillis(),
        isRinging = isRinging,
        canPostNotification = canPostNotification,
    )
    return UpdateOverlayState(snapshot = snapshot, checking = checking, canInstall = canInstall, decision = decision)
}

@Composable
private fun OneWakeRoot(
    container: AppContainer,
    store: OneWakeViewModel,
    refreshTick: Int,
    callbacks: AppCallbacks,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val lightWakeSession by container.lightWake.session.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lightWakeSession) {
        if (lightWakeSession != null) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(STATUS_TICK_MILLIS)
            }
        } else {
            nowMillis = System.currentTimeMillis()
        }
    }
    LightWakeWindowBrightnessEffect(lightWakeSession = lightWakeSession, context = context)
    val home = rememberHomeUi(container, store, refreshTick, lightWakeSession, nowMillis)
    val updateUi = rememberUpdateOverlayState(container, refreshTick, isRinging = home.ringingAlarm != null)
    val updateBannerInset = rememberUpdateBannerInset(updateUi.decision.showBanner)
    LaunchedEffect(refreshTick) { store.loadAndReschedule() }
    LaunchedEffect(store.screen) {
        if (store.screen == AppScreen.Home) {
            onRefresh()
        }
    }
    val screenUi = ScreenHostUi(
        container = container,
        store = store,
        home = home,
        refreshTick = refreshTick,
        permissionCallbacks = callbacks.permission,
        updateUi = updateUi,
        ringingCallbacks = callbacks.ringing,
        onOpenSource = callbacks.onOpenSource,
        context = context,
        bottomContentInset = updateBannerInset.inset,
    )

    val lightWakeBarActive = home.lightWake?.takeIf { store.screen.showsLightWakeStatusBar() }
    val bottomClearance = if (store.screen == AppScreen.Home) HOME_FAB_CLEARANCE else 0.dp
    Box(modifier = Modifier.fillMaxSize()) {
        OneWakePageTransition(
            targetState = store.screen,
            modifier = Modifier.fillMaxSize(),
            directionFor = { initial, target ->
                if (target.depth() < initial.depth()) OneWakePageDirection.REVERSE else OneWakePageDirection.FORWARD
            },
        ) { current ->
            AppScreenContent(screen = current, ui = screenUi)
        }
        AppOverlays(
            container = container,
            updateUi = updateUi,
            lightWakeBarActive = lightWakeBarActive,
            lightWakeSession = home.lightWakeSession,
            bottomClearance = bottomClearance,
            onEnableNotifications = callbacks.permission.requestNotification,
            onBannerHeightChanged = updateBannerInset.onHeightChanged,
        )
    }
}

private data class UpdateBannerInset(
    val inset: Dp,
    val onHeightChanged: (Int) -> Unit,
)

@Composable
private fun rememberUpdateBannerInset(showBanner: Boolean): UpdateBannerInset {
    var heightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val inset = if (showBanner && heightPx > 0) with(density) { heightPx.toDp() } else 0.dp
    val onHeightChanged: (Int) -> Unit = { height -> if (height != heightPx) heightPx = height }
    return UpdateBannerInset(inset = inset, onHeightChanged = onHeightChanged)
}

@Composable
private fun BoxScope.AppOverlays(
    container: AppContainer,
    updateUi: UpdateOverlayState,
    lightWakeBarActive: LightWakeActiveUi?,
    lightWakeSession: LightWakeSession?,
    bottomClearance: Dp = 0.dp,
    onEnableNotifications: () -> Unit,
    onBannerHeightChanged: (Int) -> Unit = {},
) {
    BottomOverlayHost(
        modifier = Modifier.align(Alignment.BottomCenter),
        bottomClearance = bottomClearance,
    ) {
        if (lightWakeBarActive != null) {
            LightWakeStatusBar(
                active = lightWakeBarActive,
                onStopLightWake = {
                    lightWakeSession?.let { session ->
                        container.lightWake.stop(session.alarmId, LightWakeEvents.END_STOPPED)
                    }
                },
            )
        }
        UpdateBannerHost(
            container = container,
            updateUi = updateUi,
            onEnableNotifications = onEnableNotifications,
            onBannerHeightChanged = onBannerHeightChanged,
        )
    }
    UpdateReadyDialogHost(container = container, updateUi = updateUi)
}

@Composable
private fun LightWakeWindowBrightnessEffect(lightWakeSession: LightWakeSession?, context: Context) {
    LaunchedEffect(lightWakeSession) {
        val activityWindow = (context as? Activity)?.window ?: return@LaunchedEffect
        if (lightWakeSession == null) {
            releaseKeepScreenOn(activityWindow)
            restoreWindowBrightness(activityWindow)
            return@LaunchedEffect
        }
        keepScreenOn(activityWindow)
        val baseBrightness = readCurrentScreenBrightness(context)
        while (isActive) {
            val elapsed = (System.currentTimeMillis() - lightWakeSession.lightStartMillis).coerceAtLeast(0L)
            val progress = LightRamp.progress(elapsed, lightWakeSession.lightTotalMillis)
            applyWindowBrightness(activityWindow, windowBrightnessFor(baseBrightness, progress))
            delay(BRIGHTNESS_REFRESH_MILLIS)
        }
    }
}

private data class ScreenHostUi(
    val container: AppContainer,
    val store: OneWakeViewModel,
    val home: HomeUi,
    val refreshTick: Int,
    val permissionCallbacks: PermissionCallbacks,
    val updateUi: UpdateOverlayState,
    val ringingCallbacks: RingingCallbacks,
    val onOpenSource: () -> Unit,
    val context: Context,
    val bottomContentInset: Dp,
)

@Composable
private fun AppScreenContent(screen: AppScreen, ui: ScreenHostUi) {
    val store = ui.store
    val home = ui.home
    when (screen) {
        AppScreen.Home -> AlarmListScreen(
            alarms = store.alarms,
            status = BedtimeStatusUi(
                headphoneConnected = home.headphoneConnected,
                nextAlarm = home.nextAlarm,
                alarmVolumePercent = home.volumePercent,
                exactAlarmDegraded = home.exactAlarmDegraded,
                headphoneDeviceName = home.headphoneDeviceName,
                lightWakeActive = home.lightWake,
                notificationBlocked = home.notificationBlocked,
            ),
            storageError = store.storageError,
            ringingAlarm = home.ringingAlarm,
            ringingChannel = home.ringingChannel,
            onConfirmRinging = { home.ringingAlarm?.let(ui.ringingCallbacks.onConfirm) },
            ringingSnoozeRemaining = home.ringingSnoozeRemaining,
            onSnoozeRinging = { home.ringingAlarm?.let(ui.ringingCallbacks.onSnooze) },
            onDisarmRinging = { home.ringingAlarm?.let(ui.ringingCallbacks.onDisarm) },
            actions = homeActions(ui.container, store, home, ui.context),
            bottomContentInset = ui.bottomContentInset,
        )
        is AppScreen.Edit -> AlarmEditScreen(
            initialAlarm = screen.alarm,
            onBack = { store.navigate(AppScreen.Home) },
            onSave = store::save,
            onDelete = store::delete,
            bottomContentInset = ui.bottomContentInset,
        )
        is AppScreen.Permissions -> {
            val permissionState = rememberPermissionState(ui.container, ui.context, ui.refreshTick)
            PermissionGuideScreen(
                items = buildPermissionItems(permissionState),
                onBack = { store.navigate(screen.backTarget()) },
                onAction = { index -> handlePermissionAction(index, ui.permissionCallbacks) },
                bottomContentInset = ui.bottomContentInset,
            )
        }
        is AppScreen.Trial -> TrialRoute(alarm = screen.alarm, onExit = { store.navigate(AppScreen.Home) })
        is AppScreen.Events -> EventLogRoute(
            container = ui.container,
            alarms = store.alarms,
            onBack = { store.navigate(screen.backTarget()) },
            bottomContentInset = ui.bottomContentInset,
        )
        AppScreen.Settings -> SettingsDestination(ui = ui, store = store)
    }
}

@Composable
private fun SettingsDestination(ui: ScreenHostUi, store: OneWakeViewModel) {
    val permissionState = rememberPermissionState(ui.container, ui.context, ui.refreshTick)
    SettingsScreen(
        snapshot = ui.updateUi.snapshot,
        currentVersion = UpdateAppInfo.versionName(ui.context),
        checking = ui.updateUi.checking,
        canInstall = ui.updateUi.canInstall,
        missingPermissionCount = permissionState.missingCount,
        onBack = { store.navigate(AppScreen.Home) },
        onOpenPermissions = { store.navigate(AppScreen.Permissions(AppOrigin.SETTINGS)) },
        onOpenEvents = { store.navigate(AppScreen.Events(AppOrigin.SETTINGS)) },
        onCheckUpdate = { ui.container.updateManager.checkManually() },
        onDownload = { ui.container.updateManager.retryCurrent() },
        onCancelDownload = { ui.container.updateManager.cancelDownload() },
        onUseMobile = { ui.container.updateManager.confirmMeteredDownload() },
        onRetry = { ui.container.updateManager.retryCurrent() },
        onInstall = { ui.container.updateManager.startInstall() },
        onOpenSource = ui.onOpenSource,
        bottomContentInset = ui.bottomContentInset,
    )
}

private fun homeActions(
    container: AppContainer,
    store: OneWakeViewModel,
    home: HomeUi,
    context: Context,
): AlarmListActions = AlarmListActions(
    onToggleEnabled = store::toggleEnabled,
    onAdd = { store.navigate(AppScreen.Edit(null)) },
    onEdit = { alarm -> store.navigate(AppScreen.Edit(alarm)) },
    onOpenPermissions = { store.navigate(AppScreen.Permissions()) },
    onOpenSettings = { store.navigate(AppScreen.Settings) },
    onStartTrial = { home.nextAlarm?.let { alarm -> store.navigate(AppScreen.Trial(alarm)) } },
    onResetStorage = store::resetStorage,
    onOpenLightWake = {
        home.lightWakeSession?.let { session ->
            context.startActivity(
                AlarmIntents.lightWakeActivityIntent(
                    context,
                    session.alarmId,
                    session.lightStartMillis,
                    session.lightTotalMillis,
                ),
            )
        }
    },
    onStopLightWake = {
        home.lightWakeSession?.let { session ->
            container.lightWake.stop(session.alarmId, LightWakeEvents.END_STOPPED)
        }
    },
    onOpenNotificationSettings = { openNotificationSettingsSafely(context) },
)

@Composable
private fun UpdateBannerHost(
    container: AppContainer,
    updateUi: UpdateOverlayState,
    onEnableNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    onBannerHeightChanged: (Int) -> Unit = {},
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedVisibility(
        visible = updateUi.decision.showBanner,
        enter = bannerEnterTransition(reducedMotion),
        exit = bannerExitTransition(reducedMotion),
        modifier = modifier,
    ) {
        UpdateBanner(
            snapshot = updateUi.snapshot,
            showNotificationGuide = updateUi.decision.showNotificationGuidance,
            canInstall = updateUi.canInstall,
            modifier = Modifier.onSizeChanged { onBannerHeightChanged(it.height) },
            onDownload = { container.updateManager.retryCurrent() },
            onCancelDownload = { container.updateManager.cancelDownload() },
            onRetry = { container.updateManager.retryCurrent() },
            onUseMobile = { container.updateManager.confirmMeteredDownload() },
            onInstall = { container.updateManager.startInstall() },
            onEnableNotifications = onEnableNotifications,
            onSnooze = { container.updateManager.snooze() },
            onIgnore = { container.updateManager.ignoreVersion() },
        )
    }
}

@Composable
private fun UpdateReadyDialogHost(container: AppContainer, updateUi: UpdateOverlayState) {
    if (updateUi.decision.showReadyDialog) {
        val readyVersion = updateUi.snapshot.ready?.versionName ?: updateUi.snapshot.availableVersion.orEmpty()
        UpdateReadyDialog(
            version = readyVersion,
            canInstall = updateUi.canInstall,
            onInstall = { container.updateManager.startInstall() },
            onSnooze = { container.updateManager.snooze() },
            onIgnore = { container.updateManager.ignoreVersion() },
        )
    }
}

private fun openNotificationSettingsSafely(context: Context) {
    try {
        context.startActivity(notificationSettingsIntent(context))
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(appDetailsIntent(context))
        } catch (_: ActivityNotFoundException) {
            // 设备无系统设置入口时停留在当前页。
        }
    }
}

@Composable
private fun EventLogRoute(container: AppContainer, alarms: List<Alarm>, onBack: () -> Unit, bottomContentInset: Dp) {
    var refreshKey by remember { mutableIntStateOf(0) }
    var clearFailed by remember { mutableStateOf(false) }
    val load = remember(refreshKey) { loadEvents(container) }
    val errorMessage = when {
        clearFailed -> stringResource(R.string.events_clear_failed)
        load.failed -> stringResource(R.string.events_error)
        else -> null
    }
    EventLogScreen(
        events = load.events,
        errorMessage = errorMessage,
        onBack = onBack,
        alarms = alarms,
        onClear = {
            clearFailed = !clearEvents(container)
            refreshKey++
        },
        bottomContentInset = bottomContentInset,
    )
}

private fun clearEvents(container: AppContainer): Boolean = try {
    container.eventLog.clear()
    true
} catch (_: StorageException) {
    false
}

private data class EventLogLoad(val events: List<RecordedEvent>, val failed: Boolean)

private fun loadEvents(container: AppContainer): EventLogLoad = try {
    val events = container.eventLog.readAll().sortedByDescending { it.timestampMillis }
    EventLogLoad(events = events, failed = false)
} catch (_: StorageException) {
    EventLogLoad(events = emptyList(), failed = true)
}

private fun currentAlarmVolumePercent(context: Context): Int {
    val audioManager = context.getSystemService(AudioManager::class.java)
    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
    if (maxVolume <= 0) {
        return 0
    }
    return audioManager.getStreamVolume(AudioManager.STREAM_ALARM) * PERCENT_MAX / maxVolume
}

private data class PermissionState(
    val exactAlarm: Boolean,
    val notificationStatus: NotificationPermissionStatus,
    val fullScreen: Boolean,
    val bluetooth: Boolean,
    val battery: Boolean,
) {
    val notification: Boolean
        get() = notificationStatus == GRANTED

    val missingCount: Int
        get() = listOf(exactAlarm, notification, fullScreen, battery).count { !it }
}

@Composable
private fun rememberPermissionState(
    container: AppContainer,
    context: Context,
    refreshTick: Int,
): PermissionState = remember(refreshTick) {
    PermissionState(
        exactAlarm = container.scheduler.canScheduleExactAlarms(),
        notificationStatus = readNotificationPermissionStatus(context),
        fullScreen = isFullScreenIntentGranted(context),
        bluetooth = isBluetoothGranted(context),
        battery = isIgnoringBatteryOptimizations(context),
    )
}

@Composable
private fun buildPermissionItems(state: PermissionState): List<PermissionGuideItem> {
    val actionLabel = stringResource(R.string.permission_open_settings)
    val notificationDescription = when (state.notificationStatus) {
        SYSTEM_DISABLED, RINGING_CHANNEL_DISABLED -> stringResource(R.string.permission_notification_desc_system_off)
        else -> stringResource(R.string.permission_notification_desc)
    }
    return listOf(
        PermissionGuideItem(
            title = stringResource(R.string.permission_exact_title),
            description = stringResource(R.string.permission_exact_desc),
            granted = state.exactAlarm,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_notification_title),
            description = notificationDescription,
            granted = state.notification,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_fullscreen_title),
            description = stringResource(R.string.permission_fullscreen_desc),
            granted = state.fullScreen,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_battery_title),
            description = stringResource(R.string.permission_battery_desc),
            granted = state.battery,
            actionLabel = actionLabel,
            required = true,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_bluetooth_title),
            description = stringResource(R.string.permission_bluetooth_desc),
            granted = state.bluetooth,
            actionLabel = actionLabel,
            required = false,
        ),
    )
}

private fun handlePermissionAction(index: Int, callbacks: PermissionCallbacks) {
    when (index) {
        PERMISSION_INDEX_EXACT -> callbacks.openExactAlarm()
        PERMISSION_INDEX_NOTIFICATION -> callbacks.requestNotification()
        PERMISSION_INDEX_FULLSCREEN -> callbacks.openFullScreenIntent()
        PERMISSION_INDEX_BATTERY -> callbacks.openBattery()
        PERMISSION_INDEX_BLUETOOTH -> callbacks.requestBluetooth()
    }
}

private fun isFullScreenIntentGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        return true
    }
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    return notificationManager.canUseFullScreenIntent()
}

private fun isBluetoothGranted(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
    PackageManager.PERMISSION_GRANTED

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java)
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

private const val PERMISSION_INDEX_EXACT = 0
private const val PERMISSION_INDEX_NOTIFICATION = 1
private const val PERMISSION_INDEX_FULLSCREEN = 2
private const val PERMISSION_INDEX_BATTERY = 3
private const val PERMISSION_INDEX_BLUETOOTH = 4
private const val PERCENT_MAX = 100
private const val STATUS_TICK_MILLIS = 1_000L
private const val BRIGHTNESS_REFRESH_MILLIS = 100L
private val HOME_FAB_CLEARANCE = 88.dp
