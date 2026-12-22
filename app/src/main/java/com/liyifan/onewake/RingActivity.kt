// [INPUT]: 依赖 Compose 运行时、OneWakeTheme、RingingScreen、AlarmIntents、appContainer()、AlarmRepository 与 StorageException
// [OUTPUT]: 提供 RingActivity：锁屏可见的响铃 Activity，显示时间、通道提示（耳机时带设备名）与长按 1 秒确认按钮
// [POS]: app 模块的响铃页宿主。由全屏通知拉起；监听服务广播更新通道并按当前路由取耳机设备名；长按确认后向 AlarmRingingService 发送 Confirm 并结束。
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmRingingService
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme

class RingActivity : ComponentActivity() {
    private var alarmId: String = ""
    private var alarm by mutableStateOf<Alarm?>(null)
    private var channel by mutableStateOf(OutputChannel.NONE)
    private var headphoneDeviceName by mutableStateOf<String?>(null)

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) != alarmId) {
                return
            }
            channel = parseChannel(intent.getStringExtra(AlarmIntents.EXTRA_CHANNEL))
            refreshHeadphoneDeviceName()
            val ringing = intent.getBooleanExtra(AlarmIntents.EXTRA_RINGING, true)
            if (!ringing && !isFinishing) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOnLockScreen()
        applyIntent(intent)
        alarm = loadAlarm(alarmId)
        refreshHeadphoneDeviceName()
        ContextCompat.registerReceiver(
            this,
            stateReceiver,
            IntentFilter(AlarmIntents.ACTION_RING_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = alarm,
                    channel = channel,
                    onConfirmed = ::confirmAlarm,
                    onDisarm = ::disarmAlarm,
                    headphoneDeviceName = headphoneDeviceName,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntent(intent)
        alarm = loadAlarm(alarmId)
        refreshHeadphoneDeviceName()
    }

    override fun onDestroy() {
        unregisterReceiver(stateReceiver)
        super.onDestroy()
    }

    private fun applyIntent(intent: Intent?) {
        alarmId = intent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID).orEmpty()
        channel = parseChannel(intent?.getStringExtra(AlarmIntents.EXTRA_CHANNEL))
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
}
