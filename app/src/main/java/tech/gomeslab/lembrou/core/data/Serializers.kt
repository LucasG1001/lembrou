package tech.gomeslab.lembrou.core.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Datas em texto ISO, tanto na repetição gravada no banco quanto no backup. */
abstract class IsoSerializer<T : Any>(name: String, private val parse: (String) -> T) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): T {
        val text = decoder.decodeString()
        return try {
            parse(text)
        } catch (error: DateTimeException) {
            throw SerializationException("Data ou hora inválida: $text", error)
        }
    }
}

object LocalDateSerializer : IsoSerializer<LocalDate>("LocalDate", LocalDate::parse)
object LocalDateTimeSerializer : IsoSerializer<LocalDateTime>("LocalDateTime", LocalDateTime::parse)
object LocalTimeSerializer : IsoSerializer<LocalTime>("LocalTime", LocalTime::parse)
