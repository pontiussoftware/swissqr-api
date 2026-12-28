package ch.pontius.swissqr.api.utilities.serializers

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.math.BigDecimal

/**
 * A [KSerializer] for [BigDecimal] objects.
 *
 * @author Ralph Gasser
 * @version 1.0.0
 */
object BigDecimalSerializer: KSerializer<BigDecimal> {
    /** Maximum number of characters of a number that is parsed; parsing a very long number is expensive. */
    const val MAX_LENGTH = 32

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("bigDecimal", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        encoder.encodeString(value.toPlainString())
    }
    override fun deserialize(decoder: Decoder): BigDecimal {
        val value = decoder.decodeString()
        require(value.length <= MAX_LENGTH) { "Number is too long; it may consist of at most $MAX_LENGTH characters." }
        return value.toBigDecimal()
    }
}