// [INPUT]: 依赖 Compose UI/Material3、AlarmListScreen、AlarmEditScreen、PermissionGuideScreen、appContainer()、AlarmRepository、AlarmScheduler、EventLog 与 Android 权限/设置 Intent
// [OUTPUT]: 提供 MainActivity：Compose 根界面与首页/编辑页/权限引导页切换，负责闹钟持久化、调度与系统设置跳转
// [POS]: app 模块的入口 Activity。一次性界面状态由 OneWakeStore 持有；所有文件持久化与 AlarmManager 登记通过 AppContainer 完成。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme

class MainActivity : ComponentActivity() {
    private var refreshTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val permissionCallbacks = PermissionCallbacks(
            openExactAlarm = ::openExactAlarmSettings,
            requestNotification = ::requestNotificationPermission,
            requestBluetooth = ::requestBluetoothPermission,
            openBattery = ::openBatteryOptimizationSettings,
        )
        setContent {
            OneWakeTheme {
                OneWakeRoot(
                    container = appContainer(),
                    refreshTick = refreshTick,
                    permissionCallbacks = permissionCallbacks,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++
    }

    @Deprecated("兼容旧版权限回调；Activity Result API 迁移在后续卡片处理")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshTick++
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
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_CODE_NOTIFICATIONS,
            )
        } else {
            openSettings {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
        }
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !isPermissionGranted(Manifest.permission.BLUETOOTH_CONNECT)
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                REQUEST_CODE_BLUETOOTH,
            )
        } else {
            openAppDetails()
        }
    }

    private fun openBatteryOptimizationSettings() {
        openSettings { Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }
    }

    private fun openAppDetails() {
        openSettings { Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()) }
    }

    private fun openSettings(intentFactory: () -> Intent) {
        try {
            startActivity(intentFactory())
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    private fun packageUri(): Uri = Uri.parse("package:$packageName")

    private fun isPermissionGranted(permission: String): Boolean = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val REQUEST_CODE_NOTIFICATIONS = 100
        private const val REQUEST_CODE_BLUETOOTH = 101
    }
}

private data class PermissionCallbacks(
    val openExactAlarm: () -> Unit,
    val requestNotification: () -> Unit,
    val requestBluetooth: () -> Unit,
    val openBattery: () -> Unit,
)

private sealed interface AppScreen {
    data object Home : AppScreen
    data class Edit(val alarm: Alarm?) : AppScreen
    data object Permissions : AppScreen
}

private class OneWakeStore(private val container: AppContainer, private val context: Context) {
    var screen by mutableStateOf<AppScreen>(AppScreen.Home)
    var alarms by mutableStateOf(emptyList<Alarm>())
    var storageError by mutableStateOf<String?>(null)

    fun loadAndReschedule() {
        try {
            val loaded = container.alarmRepository.loadAll()
            alarms = loaded
            storageError = null
            container.scheduler.scheduleAll(loaded)
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun toggleEnabled(alarm: Alarm, enabled: Boolean) {
        try {
            val updated = alarm.copy(enabled = enabled)
            container.alarmRepository.upsert(updated)
            container.scheduler.schedule(updated)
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
            container.eventLog.record("ALARM_DELETED", alarm.id)
            reload()
            screen = AppScreen.Home
        } catch (_: StorageException) {
            setStorageError()
        }
    }

    fun openNew() {
        screen = AppScreen.Edit(null)
    }

    fun openEdit(alarm: Alarm) {
        screen = AppScreen.Edit(alarm)
    }

    fun openPermissions() {
        screen = AppScreen.Permissions
    }

    fun backHome() {
        screen = AppScreen.Home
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

@Composable
private fun OneWakeRoot(
    container: AppContainer,
    refreshTick: Int,
    permissionCallbacks: PermissionCallbacks,
) {
    val context = LocalContext.current
    val store = remember { OneWakeStore(container, context) }
    val exactAlarmDegraded = remember(refreshTick) { container.scheduler.isExactAlarmDegraded() }
    LaunchedEffect(refreshTick) { store.loadAndReschedule() }

    when (val current = store.screen) {
        AppScreen.Home -> AlarmListScreen(
            alarms = store.alarms,
            exactAlarmDegraded = exactAlarmDegraded,
            storageError = store.storageError,
            actions = AlarmListActions(
                onToggleEnabled = store::toggleEnabled,
                onAdd = store::openNew,
                onEdit = store::openEdit,
                onOpenPermissions = store::openPermissions,
            ),
        )
        is AppScreen.Edit -> AlarmEditScreen(
            initialAlarm = current.alarm,
            onBack = store::backHome,
            onSave = store::save,
            onDelete = store::delete,
        )
        AppScreen.Permissions -> PermissionGuideScreen(
            items = buildPermissionItems(container, context, refreshTick),
            onBack = store::backHome,
            onAction = { index -> handlePermissionAction(index, permissionCallbacks) },
        )
    }
}

@Composable
private fun buildPermissionItems(
    container: AppContainer,
    context: Context,
    refreshTick: Int,
): List<PermissionGuideItem> {
    val actionLabel = stringResource(R.string.permission_open_settings)
    val exactGranted = remember(refreshTick) { container.scheduler.canScheduleExactAlarms() }
    val notificationGranted = remember(refreshTick) { isNotificationGranted(context) }
    val bluetoothGranted = remember(refreshTick) { isBluetoothGranted(context) }
    val batteryGranted = remember(refreshTick) { isIgnoringBatteryOptimizations(context) }
    return listOf(
        PermissionGuideItem(
            title = stringResource(R.string.permission_exact_title),
            description = stringResource(R.string.permission_exact_desc),
            granted = exactGranted,
            actionLabel = actionLabel,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_notification_title),
            description = stringResource(R.string.permission_notification_desc),
            granted = notificationGranted,
            actionLabel = actionLabel,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_bluetooth_title),
            description = stringResource(R.string.permission_bluetooth_desc),
            granted = bluetoothGranted,
            actionLabel = actionLabel,
        ),
        PermissionGuideItem(
            title = stringResource(R.string.permission_battery_title),
            description = stringResource(R.string.permission_battery_desc),
            granted = batteryGranted,
            actionLabel = actionLabel,
        ),
    )
}

private fun handlePermissionAction(index: Int, callbacks: PermissionCallbacks) {
    when (index) {
        PERMISSION_INDEX_EXACT -> callbacks.openExactAlarm()
        PERMISSION_INDEX_NOTIFICATION -> callbacks.requestNotification()
        PERMISSION_INDEX_BLUETOOTH -> callbacks.requestBluetooth()
        PERMISSION_INDEX_BATTERY -> callbacks.openBattery()
    }
}

private fun isNotificationGranted(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
    PackageManager.PERMISSION_GRANTED

private fun isBluetoothGranted(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
    PackageManager.PERMISSION_GRANTED

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java)
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

private const val PERMISSION_INDEX_EXACT = 0
private const val PERMISSION_INDEX_NOTIFICATION = 1
private const val PERMISSION_INDEX_BLUETOOTH = 2
private const val PERMISSION_INDEX_BATTERY = 3
