package com.evertahumanics.sefine.core.data

import java.math.BigDecimal
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/**
 * Money columns are Postgres `numeric(18,2)`. Decoding them through `Double`
 * would silently lose cents, so they go through BigDecimal instead.
 *
 * PostgREST sends numerics unquoted (`12345.50`); reading `JsonPrimitive.content`
 * gives that literal text verbatim — no float round-trip. Quoted numbers work the
 * same way, so the serializer is safe either way.
 */
object BigDecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("BigDecimal", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: BigDecimal) {
        encoder.encodeString(value.toPlainString())
    }

    override fun deserialize(decoder: Decoder): BigDecimal {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("BigDecimal only decodes from JSON, got ${decoder::class.simpleName}")
        return BigDecimal(jsonDecoder.decodeJsonElement().jsonPrimitive.content)
    }
}
