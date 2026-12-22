// [INPUT]: 依赖 R.string 资源与 Robolectric 资源加载
// [OUTPUT]: 提供评审 15 的严格静音文案一致性与通知权限降级后果文案测试
// [POS]: ui 文案资源测试。验证耳机路径不再出现自相矛盾的「永不出声」。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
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
    fun strict_silent_headphone_copy_never_claims_no_sound() {
        val homeRule = context.getString(R.string.home_alarm_rule_strict)
        val statusStrict = context.getString(R.string.status_ring_headphone_strict)

        assertTrue(homeRule.contains("永不外放扬声器"))
        assertFalse(homeRule.contains("永不出声"))
        assertTrue(statusStrict.contains("永不外放扬声器"))
        assertFalse(statusStrict.contains("永不出声"))
    }

    @Test
    fun notification_permission_copy_states_direct_ring_page_fallback() {
        val description = context.getString(R.string.permission_notification_desc)

        assertTrue(description.contains("响铃页"))
    }
}
