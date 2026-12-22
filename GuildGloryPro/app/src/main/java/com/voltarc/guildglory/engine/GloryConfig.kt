package com.voltarc.guildglory.engine

object GloryConfig {
    const val CLIENT_VERSION = "1.132.3"
    const val RELEASE_VERSION = "OB55"

    // Free Fire India login endpoint (IND / lockRegion)
    const val LOGIN_HOST_IND = "https://loginbp.ggwhitehawk.com/"

    // Public Garena OAuth (no private API key needed)
    const val OAUTH_URL = "https://ffmconnect.live.gop.garenanow.com/api/v2/oauth/guest/token:grant"
    const val OAUTH_FALLBACK_URL = "https://100067.connect.garena.com/oauth/guest/token/grant"

    const val CLIENT_ID = 100067
    const val CLIENT_SECRET =
        "2ee44819e9b4598845141067b281621874d0d5d7af9d8f7e00c1e54715b7d1e3"

    // AES-128-CBC key/iv for MajorLogin payload (base64 decoded bytes)
    val MAIN_KEY = byteArrayOf(
        0x59.toByte(), 0x69.toByte(), 0x67.toByte(), 0x25.toByte(),
        0x44.toByte(), 0x45.toByte(), 0x75.toByte(), 0x68.toByte(),
        0x36.toByte(), 0x25.toByte(), 0x5A.toByte(), 0x63.toByte(),
        0x5E.toByte(), 0x38.toByte()
    )
    val MAIN_IV = byteArrayOf(
        0x36.toByte(), 0x6F.toByte(), 0x79.toByte(), 0x5A.toByte(),
        0x44.toByte(), 0x72.toByte(), 0x32.toByte(), 0x32.toByte(),
        0x45.toByte(), 0x33.toByte(), 0x79.toByte(), 0x63.toByte(),
        0x68.toByte(), 0x6A.toByte(), 0x4D.toByte(), 0x25.toByte()
    )
}
