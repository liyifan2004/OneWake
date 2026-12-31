# 自动更新真实链路复验（2026-12-31，Android 15 模拟器 `onewake_verify`，端口 5562）

起点：全新安装官方 v0.4.0（9,418,241 字节，sha256 `720959c5…ee03aa`，与 GitHub Release 摘要一致），不预置任何权限与数据。

| 步骤 | 结果 | 证据 |
|---|---|---|
| 首次启动自动检查更新 | 通过：直接弹出「新版本 0.5.0 已就绪 / 安装前会再次校验安装包」 | `01-v040-first.png` |
| 未知来源安装权限引导 | 通过：点「去开启安装权限」跳到系统「Install unknown apps」，开启后返回即续装 | `02-install-permission-page.png` |
| 返回续装 | 通过：返回后直接出现系统安装确认「Do you want to update this app?」 | `03-after-permission.png` |
| 安装前先建闹钟（验证数据保留） | 更新前建了 07:30 闹钟 | `04-alarm-created.png` |
| 安装并核对版本 | 通过：安装完成，`dumpsys package` 显示 versionCode=5、versionName=0.5.0 | — |
| 数据保留与新版界面 | 通过：07:30 闹钟仍在；界面已是新版（音量读数无对勾、卡片第三行为「仅一次 · 兜底唤醒」） | `05-after-update-home.png` |

结论：v0.4.0 → v0.5.0 的自动更新链路（GitHub Releases 检查、下载、校验、未知来源引导、返回续装、安装、数据保留）在真机模拟器上端到端可用。
