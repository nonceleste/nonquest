package com.nonquest.app.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.nonquest.app.i18n.tr
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal data class UpdateIdentity(val packageName: String, val version: Long, val signers: Set<String>)

internal object ApkUpdatePolicy {
    const val MAX_APK_BYTES = 128L * 1024 * 1024
    private val hash = Regex("[0-9a-fA-F]{64}")

    fun shaFromMetadata(value: String?): String? = value?.let {
        require(it.startsWith("sha256:") && hash.matches(it.substringAfter(':'))) { tr("The release has a broken checksum.") }
        it.substringAfter(':').lowercase()
    }

    fun validateSize(size: Long) {
        require(size in 1..MAX_APK_BYTES) { tr("The download has an unexpected size.") }
    }

    fun copyApk(
        input: InputStream,
        output: OutputStream,
        expected: Long,
        declared: Long,
        checksum: String?,
        checkCancelled: () -> Unit = {},
        onProgress: (Float) -> Unit
    ): String {
        validateSize(expected)
        require(declared == -1L || declared == expected) { tr("The download has an unexpected size.") }
        val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
        val buffer = ByteArray(16 * 1024)
        while (true) {
            checkCancelled()
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            check(read <= expected - count) { tr("The download has an unexpected size.") }
            output.write(buffer, 0, read)
            digest.update(buffer, 0, read)
            count += read
            onProgress(count.toFloat() / expected)
        }
        check(count == expected) { tr("The download stopped early. Try again.") }
        return digest.digest().hex().also {
            require(checksum == null || checksum.equals(it, ignoreCase = true)) { tr("The download does not match the release.") }
        }
    }

    fun requireMatchingUpdate(installed: UpdateIdentity, candidate: UpdateIdentity) {
        require(candidate.packageName == installed.packageName && installed.packageName.isNotBlank()) {
            tr("This file is for a different app.")
        }
        require(candidate.version > installed.version) { tr("This version is not newer than yours.") }
        // Only the complete current signer set is trusted; key rotation requires a separate release policy.
        require(installed.signers.isNotEmpty() && candidate.signers == installed.signers) {
            tr("This file is not signed like your nonquest, so it was not installed.")
        }
    }

    @Suppress("DEPRECATION")
    fun verifyForInstall(context: Context, apkFile: File) {
        val file = apkFile.canonicalFile
        val updates = File(context.cacheDir, "updates").canonicalFile
        require(file.parentFile == updates && file.isFile) { tr("The download does not match the release.") }
        validateSize(file.length())
        val nameHash = file.name.removePrefix("verified-").removeSuffix(".apk")
        require(hash.matches(nameHash) && file.name == "verified-" + nameHash + ".apk") { tr("The download does not match the release.") }
        val actualHash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                actualHash.update(buffer, 0, read)
            }
        }
        require(actualHash.digest().hex() == nameHash) { tr("The download does not match the release.") }
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val candidate = pm.getPackageArchiveInfo(file.path, flags) ?: error(tr("The download does not match the release."))
        requireMatchingUpdate(installed.identity(), candidate.identity())
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.identity(): UpdateIdentity {
        val certs = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures
        val hashes = certs.orEmpty().map { signer ->
            val bytes = signer.toByteArray()
            require(bytes.isNotEmpty()) { tr("This file is not signed like your nonquest, so it was not installed.") }
            MessageDigest.getInstance("SHA-256").digest(bytes).hex()
        }.toSet()
        val version = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
        return UpdateIdentity(packageName, version, hashes)
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}
