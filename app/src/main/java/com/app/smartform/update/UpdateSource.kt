package com.app.smartform.update

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Gets new versions from SmartForm's releases on GitHub. Nothing about the phone or its owner is sent. */
class UpdateSource(private val folder: File) {

    /** The newest release, or null if this phone can't run it. */
    @Throws(IOException::class)
    suspend fun newest(): Release? = withContext(Dispatchers.IO) {
        val json = open(Release.LATEST) { it.readText() }
        Release.parse(json, Build.SUPPORTED_ABIS.toList(), Build.VERSION.SDK_INT)
    }

    /** Downloads [release], unless it's already here, and checks that it arrived unharmed. */
    @Throws(IOException::class)
    suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val file = fileOf(release.version)
        if (file.exists() && file.length() == release.size && sha256(file) == release.sha256) return@withContext file
        folder.deleteRecursively()
        folder.mkdirs()
        val part = File(folder, "download.part")
        open(release.url) { input ->
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    ensureActive() // stops when it's cancelled
                    val count = input.read(buffer)
                    if (count < 0) break
                    done += count
                    if (done > release.size) throw IOException("The file is longer than announced")
                    output.write(buffer, 0, count)
                    onProgress(done.toFloat() / release.size)
                }
            }
        }
        if (part.length() != release.size || sha256(part) != release.sha256) {
            part.delete()
            throw IOException("The file arrived damaged")
        }
        if (!part.renameTo(file)) throw IOException("The file couldn't be kept")
        file
    }

    /** Removes downloads that have been installed since. */
    suspend fun cleanUp(current: String) = withContext(Dispatchers.IO) {
        folder.listFiles().orEmpty()
            .filterNot { it.extension == "apk" && Release.isNewer(it.nameWithoutExtension, current) }
            .forEach { it.delete() }
    }

    private fun fileOf(version: String) = File(folder, "$version.apk")

    private fun <T> open(url: String, read: (InputStream) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            // Otherwise Android names the phone model here.
            connection.setRequestProperty("User-Agent", "SmartForm")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private fun InputStream.readText(): String {
        val bytes = ByteArray(MAX_TEXT_BYTES)
        var size = 0
        while (size < bytes.size) {
            val count = read(bytes, size, bytes.size - size)
            if (count < 0) return String(bytes, 0, size)
            size += count
        }
        throw IOException("Too much text")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_TEXT_BYTES = 64 * 1024
    }
}
