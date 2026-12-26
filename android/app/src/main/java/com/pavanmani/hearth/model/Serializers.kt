package com.pavanmani.hearth.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

// How dates and times look in a backup file: as text, such as "2026-12-25" or "18:30".

abstract class TextSerializer<T>(name: String, private val parse: (String) -> T) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor("text.$name", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): T = parse(decoder.decodeString())
}

object InstantSerializer : TextSerializer<Instant>("Instant", Instant::parse)
object LocalDateSerializer : TextSerializer<LocalDate>("LocalDate", LocalDate::parse)
object LocalTimeSerializer : TextSerializer<LocalTime>("LocalTime", LocalTime::parse)
