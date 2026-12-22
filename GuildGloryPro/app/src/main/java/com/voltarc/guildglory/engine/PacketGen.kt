package com.voltarc.guildglory.engine

class PacketGen(
    private val accountId: Long, private val regionCode: Int, private val region: String,
    private val clientVersion: String, private val nickname: String,
    private val key: ByteArray, private val iv: ByteArray
) {
    private fun build(header: Int, msgType: Int, body: Map<Int, Any?>): ByteArray {
        val plain = FFProto.encode(mapOf(1 to msgType, 2 to body))
        val payload = FFCrypto.encryptWithKeyIv(plain, key, iv)
        val payloadHex = payload.toHex()
        val lengthHex = payload.size.toString(16)
        val pad = "0".repeat(maxOf(0, 8 - lengthHex.length))
        return ("%02x".format(header) + "%02X".format(regionCode) + pad + lengthHex + payloadHex)
            .hexToBytes()
    }

    fun joinChannel(cid: Long?, ccode: String?, ctype: Int?): ByteArray {
        val entry = mutableMapOf<Int, Any?>(3 to region.lowercase())
        if (cid != null) entry[1] = cid
        if (ctype != null) entry[2] = ctype
        if (ccode != null) entry[4] = ccode
        return build(18, 3, entry)
    }

    fun openSquad(teamCode: Int): ByteArray = build(
        5, 1, mapOf(
            2 to byteArrayOf(11), 3 to 1, 4 to (teamCode - 1), 9 to 1,
            10 to byteArrayOf(1, 7, 9, 10, 11, 18, 25, 26, 32), 11 to 1, 13 to 1,
            14 to mapOf(1 to "", 2 to 842, 6 to 11, 8 to clientVersion, 9 to 6, 10 to 1),
            19 to 329
        )
    )

    fun joinSquad(teamCode: String): ByteArray = build(
        5, 4, mapOf(
            4 to byteArrayOf(1, 7, 9, 10, 11, 18, 25, 26, 32),
            5 to teamCode, 6 to 6, 8 to 1,
            9 to mapOf(1 to "", 2 to 842, 6 to 11, 8 to clientVersion, 9 to 6, 10 to 1)
        )
    )
}
