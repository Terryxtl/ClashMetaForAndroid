package com.github.kr328.clash.core.util

import android.os.Parcel
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.AbstractDecoder
import kotlinx.serialization.encoding.AbstractEncoder
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.modules.SerializersModule

@OptIn(ExperimentalSerializationApi::class)
object Parcelizer {
    // The wire format is sequential: no field tags, a size before each collection
    // and a presence byte before each nullable value.
    private class ParcelDecoder(private val parcel: Parcel) : AbstractDecoder() {
        override val serializersModule = SerializersModule {}

        override fun decodeSequentially() = true
        override fun decodeElementIndex(descriptor: SerialDescriptor) = decodeInt()
        override fun decodeCollectionSize(descriptor: SerialDescriptor) = decodeInt()
        override fun decodeNotNullMark() = decodeBoolean()
        override fun decodeBoolean() = decodeByte() != 0.toByte()
        override fun decodeByte() = parcel.readByte()
        override fun decodeChar() = decodeInt().toChar()
        override fun decodeShort() = decodeInt().toShort()
        override fun decodeInt() = parcel.readInt()
        override fun decodeLong() = parcel.readLong()
        override fun decodeDouble() = parcel.readDouble()
        override fun decodeFloat() = parcel.readFloat()
        override fun decodeEnum(enumDescriptor: SerialDescriptor) = decodeInt()
        override fun decodeString() = parcel.readString()!!
    }

    private class ParcelEncoder(private val parcel: Parcel) : AbstractEncoder() {
        override val serializersModule = SerializersModule {}

        override fun beginCollection(descriptor: SerialDescriptor, collectionSize: Int): CompositeEncoder {
            encodeInt(collectionSize)
            return this
        }

        override fun encodeNull() = encodeBoolean(false)
        override fun encodeNotNullMark() = encodeBoolean(true)
        override fun encodeBoolean(value: Boolean) = encodeByte(if (value) 1 else 0)
        override fun encodeByte(value: Byte) = parcel.writeByte(value)
        override fun encodeChar(value: Char) = encodeInt(value.code)
        override fun encodeShort(value: Short) = encodeInt(value.toInt())
        override fun encodeInt(value: Int) = parcel.writeInt(value)
        override fun encodeLong(value: Long) = parcel.writeLong(value)
        override fun encodeDouble(value: Double) = parcel.writeDouble(value)
        override fun encodeFloat(value: Float) = parcel.writeFloat(value)
        override fun encodeEnum(enumDescriptor: SerialDescriptor, index: Int) = encodeInt(index)
        override fun encodeString(value: String) = parcel.writeString(value)
    }

    fun <T> decodeFromParcel(deserializer: DeserializationStrategy<T>, parcel: Parcel): T {
        return deserializer.deserialize(ParcelDecoder(parcel))
    }

    fun <T> encodeToParcel(serializer: SerializationStrategy<T>, parcel: Parcel, value: T) {
        serializer.serialize(ParcelEncoder(parcel), value)
    }
}
