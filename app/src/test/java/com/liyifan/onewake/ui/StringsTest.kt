// [INPUT]: 依赖 R.string 资源与 Robolectric 资源加载
// [OUTPUT]: 提供严格静音短文案、权限必需汇总与光唤醒/音量芯片短文案、M23 光唤醒进行中文案与回到闹钟/亮度失败提示短文案、编辑页新短文案（模式解释/分组/删除确认/重连耳机）、M19 备注占位与试跑单位/说明及事件术语短文案、光唤醒通知标题与光唤醒开始/结束/跳过事件标签、12 字上限（不计标点）与残留长文案压缩测试
// [POS]: ui 文案资源测试。验证严格静音写「永不外放」且不写「永不出声」，权限汇总写「必需权限已全部授予」与缺失项，音量芯片不带对勾，新增文案保持短句。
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
            R.string.permission_fullscreen_desc to "未授予时锁屏不弹窗",
            R.string.permission_bluetooth_desc to "识别耳机",
            R.string.permission_battery_desc to "允许后台运行，闹钟不被中断",
        )
        val shortTexts = expected.map { (resId, text) ->
            val actual = context.getString(resId)
            assertEquals(text, actual)
            actual
        }

        assertEquals("后台运行（电池优化）", context.getString(R.string.permission_battery_title))
        assertTrue(shortTexts.all { copyLength(it) <= MAX_SHORT_COPY_LENGTH })
    }

    @Test
    fun edit_short_copy_stays_within_twelve_characters() {
        assertEquals("永不用扬声器", context.getString(R.string.edit_mode_desc_strict))
        assertEquals("到点没确认就外放", context.getString(R.string.edit_mode_desc_fallback))
        assertEquals("自己设兜底和提醒", context.getString(R.string.edit_mode_desc_custom))
        val shortTexts = listOf(
            R.string.edit_time_tap_hint,
            R.string.edit_group_time_repeat,
            R.string.edit_group_wake,
            R.string.edit_group_safety,
            R.string.edit_group_reminder,
            R.string.edit_group_snooze,
            R.string.edit_group_danger,
            R.string.edit_delete_confirm_title,
            R.string.edit_delete_confirm_text,
            R.string.edit_delete_confirm_ok,
            R.string.edit_delete_confirm_cancel,
            R.string.edit_advanced_title,
        ).map { resId ->
            context.getString(resId, 10)
        }
        assertTrue(shortTexts.all { copyLength(it) <= MAX_SHORT_COPY_LENGTH })
    }

    @Test
    fun residual_long_copy_is_compressed() {
        assertEquals("未授精确闹钟 · 可能延迟", context.getString(R.string.home_exact_alarm_degraded))
        assertTrue(copyLength(context.getString(R.string.home_empty_title)) <= MAX_SHORT_COPY_LENGTH)
    }

    @Test
    fun m15c_trial_edit_and_banner_copy_stays_short() {
        val texts = listOf(
            R.string.edit_snooze_max,
            R.string.trial_prediction_headphone,
            R.string.trial_prediction_vibrate,
            R.string.trial_no_speaker_note,
            R.string.trial_simulating_title,
            R.string.trial_finished_title,
            R.string.events_clear,
            R.string.update_error_reason_network,
            R.string.update_error_reason_verify,
            R.string.update_error_reason_storage,
        ).map { context.getString(it) }

        assertFalse(texts.any { it.contains("（") || it.contains("(") })
        assertTrue(texts.all { copyLength(it) <= MAX_SHORT_COPY_LENGTH })
        assertEquals("贪睡次数上限", context.getString(R.string.edit_snooze_max))
        assertEquals("网络", context.getString(R.string.update_error_reason_network))
        assertEquals("校验", context.getString(R.string.update_error_reason_verify))
        assertEquals("存储", context.getString(R.string.update_error_reason_storage))
        assertEquals("外放兜底", eventTypeLabel("DEADLINE_ESCALATED"))
    }

    @Test
    fun m19_remark_trial_and_event_copy_stays_within_twelve_characters() {
        assertEquals("该起床了", context.getString(R.string.edit_label_placeholder))
        assertEquals(context.getString(R.string.ring_label_default), context.getString(R.string.edit_label_placeholder))
        assertEquals("10 秒", context.getString(R.string.trial_countdown_seconds, 10))
        assertEquals("10 秒后自动开始", context.getString(R.string.trial_countdown_auto_start))
        assertEquals("结束后自动停止", context.getString(R.string.trial_countdown_auto_stop))
        val texts = listOf(
            context.getString(R.string.edit_label_placeholder),
            context.getString(R.string.trial_countdown_seconds, 10),
            context.getString(R.string.trial_countdown_auto_start),
            context.getString(R.string.trial_countdown_auto_stop),
            context.getString(R.string.edit_strict_silent_note),
            context.getString(R.string.light_wake_notification_title),
            eventTypeLabel("SPEAKER_ROUTE_REJECTED"),
            eventTypeLabel("ARMED"),
            eventTypeLabel("TRIAL_ARMED"),
            eventTypeLabel("LIGHT_WAKE_STARTED"),
            eventTypeLabel("LIGHT_WAKE_ENDED"),
            eventTypeLabel("LIGHT_WAKE_SKIPPED"),
        )
        assertTrue(texts.all { copyLength(it) <= MAX_SHORT_COPY_LENGTH })
        assertEquals("外放失败", eventTypeLabel("SPEAKER_ROUTE_REJECTED"))
        assertEquals("闹钟已设定", eventTypeLabel("ARMED"))
        assertEquals("试跑开始", eventTypeLabel("TRIAL_ARMED"))
        assertEquals("独醒 · 光唤醒", context.getString(R.string.light_wake_notification_title))
        assertEquals("光唤醒开始", eventTypeLabel("LIGHT_WAKE_STARTED"))
        assertEquals("光唤醒结束", eventTypeLabel("LIGHT_WAKE_ENDED"))
        assertEquals("跳过光唤醒", eventTypeLabel("LIGHT_WAKE_SKIPPED"))
    }

    @Test
    fun m18_status_permission_and_linkage_copy_matches_spec_and_stays_short() {
        val volume = context.getString(R.string.status_chip_volume, 80)
        assertEquals("音量 80%", volume)
        assertFalse(volume.contains("✓"))
        assertEquals("光唤醒 · 屏幕需朝上", context.getString(R.string.status_chip_light_wake))
        assertEquals("必需权限已全部授予", context.getString(R.string.permission_summary_all_granted))
        assertEquals("重连耳机时自动切回", context.getString(R.string.edit_auto_resume))
        assertEquals("严格静音下不生效", context.getString(R.string.edit_strict_silent_note))
        assertEquals("读取失败，已隔离损坏文件", context.getString(R.string.home_storage_error))
        assertEquals("读取失败回退内置音", context.getString(R.string.edit_ringtone_hint))
        val newTexts = listOf(
            context.getString(R.string.status_chip_volume, 80),
            context.getString(R.string.status_chip_light_wake),
            context.getString(R.string.permission_summary_all_granted),
            context.getString(R.string.edit_auto_resume),
            context.getString(R.string.edit_strict_silent_note),
            context.getString(R.string.permission_summary_missing, 3),
            context.getString(R.string.home_storage_error),
            context.getString(R.string.edit_ringtone_hint),
        )
        assertTrue(newTexts.all { copyLength(it) <= MAX_SHORT_COPY_LENGTH })
    }

    @Test
    fun destructive_confirm_texts_share_no_terminal_punctuation_rule() {
        val expected = mapOf(
            R.string.edit_delete_confirm_text to "删除后无法恢复",
            R.string.ring_disarm_confirm_text to "停用后以后不再响",
            R.string.events_clear_confirm_text to "清空后无法恢复",
            R.string.home_storage_reset_confirm_text to "闹钟数据将被清空",
        )
        expected.forEach { (resId, text) ->
            val actual = context.getString(resId)
            assertEquals(text, actual)
            assertFalse("确认弹窗后果说明句末不得带标点：$actual", actual.last() in "。.!！?？")
        }
        listOf(
            R.string.edit_delete_confirm_title,
            R.string.ring_disarm_confirm_title,
            R.string.events_clear_confirm_title,
            R.string.home_storage_reset_confirm_title,
        ).forEach { resId ->
            assertTrue(context.getString(resId).endsWith("？"))
        }
    }

    @Test
    fun m23_light_wake_active_and_entry_copy_stays_within_twelve_characters() {
        assertEquals("光唤醒中 · 还有 10 分钟响铃", context.getString(R.string.light_wake_active_remaining, 10))
        assertEquals("光唤醒中 · 即将响铃", context.getString(R.string.light_wake_active_imminent))
        assertEquals("回到闹钟", context.getString(R.string.light_wake_back_to_alarm))
        assertEquals("回到光唤醒", context.getString(R.string.light_wake_open))
        assertEquals("未能调高屏幕亮度", context.getString(R.string.light_wake_brightness_failed))
        val texts = listOf(
            context.getString(R.string.light_wake_active_remaining, 10),
            context.getString(R.string.light_wake_active_remaining, 5),
            context.getString(R.string.light_wake_active_imminent),
            context.getString(R.string.light_wake_back_to_alarm),
            context.getString(R.string.light_wake_open),
            context.getString(R.string.light_wake_stop),
            context.getString(R.string.light_wake_brightness_failed),
        )
        assertTrue(texts.all { copyLength(it) <= MAX_SHORT_COPY_LENGTH })
    }

    private fun copyLength(text: String): Int = text.count { it.isLetterOrDigit() }

    private companion object {
        const val MAX_SHORT_COPY_LENGTH = 12
    }
}
