// [INPUT]: 依赖 ModeLinkedControl 判定函数、Mode、Compose UI Test 与 OneWakeTheme
// [OUTPUT]: 提供模式联动测试：严格静音时兜底分钟与自动音量置灰、重连耳机自动切回保持可用，兜底唤醒与自定义全部可用；严格静音提示文案出现
// [POS]: ui 的模式联动契约测试。只验证判定函数与组件禁用能力；编辑页接线由 M19BehaviorTest 与 M19MeasurementsTest 覆盖。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.components.OneWakeSlider
import com.liyifan.onewake.ui.components.OneWakeSwitch
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class ModeLinkageTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun strict_silent_disables_deadline_and_auto_volume_keeps_auto_resume() {
        assertFalse(isControlEnabled(ModeLinkedControl.DEADLINE_MINUTES, Mode.STRICT_SILENT))
        assertFalse(isControlEnabled(ModeLinkedControl.AUTO_VOLUME, Mode.STRICT_SILENT))
        assertTrue(isControlEnabled(ModeLinkedControl.AUTO_RESUME, Mode.STRICT_SILENT))
        assertTrue(showsStrictSilentNote(Mode.STRICT_SILENT))
    }

    @Test
    fun fallback_and_custom_keep_all_controls_enabled() {
        listOf(Mode.FALLBACK, Mode.CUSTOM).forEach { mode ->
            assertTrue(isControlEnabled(ModeLinkedControl.DEADLINE_MINUTES, mode))
            assertTrue(isControlEnabled(ModeLinkedControl.AUTO_VOLUME, mode))
            assertTrue(isControlEnabled(ModeLinkedControl.AUTO_RESUME, mode))
            assertFalse(showsStrictSilentNote(mode))
        }
    }

    @Test
    fun strict_silent_components_show_disabled_state_and_note() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val note = context.getString(R.string.edit_strict_silent_note)
        composeRule.setContent {
            OneWakeTheme {
                Column {
                    OneWakeSwitch(
                        checked = false,
                        onCheckedChange = {},
                        enabled = isControlEnabled(ModeLinkedControl.AUTO_VOLUME, Mode.STRICT_SILENT),
                        modifier = androidx.compose.ui.Modifier,
                    )
                    OneWakeSwitch(
                        checked = true,
                        onCheckedChange = {},
                        enabled = isControlEnabled(ModeLinkedControl.AUTO_RESUME, Mode.STRICT_SILENT),
                    )
                    OneWakeSlider(
                        title = "兜底分钟",
                        valueText = "10 分钟",
                        value = 10f,
                        valueRange = 0f..30f,
                        onValueChange = {},
                        enabled = isControlEnabled(ModeLinkedControl.DEADLINE_MINUTES, Mode.STRICT_SILENT),
                        contentDescription = "兜底分钟",
                    )
                    if (showsStrictSilentNote(Mode.STRICT_SILENT)) {
                        Text(text = note)
                    }
                }
            }
        }

        composeRule.onNodeWithText(note).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("兜底分钟").assertIsNotEnabled()
    }
}
