module: core/
level: L2
parent: ../CLAUDE.md

members:
  build.gradle.kts: 纯 Kotlin JVM 模块构建，依赖 kotlinx.serialization 与 JUnit，无任何 Android 依赖
  src/main/kotlin/com/liyifan/onewake/core/model/Alarm.kt: 数据模型 Alarm（含 bluetoothDevicesAreSpeakers、光唤醒开关与提前量、贪睡分钟与上限、断连提醒间隔重复开关与分钟、自定义铃声 URI）与 Mode/OutputChannel/RouteState/ConfirmMethod 枚举，含 effectiveDeadlineMinutes 模式解析、effectiveLightWakeLeadMinutes 与参数校验
  src/main/kotlin/com/liyifan/onewake/core/model/DayOfWeekSerializers.kt: java.time.DayOfWeek 与 Set<DayOfWeek> 的 JSON 序列化适配
  src/main/kotlin/com/liyifan/onewake/core/engine/Engine.kt: 唤醒引擎纯函数 reducer（reduce），处理 Arm/Disarm/RouteChanged/Start/Deadline/Confirm/Snooze 与断连提醒事件，落地 R9 兜底阶段耳机重连切回耳机、再断开回外放，产出 EngineEffect（含 ScheduleSnooze）
  src/main/kotlin/com/liyifan/onewake/core/engine/SessionRecovery.kt: R12 会话恢复与时效纯规则，canEscalateAtDeadline、restoreRingingState（可指定恢复通道与兜底阶段）、expiryReason/isExpired（兜底截止 + 5 分钟宽限、无兜底 60 分钟、缺失/停用立即过期）与事件/原因常量
  src/main/kotlin/com/liyifan/onewake/core/rules/ConfirmPolicy.kt: R6 确认门槛纯规则（长按 1000ms）
  src/main/kotlin/com/liyifan/onewake/core/rules/DisconnectAlertPolicy.kt: R4 同一提醒窗口去重纯判定（isSuppressed 与 nextAllowedAlertMillis，支持每 N 分钟重复到点重置）
  src/main/kotlin/com/liyifan/onewake/core/rules/VolumePolicy.kt: R5 安全音量纯规则（低于 60% 且开关开启时提升到 60%）
  src/main/kotlin/com/liyifan/onewake/core/rules/LightRamp.kt: 光唤醒亮度进度纯曲线（前 3 秒升到 8%，之后二次缓入到 100%，端点截断与 L=0）、remainingMinutes 剩余分钟向上取整、windowBrightness 从当前亮度渐升到 1.0，以及宽限期终点 ringTimeoutAtMillis/isRingTimedOut（默认宽限 60 秒）
  src/main/kotlin/com/liyifan/onewake/core/rules/SnoozePolicy.kt: 贪睡纯规则（顺延 N 分钟、按闹钟模式重算 T_deadline、上限 0 与达到上限禁止、严格静音无 deadline）
  src/main/kotlin/com/liyifan/onewake/core/schedule/AlarmSchedule.kt: 下一次触发时间、T_deadline、光唤醒触发时刻与断连提醒窗口的纯时间计算（支持指定 ZoneId）
  src/main/kotlin/com/liyifan/onewake/core/storage/Clock.kt: 时钟接口 Clock 与 SystemClock 默认实现
  src/main/kotlin/com/liyifan/onewake/core/storage/AlarmRepository.kt: 闹钟仓库接口（含 reset）与 StorageException
  src/main/kotlin/com/liyifan/onewake/core/storage/AtomicTextFile.kt: 带唯一临时后缀的共享原子文本写入帮手
  src/main/kotlin/com/liyifan/onewake/core/storage/JsonAlarmRepository.kt: JSON 文件闹钟仓库，读改写互斥串行；保存前保留 alarms.json.bak；损坏时隔离为 alarms.json.corrupt-<时间戳> 并从备份恢复或抛 StorageException
  src/main/kotlin/com/liyifan/onewake/core/storage/WakeSessionStore.kt: JSON 文件会话存储，按 alarmId 互斥串行持久化多条 R12 响铃会话（alarmId、T_start、首次外放时间戳 speakerStartedAtMillis 与当前输出通道 activeChannel，按开始时间排序，兼容旧版单会话 ringing 字段迁移）、R4 断连已提醒时间戳与贪睡顺延记录（nextStartMillis、count）
  src/main/kotlin/com/liyifan/onewake/core/storage/LightWakeSessionStore.kt: 光唤醒后台会话独立 JSON 文件存储，持久化 LightWakeSession（alarmId、lightStartMillis、lightTotalMillis），按闹钟清除与损坏回退
  src/main/kotlin/com/liyifan/onewake/core/storage/EventLog.kt: JSON Lines 事件记录，互斥串行写入、超过 200 行保留最新 200 条，clear 清空记录
  src/test/kotlin/com/liyifan/onewake/core/engine/WakeEngineTest.kt: R1/R2/R3/R6/R7/R8/R9 规则测试（含兜底重连切回耳机与再断开回外放、关闭自动重连仍生效与 R1 唯一终止反例）
  src/test/kotlin/com/liyifan/onewake/core/engine/SessionRecoveryTest.kt: R12 Deadline 恢复、不可升级模式、会话时效边界（兜底宽限/无兜底上限/缺失与停用）与恢复通道测试
  src/test/kotlin/com/liyifan/onewake/core/engine/DisconnectAlertTest.kt: R4 与 E9 断连提醒测试
  src/test/kotlin/com/liyifan/onewake/core/engine/EdgeCasesTest.kt: E1/E2/E3/E10/E11/E13/E14 与 R15 边界测试（E13 覆盖兜底重连切回耳机与再断开回外放，E2 与 E3 各自独立场景）
  src/test/kotlin/com/liyifan/onewake/core/rules/DisconnectAlertPolicyTest.kt: R4 去重窗口判定与断连提醒间隔重复（1–15 分钟、默认 5）测试
  src/test/kotlin/com/liyifan/onewake/core/rules/VolumePolicyTest.kt: R5 测试
  src/test/kotlin/com/liyifan/onewake/core/rules/LightRampTest.kt: 光唤醒曲线端点、3 秒 8%、单调性、超界与 L=0、剩余分钟向上取整、窗口亮度渐升与宽限期超时边界测试
  src/test/kotlin/com/liyifan/onewake/core/rules/SnoozePolicyTest.kt: 贪睡顺延、deadline 重算、上限、下限、严格静音、兜底取消与断连窗口重算测试
  src/test/kotlin/com/liyifan/onewake/core/model/AlarmTest.kt: 模式与兜底分钟解析、光唤醒、贪睡、断连重复与自定义铃声参数测试
  src/test/kotlin/com/liyifan/onewake/core/schedule/AlarmScheduleTest.kt: 下一次触发、兜底时刻、光唤醒触发时刻、断连窗口与 DST/跨时区计算测试
  src/test/kotlin/com/liyifan/onewake/core/storage/JsonAlarmRepositoryTest.kt: 仓库读写、损坏隔离/备份恢复/重置、并发 upsert 与损坏文件测试
  src/test/kotlin/com/liyifan/onewake/core/storage/WakeSessionStoreTest.kt: 单条/多条并发会话按 alarmId 独立增删与排序、旧版 ringing 字段迁移、通道与首次外放时间戳、断连标记与贪睡记录持久化、清空与损坏回退测试
  src/test/kotlin/com/liyifan/onewake/core/storage/LightWakeSessionStoreTest.kt: 光唤醒会话跨实例持久化、按闹钟清除、损坏回退与临时文件清理测试
  src/test/kotlin/com/liyifan/onewake/core/storage/EventLogTest.kt: 事件记录、轮转、并发追加与 clear 清空测试
  src/test/kotlin/com/liyifan/onewake/core/testutil/TestAlarms.kt: 测试夹具 alarm() 与效果辅助函数

protocol: 变更时更新此头部，然后检查 CLAUDE.md
