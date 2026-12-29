// [INPUT]: 依赖 Compose animation.core/animation、runtime、foundation.interaction、androidx.compose.ui.graphics.graphicsLayer、android.provider.Settings 与 LocalContext
// [OUTPUT]: 提供 OneWakeMotion 时长/曲线常量（兜底呼吸 1.2s 周期、最小透明度 0.70 保证警告色对底 ≥3:1）、rememberReducedMotion、Modifier.oneWakePressScale、rememberFallbackBreathAlpha、OneWakePageDirection、OneWakePageTransition 与横幅进出过渡 bannerEnterTransition/bannerExitTransition
// [POS]: ui/theme 的动效基础。所有组件与页面转场从这里取时长与曲线；系统开启「减少动画」时全部即时切换（时长归零、无过渡）。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.theme

import android.content.ContentResolver
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

object OneWakeMotion {
    const val PAGE_TRANSITION_MILLIS = 300
    const val PRESS_MILLIS = 100
    const val TOGGLE_MILLIS = 150
    const val BANNER_MILLIS = 250
    const val RINGING_ENTER_MILLIS = 200
    const val HOLD_PROGRESS_MILLIS = 1000
    const val FALLBACK_BREATH_PERIOD_MILLIS = 1200
    const val FALLBACK_BREATH_HALF_MILLIS = FALLBACK_BREATH_PERIOD_MILLIS / 2
    const val PRESS_SCALE = 0.98f
    const val FALLBACK_BREATH_MIN_ALPHA = 0.70f

    val EmphasizedEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val StandardEasing: Easing = FastOutSlowInEasing
}

enum class OneWakePageDirection { FORWARD, REVERSE }

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReducedMotion(context.contentResolver) }
}

private fun isReducedMotion(resolver: ContentResolver): Boolean {
    val animatorScale = readScale(resolver, Settings.Global.ANIMATOR_DURATION_SCALE)
    val transitionScale = readScale(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE)
    return animatorScale == 0f || transitionScale == 0f
}

private fun readScale(resolver: ContentResolver, key: String): Float = try {
    Settings.Global.getFloat(resolver, key, DEFAULT_ANIMATION_SCALE)
} catch (_: SecurityException) {
    DEFAULT_ANIMATION_SCALE
}

@Composable
fun Modifier.oneWakePressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier {
    val reducedMotion = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) OneWakeMotion.PRESS_SCALE else 1f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else OneWakeMotion.PRESS_MILLIS,
            easing = OneWakeMotion.StandardEasing,
        ),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun rememberFallbackBreathAlpha(): Float {
    if (rememberReducedMotion()) {
        return 1f
    }
    val transition = rememberInfiniteTransition(label = "fallbackBreath")
    val alpha by transition.animateFloat(
        initialValue = OneWakeMotion.FALLBACK_BREATH_MIN_ALPHA,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = OneWakeMotion.FALLBACK_BREATH_HALF_MILLIS,
                easing = OneWakeMotion.StandardEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "fallbackBreathAlpha",
    )
    return alpha
}

@Composable
fun <S> OneWakePageTransition(
    targetState: S,
    modifier: Modifier = Modifier,
    directionFor: (initialState: S, targetState: S) -> OneWakePageDirection = { _, _ -> OneWakePageDirection.FORWARD },
    content: @Composable (S) -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (reducedMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                pageContentTransform(directionFor(initialState, targetState))
            }
        },
        label = "oneWakePageTransition",
    ) { state -> content(state) }
}

private fun pageContentTransform(direction: OneWakePageDirection): ContentTransform {
    val spec = tween<IntOffset>(
        durationMillis = OneWakeMotion.PAGE_TRANSITION_MILLIS,
        easing = OneWakeMotion.EmphasizedEasing,
    )
    val enter = when (direction) {
        OneWakePageDirection.FORWARD -> slideInHorizontally(animationSpec = spec) { fullWidth -> fullWidth / SLIDE_FRACTION_DIVISOR }
        OneWakePageDirection.REVERSE -> slideInHorizontally(animationSpec = spec) { fullWidth -> -fullWidth / SLIDE_FRACTION_DIVISOR }
    }
    val exit = when (direction) {
        OneWakePageDirection.FORWARD -> slideOutHorizontally(animationSpec = spec) { fullWidth -> -fullWidth / SLIDE_FRACTION_DIVISOR }
        OneWakePageDirection.REVERSE -> slideOutHorizontally(animationSpec = spec) { fullWidth -> fullWidth / SLIDE_FRACTION_DIVISOR }
    }
    return enter togetherWith exit
}

fun bannerEnterTransition(reducedMotion: Boolean): EnterTransition {
    if (reducedMotion) {
        return EnterTransition.None
    }
    val spec = tween<IntOffset>(
        durationMillis = OneWakeMotion.BANNER_MILLIS,
        easing = OneWakeMotion.EmphasizedEasing,
    )
    return slideInVertically(animationSpec = spec) { fullHeight -> fullHeight / SLIDE_FRACTION_DIVISOR } +
        fadeIn(animationSpec = tween(durationMillis = OneWakeMotion.BANNER_MILLIS, easing = OneWakeMotion.EmphasizedEasing))
}

fun bannerExitTransition(reducedMotion: Boolean): ExitTransition {
    if (reducedMotion) {
        return ExitTransition.None
    }
    val spec = tween<IntOffset>(
        durationMillis = OneWakeMotion.BANNER_MILLIS,
        easing = OneWakeMotion.EmphasizedEasing,
    )
    return slideOutVertically(animationSpec = spec) { fullHeight -> -fullHeight / SLIDE_FRACTION_DIVISOR } +
        fadeOut(animationSpec = tween(durationMillis = OneWakeMotion.BANNER_MILLIS, easing = OneWakeMotion.EmphasizedEasing))
}

private const val SLIDE_FRACTION_DIVISOR = 4
private const val DEFAULT_ANIMATION_SCALE = 1f
