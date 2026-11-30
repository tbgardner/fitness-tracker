@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.format
import kotlinx.datetime.toInstant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * When a workout was performed (DES-001 D-8): the user's local date-time together with their UTC offset,
 * written as ISO 8601, e.g. `2026-11-19T18:30:00+02:00`.
 *
 * - [localDate] is the derived calendar day (`2026-11-19`): the calendar groups by it.
 * - [instant] is the UTC instant: ordering and the future-date check (SPEC-001/BR-10) use it.
 */
@Serializable(with = PerformedAtSerializer::class)
data class PerformedAt(val dateTime: LocalDateTime, val offset: UtcOffset) {
    /** The derived local date of D-8: the date part of the local date-time, never of the UTC instant. */
    val localDate: LocalDate get() = dateTime.date

    /** The same moment in UTC. */
    val instant: Instant get() = dateTime.toInstant(offset)

    /** ISO 8601 date-time with offset, as in the API (`format: date-time`). */
    override fun toString(): String = DateTimeComponents.Formats.ISO_DATE_TIME_OFFSET.format { setDateTimeOffset(dateTime, offset) }

    companion object {
        /** Parses an ISO 8601 date-time with a UTC offset (`Z` or `±hh:mm`). Throws [IllegalArgumentException] otherwise. */
        fun parse(text: String): PerformedAt {
            val components = DateTimeComponents.Formats.ISO_DATE_TIME_OFFSET.parse(text)
            return PerformedAt(components.toLocalDateTime(), components.toUtcOffset())
        }

        /** Orders by the UTC instant (D-8), whatever the offsets. */
        val byInstant: Comparator<PerformedAt> = compareBy { it.instant }
    }
}

/** Serialises [PerformedAt] as its ISO 8601 string. */
object PerformedAtSerializer : KSerializer<PerformedAt> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.tbgardner.fitness.shared.model.PerformedAt", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: PerformedAt) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): PerformedAt = PerformedAt.parse(decoder.decodeString())
}

/** Serialises an [Instant] as an ISO 8601 date-time in UTC, e.g. `2026-11-19T16:30:00Z` (`format: date-time`). */
object InstantIso8601Serializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.tbgardner.fitness.shared.model.Instant", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}

/** Serialises a [LocalDate] as an ISO 8601 date, e.g. `2026-11-19` (`format: date`). */
object LocalDateIso8601Serializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.tbgardner.fitness.shared.model.LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
