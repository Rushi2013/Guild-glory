package com.voltarc.guildglory.engine

import java.io.ByteArrayOutputStream

object FFProto {

    fun varint(value: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var v = value
        while (v > 0x7F) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
        return out.toByteArray()
    }

    private fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())

    fun encode(fields: Map<Int, Any?>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((field, value) in fields) {
            when (value) {
                null -> {}
                is Boolean -> out.write(tag(field, 0) + varint(if (value) 1 else 0))
                is Int -> out.write(tag(field, 0) + varint(value.toLong()))
                is Long -> out.write(tag(field, 0) + varint(value))
                is String -> {
                    val b = value.toByteArray()
                    out.write(tag(field, 2) + varint(b.size.toLong()) + b)
                }
                is ByteArray -> out.write(tag(field, 2) + varint(value.size.toLong()) + value)
                is Map<*, *> -> {
                    val b = encode(value.entries.associate { (k, v) -> (k as Int) to v })
                    out.write(tag(field, 2) + varint(b.size.toLong()) + b)
                }
                is List<*> -> for (item in value) {
                    when (item) {
                        is Map<*, *> -> {
                            val b = encode(item.entries.associate { (k, v) -> (k as Int) to v })
                            out.write(tag(field, 2) + varint(b.size.toLong()) + b)
                        }
                        is String -> {
                            val b = item.toByteArray()
                            out.write(tag(field, 2) + varint(b.size.toLong()) + b)
                        }
                    }
                }
            }
        }
        return out.toByteArray()
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < data.size && shift < 64) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        return result to pos
    }

    fun decode(data: ByteArray, rawFields: Set<Int> = emptySet()): Map<Int, Any> {
        val acc = HashMap<Int, MutableList<Any>>()
        var pos = 0
        while (pos < data.size) {
            val (key, p1) = readVarint(data, pos)
            pos = p1
            val field = (key shr 3).toInt()
            val wire = (key and 7L).toInt()
            val value: Any = when (wire) {
                0 -> {
                    val (v, p) = readVarint(data, pos)
                    pos = p
                    v
                }
                2 -> {
                    val (len, p) = readVarint(data, pos)
                    pos = p
                    val end = minOf(pos + len.toInt(), data.size)
                    val bytes = data.copyOfRange(pos, end)
                    pos = end
                    if (field in rawFields) bytes else decodeBytes(bytes)
                }
                1 -> {
                    val end = minOf(pos + 8, data.size)
                    val bytes = data.copyOfRange(pos, end); pos = end; bytes
                }
                5 -> {
                    val end = minOf(pos + 4, data.size)
                    val bytes = data.copyOfRange(pos, end); pos = end; bytes
                }
                else -> break
            }
            acc.getOrPut(field) { mutableListOf() }.add(value)
        }
        return acc.mapValues { (_, v) -> if (v.size == 1) v[0] else v }
    }

    private fun decodeBytes(bytes: ByteArray): Any {
        val s = String(bytes, Charsets.UTF_8)
        if (s.isNotEmpty() && s.all { it.code in 32..126 || it == '\n' || it == '\r' || it == '\t' }) {
            return s
        }
        return try {
            val m = decode(bytes)
            if (m.isNotEmpty()) m else bytes
        } catch (_: Exception) {
            bytes
        }
    }
}
