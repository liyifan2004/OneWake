// [INPUT]: 依赖 android.content.Context、android.provider.Settings、android.view.Window/WindowManager、core 规则 LightRamp 与 kotlin.math.abs
// [OUTPUT]: 提供 readCurrentScreenBrightness(context)、applyWindowBrightness(window, brightness)：Boolean、restoreWindowBrightness(window) 与 keepScreenOn(window)/releaseKeepScreenOn(window)；窗口亮度从当前系统亮度按 LightRamp.windowBrightness 渐升到 1.0，赋值失败如实返回 false
// [POS]: platform 包的光唤醒窗口亮度执行器。RingActivity 光唤醒页与 MainActivity（光唤醒后台进行时）共用；无需 WRITE_SETTINGS，只写窗口级 screenBrightness 并在结束时恢复 BRIGHTNESS_OVERRIDE_NONE；应用无法确认系统实际亮度的部分不声称已生效，只以窗口属性写入结果为准。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.provider.Settings
import android.view.Window
import android.view.WindowManager
import com.liyifan.onewake.core.rules.LightRamp
import kotlin.math.abs

private const val MAX_SCREEN_BRIGHTNESS = 255f
private const val DEFAULT_SCREEN_BRIGHTNESS = 0.5f
private const val BRIGHTNESS_EPSILON = 0.001f

/** 读取当前系统亮度（0..1）；设置读取失败时按 0.5 起算，不假设已经满亮。 */
fun readCurrentScreenBrightness(context: Context): Float = try {
    val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    (raw / MAX_SCREEN_BRIGHTNESS).coerceIn(0f, 1f)
} catch (_: Settings.SettingNotFoundException) {
    DEFAULT_SCREEN_BRIGHTNESS
} catch (_: SecurityException) {
    DEFAULT_SCREEN_BRIGHTNESS
}

/** 写入窗口级 screenBrightness 并回读属性确认；写入失败返回 false。 */
fun applyWindowBrightness(window: Window, brightness: Float): Boolean {
    val target = brightness.coerceIn(0f, 1f)
    return try {
        val attributes = window.attributes
        attributes.screenBrightness = target
        window.attributes = attributes
        val applied = window.attributes.screenBrightness
        applied != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE && abs(applied - target) < BRIGHTNESS_EPSILON
    } catch (_: RuntimeException) {
        false
    }
}

fun restoreWindowBrightness(window: Window) {
    try {
        val attributes = window.attributes
        if (attributes.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = attributes
        }
    } catch (_: RuntimeException) {
        // 窗口已销毁时无需恢复。
    }
}

fun keepScreenOn(window: Window) {
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

fun releaseKeepScreenOn(window: Window) {
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

fun windowBrightnessFor(baseBrightness: Float, progress: Float): Float = LightRamp.windowBrightness(baseBrightness, progress)
