package com.nonquest.app.status

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Plain requests to public pages, with a client name that says nothing about the phone or its user. Null when nothing useful came back. */
internal object Web {
    private const val AGENT = "Mozilla/5.0 (Android)"
    private const val PHOTO_HOST = "https://catbox.moe/user/api.php"
    private val PHOTO = Regex("""https://files\.catbox\.moe/\w+\.png""")

    fun read(address: String): String? = request(address) { inputStream.use { it.readBytes().decodeToString() } }

    /** Puts a photo on a public host and gives its address. */
    fun sharePhoto(png: ByteArray): String? {
        val edge = UUID.randomUUID().toString()
        val head = "--$edge\r\nContent-Disposition: form-data; name=\"reqtype\"\r\n\r\nfileupload\r\n" +
            "--$edge\r\nContent-Disposition: form-data; name=\"fileToUpload\"; filename=\"photo.png\"\r\nContent-Type: image/png\r\n\r\n"
        val body = head.toByteArray() + png + "\r\n--$edge--\r\n".toByteArray()
        return request(PHOTO_HOST) {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$edge")
            setFixedLengthStreamingMode(body.size)
            outputStream.use { it.write(body) }
            if (responseCode != 200) null else photoAddress(inputStream.use { it.readBytes().decodeToString() })
        }
    }

    fun photoAddress(answer: String): String? = answer.trim().takeIf(PHOTO::matches)

    private fun request(address: String, use: HttpURLConnection.() -> String?): String? {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.setRequestProperty("User-Agent", AGENT)
            connection.use()
        } catch (_: IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
