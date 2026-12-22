// [INPUT]: 依赖 android.os.Build/Vibrator/VibratorManager/VibrationEffect
// [OUTPUT]: 提供 Vibrations.vibrateOnce(context) 一次性震动与 alarmVibrator(context) 取震动器
// [POS]: platform 包的震动封装。断连提醒与服务共用；只震动，不发声。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Vibrations {
    private const val ONCE_DURATION_MILLIS = 500L
    private const val ONCE_AMPLITUDE = 255

    fun vibrateOnce(context: Context) {
        val vibrator = alarmVibrator(context) ?: return
        if (!vibrator.hasVibrator()) {
            return
        }
        vibrator.vibrate(VibrationEffect.createOneShot(ONCE_DURATION_MILLIS, ONCE_AMPLITUDE))
    }

    fun alarmVibrator(context: Context): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }
}
