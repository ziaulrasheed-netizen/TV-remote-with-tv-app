package com.example.tvremote.net

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Minimal protobuf wire-format writer: only what the TV remote messages need. */
class PbWriter {
    private val out = ByteArrayOutputStream()

    fun int(field: Int, value: Int): PbWriter {
        tag(field, 0)
        varint(value.toLong()) // negative int32 is sign-extended to 64 bits, as protobuf requires
        return this
    }

    fun string(field: Int, value: String): PbWriter = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun bytes(field: Int, value: ByteArray): PbWriter {
        tag(field, 2)
        varint(value.size.toLong())
        out.write(value)
        return this
    }

    fun message(field: Int, value: ByteArray): PbWriter = bytes(field, value)

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun tag(field: Int, wireType: Int) = varint(((field shl 3) or wireType).toLong())

    private fun varint(value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }

    companion object {
        /** Length-delimited frame, as used by the Android TV remote protocol. */
        fun frame(payload: ByteArray): ByteArray {
            val header = ByteArrayOutputStream()
            var len = payload.size.toLong()
            while (true) {
                if (len and 0x7FL.inv() == 0L) {
                    header.write(len.toInt())
                    break
                }
                header.write(((len and 0x7F) or 0x80).toInt())
                len = len ushr 7
            }
            return header.toByteArray() + payload
        }
    }
}

/** Parsed top-level fields of a protobuf message. */
class PbMessage(val fields: Map<Int, List<Any>>) {
    fun has(field: Int) = fields.containsKey(field)

    fun int(field: Int): Long? = fields[field]?.firstOrNull() as? Long

    fun bytes(field: Int): ByteArray? = fields[field]?.firstOrNull() as? ByteArray

    companion object {
        fun parse(data: ByteArray): PbMessage {
            val result = LinkedHashMap<Int, MutableList<Any>>()
            var pos = 0
            fun readVarint(): Long {
                var shift = 0
                var result = 0L
                while (true) {
                    val b = data[pos++].toInt() and 0xFF
                    result = result or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) return result
                    shift += 7
                }
            }
            while (pos < data.size) {
                val tag = readVarint()
                val field = (tag ushr 3).toInt()
                when ((tag and 7).toInt()) {
                    0 -> result.getOrPut(field) { mutableListOf() }.add(readVarint())
                    2 -> {
                        val len = readVarint().toInt()
                        result.getOrPut(field) { mutableListOf() }
                            .add(data.copyOfRange(pos, pos + len))
                        pos += len
                    }
                    else -> return PbMessage(result) // unsupported wire type: stop parsing
                }
            }
            return PbMessage(result)
        }
    }
}

/** Reads one varint-length-prefixed frame from the stream. */
fun InputStream.readFrame(): ByteArray {
    var shift = 0
    var len = 0
    while (true) {
        val b = read()
        if (b < 0) throw java.io.EOFException("TV closed the connection")
        len = len or ((b and 0x7F) shl shift)
        if (b and 0x80 == 0) break
        shift += 7
    }
    val buf = ByteArray(len)
    var read = 0
    while (read < len) {
        val n = read(buf, read, len - read)
        if (n < 0) throw java.io.EOFException("TV closed the connection")
        read += n
    }
    return buf
}
