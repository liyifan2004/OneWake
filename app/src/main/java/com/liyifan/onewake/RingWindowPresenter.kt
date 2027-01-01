// [INPUT]: 依赖 androidx.activity.ComponentActivity、WindowCompat/WindowInsetsControllerCompat、android.graphics.drawable.ColorDrawable、android.os.Build、LightWakeBrightness 的 keepScreenOn/releaseKeepScreenOn 与 ui.RingingScreen 的 ringingBackdropColor
// [OUTPUT]: 提供 RingWindowPresenter：统一管理响铃与光唤醒页窗口的锁屏可见与点亮（O_MR1 前后）、沉浸式系统栏、响铃页常亮标志同步、亮色/深色窗口底色与常亮释放
// [POS]: app 模块的 RingActivity 窗口呈现执行器。只操作窗口标志与背景色，不持有会话状态；响铃页常亮、光唤醒亮度与转场无黑闪共用同一窗口真源。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liyifan.onewake.platform.keepScreenOn
import com.liyifan.onewake.platform.releaseKeepScreenOn
import com.liyifan.onewake.ui.ringingBackdropColor

class RingWindowPresenter(private val activity: ComponentActivity) {
    fun showOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            activity.window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    fun holdKeepScreenOn() {
        keepScreenOn(activity.window)
    }

    fun releaseKeepScreenOn() {
        releaseKeepScreenOn(activity.window)
    }

    fun syncRingingKeepScreenOn(ringing: Boolean, lightOrigin: Boolean) {
        if (ringing) {
            holdKeepScreenOn()
        } else if (!lightOrigin) {
            releaseKeepScreenOn()
        }
    }

    fun updateBackdrop(lightOrigin: Boolean, lightProgress: Float) {
        val backdrop = ringingBackdropColor(if (lightOrigin) lightProgress else null)
        activity.window.setBackgroundDrawable(ColorDrawable(backdrop.toArgb()))
    }
}
