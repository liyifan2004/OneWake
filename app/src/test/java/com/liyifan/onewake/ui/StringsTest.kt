// [INPUT]: 依赖 R.string 资源与 Robolectric 资源加载
// [OUTPUT]: 提供严格静音短文案与权限短说明测试
// [POS]: ui 文案资源测试。验证严格静音写「永不外放」且不写「永不出声」，权限说明保持一行短句。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class StringsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun strict_silent_copy_uses_short_never_external_wording() {
        val rule = context.getString(R.string.alarm_rule_strict)

        assertEquals("永不外放", rule)
        assertFalse(rule.contains("永不出声"))
        assertFalse(rule.contains("扬声器"))
    }

    @Test
    fun permission_descriptions_are_one_line_short_copy() {
        val expected = mapOf(
            R.string.permission_exact_desc to "准点响铃",
            R.string.permission_notification_desc to "响铃与提醒",
            R.string.permission_fullscreen_desc to "锁屏弹窗",
            R.string.permission_bluetooth_desc to "识别耳机",
            R.string.permission_battery_desc to "不被系统杀掉",
        )
        val shortTexts = expected.map { (resId, text) ->
            val actual = context.getString(resId)
            assertEquals(text, actual)
            actual
        }

        assertTrue(context.getString(R.string.permission_battery_title) == "后台运行")
        assertTrue(shortTexts.all { it.length <= MAX_SHORT_COPY_LENGTH })
    }

    @Test
    fun strict_silent_output_copy_never_claims_no_sound() {
        val strictChip = context.getString(R.string.alarm_rule_strict)
        val noFallback = context.getString(R.string.alarm_rule_no_fallback)

        assertFalse(strictChip.contains("永不出声"))
        assertEquals("无兜底", noFallback)
    }

    private companion object {
        const val MAX_SHORT_COPY_LENGTH = 12
    }
}
