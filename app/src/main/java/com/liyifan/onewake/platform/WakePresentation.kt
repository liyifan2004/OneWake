// [INPUT]: 依赖 android.app.Activity/KeyguardManager、java.util.Collections/WeakHashMap
// [OUTPUT]: 提供 WakePresentationMode（FOREGROUND_DIRECT / BACKGROUND_FULL_SCREEN）、WakePresentationPolicy.decide(appInForeground, keyguardLocked)、AppForegroundTracker（Activity 恢复/暂停计数判断可见）与 Context.isKeyguardLocked()
// [POS]: platform 包的唤醒呈现决策。前台解锁直接 startActivity 并静默通知；后台或锁屏走 full-screen intent 与完整通知；服务、光唤醒触发入口共用同一判定。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import java.util.Collections
import java.util.WeakHashMap

enum class WakePresentationMode {
    FOREGROUND_DIRECT,
    BACKGROUND_FULL_SCREEN,
}

object WakePresentationPolicy {
    fun decide(appInForeground: Boolean, keyguardLocked: Boolean): WakePresentationMode = if (appInForeground && !keyguardLocked) {
        WakePresentationMode.FOREGROUND_DIRECT
    } else {
        WakePresentationMode.BACKGROUND_FULL_SCREEN
    }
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
