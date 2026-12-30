// [INPUT]: 依赖 android.app.Activity/KeyguardManager、android.os.PowerManager、android.content.Context/Intent、java.util.Collections/WeakHashMap
// [OUTPUT]: 提供 WakePresentationMode（FOREGROUND_DIRECT / BACKGROUND_DIRECT_FALLBACK / BACKGROUND_FULL_SCREEN）、WakePresentationPolicy.decide(appInForeground, screenInteractive, keyguardLocked) 与 usesSilentNotification / attemptsDirectLaunch / attemptsBackgroundDirectLaunch、AppForegroundTracker（Activity 恢复/暂停计数判断可见）、Context.isKeyguardLocked()、Context.isScreenInteractive() 与 Context.startActivityBestEffort()
// [POS]: platform 包的唤醒呈现决策。前台点亮直接 startActivity 并静默通知；后台点亮 best-effort 直拉并保留 heads-up 兜底；熄屏或锁屏一律走 full-screen intent 与完整通知；服务、光唤醒触发入口共用同一判定。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import java.util.Collections
import java.util.WeakHashMap

enum class WakePresentationMode {
    FOREGROUND_DIRECT,
    BACKGROUND_DIRECT_FALLBACK,
    BACKGROUND_FULL_SCREEN,
}

object WakePresentationPolicy {
    fun decide(
        appInForeground: Boolean,
        screenInteractive: Boolean,
        keyguardLocked: Boolean,
    ): WakePresentationMode = when {
        !screenInteractive || keyguardLocked -> WakePresentationMode.BACKGROUND_FULL_SCREEN
        appInForeground -> WakePresentationMode.FOREGROUND_DIRECT
        else -> WakePresentationMode.BACKGROUND_DIRECT_FALLBACK
    }

    fun usesSilentNotification(mode: WakePresentationMode): Boolean = mode == WakePresentationMode.FOREGROUND_DIRECT

    fun attemptsDirectLaunch(mode: WakePresentationMode): Boolean = mode != WakePresentationMode.BACKGROUND_FULL_SCREEN

    fun attemptsBackgroundDirectLaunch(mode: WakePresentationMode): Boolean = mode == WakePresentationMode.BACKGROUND_DIRECT_FALLBACK
}

class AppForegroundTracker {
    private val resumedActivities: MutableSet<Activity> =
        Collections.newSetFromMap(WeakHashMap<Activity, Boolean>())

    @Synchronized
    fun onActivityResumed(activity: Activity) {
        resumedActivities.add(activity)
    }

    @Synchronized
    fun onActivityPaused(activity: Activity) {
        resumedActivities.remove(activity)
    }

    @Synchronized
    fun isAppInForeground(): Boolean = resumedActivities.any { activity ->
        !activity.isFinishing && !activity.isDestroyed
    }
}

fun Context.isKeyguardLocked(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

fun Context.isScreenInteractive(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive ?: true

fun Context.startActivityBestEffort(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: RuntimeException) {
    false
}
