// [INPUT]: 依赖 java.time.DayOfWeek 与 kotlinx.serialization 的 KSerializer、ListSerializer、String.serializer
// [OUTPUT]: 提供 DayOfWeekSerializer 与 DayOfWeekSetSerializer，用于 Alarm.days 的 JSON 编解码
// [POS]: model 包的序列化适配层。Alarm 通过 DayOfWeekSetSerializer 持久化星期集合，值为 DayOfWeek 枚举名。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DayOfWeek

object DayOfWeekSerializer : KSerializer<DayOfWeek> {
    private val stringSerializer = String.serializer()

    override val descriptor: SerialDescriptor = stringSerializer.descriptor

    override fun serialize(encoder: Encoder, value: DayOfWeek) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): DayOfWeek {
        val name = decoder.decodeString()
        return DayOfWeek.entries.firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("未知的星期值：$name")
    }
}

object DayOfWeekSetSerializer : KSerializer<Set<DayOfWeek>> {
    private val listSerializer = ListSerializer(DayOfWeekSerializer)

    override val descriptor: SerialDescriptor = listSerializer.descriptor

    override fun serialize(encoder: Encoder, value: Set<DayOfWeek>) {
        listSerializer.serialize(encoder, value.sortedBy { it.value })
    }

    override fun deserialize(decoder: Decoder): Set<DayOfWeek> = listSerializer.deserialize(decoder).toSet()
}
