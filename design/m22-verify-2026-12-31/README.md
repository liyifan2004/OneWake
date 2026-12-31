# M22 真机复验（2026-12-31，Android 15 模拟器 `onewake_verify`，端口 5562，M22 提交 e591c10 的 release 签名包）

| 项 | 结果 | 证据 |
|---|---|---|
| 兜底状态色以会话真源为准（进程重建） | 通过：兜底外放中 `am force-stop` 后重启，首页响铃卡仍显示「正在响铃 / 正在外放」警戒色，未退回安全色 | `23-after-process-restart.png` |
| 删除闹钟确认弹窗文案 | 通过：「删除这个闹钟？」+「删除后无法恢复」（句末无标点） | `12-dialog-delete-alarm.png` |
| 清空记录确认弹窗文案 | 通过：「清空事件记录？」+「清空后无法恢复」（句末无标点） | `10-dialog-clear-events.png` |
| 停用确认弹窗文案 | 未取到真机图：抓拍时设备停在系统页面；字符串 `ring_disarm_confirm_text`=「停用后以后不再响」与重录合成基线已核对 | 合成基线 `app/src/test/screenshots/dialog_disarm_alarm_dark.png` |
| 重置数据确认弹窗 | 未取到真机图：仅在存储损坏态出现，正常态不可达；字符串 `home_storage_reset_confirm_text`=「闹钟数据将被清空」与重录合成基线已核对 | 合成基线 `app/src/test/screenshots/dialog_reset_storage_dark.png` |

单测覆盖（`HomeRingingStateTest` 5/5）：广播未达、Activity 重建、进程重建、未知通道按保守告警。
本轮两张抓拍（响铃态、兜底态）因设备当时停在系统页面而无效，未作为证据归档。
