package com.nonquest.app.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.nonquest.app.AppPrefs
import com.nonquest.app.BuildConfig
import com.nonquest.app.i18n.tr
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

enum class UpdateStep { IDLE, CHECKING, DOWNLOADING, VERIFYING }

data class UpdateState(
    val step: UpdateStep = UpdateStep.IDLE,
    val progress: Float = 0f,
    val release: Release? = null,
    val upToDate: Boolean = false,
    val file: File? = null,
    val notice: String? = null,
    val problem: String? = null
)

/** Finds new versions on GitHub and hands the checked APK to Android, which asks the user before installing. */
class Updater(private val app: Context, private val prefs: AppPrefs, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun checkDaily() {
        if (System.currentTimeMillis() - prefs.updateCheckedAt >= DAY_MS) check(quiet = true)
    }

    fun check(quiet: Boolean = false) = run(_state.value.copy(step = UpdateStep.CHECKING, notice = null, problem = null), quiet) {
        val release = withContext(Dispatchers.IO) { fetchNewest() }
        prefs.updateCheckedAt = System.currentTimeMillis()
        val newer = release?.takeIf { isNewerVersion(it.tag, BuildConfig.VERSION_NAME) }
        val sameRelease = newer != null && newer == _state.value.release
        _state.update {
            it.copy(
                release = newer,
                file = if (sameRelease) it.file else null,
                upToDate = release != null && newer == null,
                notice = if (release == null && !quiet) tr("The first release is not out yet.") else null
            )
        }
    }

    fun download(activity: Context) {
        val release = _state.value.release ?: return
        run(_state.value.copy(step = UpdateStep.DOWNLOADING, progress = 0f, notice = null, problem = null)) {
            val file = withContext(Dispatchers.IO) { fetchApk(checkNotNull(release.apk)) }
            _state.update { it.copy(file = file) }
            openInstaller(activity, file)
        }
    }

    fun install(activity: Context) {
        val file = _state.value.file ?: return
        run(_state.value.copy(notice = null, problem = null)) { openInstaller(activity, file) }
    }

    private fun run(start: UpdateState, quiet: Boolean = false, work: suspend () -> Unit) {
        if (_state.value.step != UpdateStep.IDLE) return
        _state.value = start
        scope.launch {
            try {
                work()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val problem = when (error) {
                    is IOException -> tr("Could not reach GitHub. Check your connection.")
                    is SerializationException, is ActivityNotFoundException, is SecurityException -> tr("The update failed. Try again.")
                    else -> error.message ?: tr("The update failed. Try again.")
                }
                if (!quiet) _state.update { it.copy(problem = problem) }
            } finally {
                _state.update { it.copy(step = UpdateStep.IDLE) }
            }
        }
    }

    private fun connect(address: String, accept: String) = (URL(address).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("Accept", accept)
        setRequestProperty("User-Agent", "nonquest-android")
    }

    /** Null while the repository is private or has no release with an APK. */
    private fun fetchNewest(): Release? {
        val connection = connect("https://api.github.com/repos/$REPO/releases?per_page=30", "application/vnd.github+json")
        try {
            val status = connection.responseCode
            if (status == 404) return null
            check(status == 200) { releaseProblem(status) }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return newestRelease(body)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun fetchApk(asset: Asset): File {
        val folder = File(app.cacheDir, "updates").apply { check(isDirectory || mkdirs()) { tr("The update failed. Try again.") } }
        folder.listFiles()?.forEach { it.delete() }
        val part = File.createTempFile("incoming-", ".part", folder)
        val connection = openAsset(asset.id)
        val job = currentCoroutineContext()
        try {
            val sum = connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    ApkUpdatePolicy.copyApk(
                        input, output, asset.size, connection.contentLengthLong, ApkUpdatePolicy.shaFromMetadata(asset.digest),
                        checkCancelled = { job.ensureActive() },
                        onProgress = { done -> _state.update { it.copy(progress = done) } }
                    )
                }
            }
            return File(folder, "verified-$sum.apk").also { Files.move(part.toPath(), it.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        } finally {
            part.delete()
            connection.disconnect()
        }
    }

    private fun openAsset(id: Long): HttpURLConnection {
        var address = "https://api.github.com/repos/$REPO/releases/assets/$id"
        repeat(MAX_REDIRECTS) {
            val connection = connect(address, "application/octet-stream")
            val status = connection.responseCode
            if (status !in 300..399) {
                check(status == 200) { releaseProblem(status) }
                return connection
            }
            val next = connection.getHeaderField("Location")?.let { URL(URL(address), it) }
            connection.disconnect()
            check(next != null && isGithubHost(next)) { releaseProblem(status) }
            address = next.toExternalForm()
        }
        error(tr("The update failed. Try again."))
    }

    private suspend fun openInstaller(activity: Context, file: File) {
        _state.update { it.copy(step = UpdateStep.VERIFYING) }
        try {
            withContext(Dispatchers.IO) { ApkUpdatePolicy.verifyForInstall(app, file) }
        } catch (error: IllegalArgumentException) {
            file.delete()
            _state.update { it.copy(file = null) }
            throw error
        }
        if (!app.packageManager.canRequestPackageInstalls()) {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
            _state.update { it.copy(notice = tr("Allow nonquest to install apps, then come back and tap Install.")) }
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", file)
        activity.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    private companion object {
        const val DAY_MS = 86_400_000L
        const val MAX_REDIRECTS = 6
    }
}

internal fun isGithubHost(url: URL): Boolean {
    val host = url.host.lowercase()
    return url.protocol == "https" && url.userInfo == null && url.port in setOf(-1, 443) &&
        (host == "github.com" || host == "api.github.com" || host.endsWith(".githubusercontent.com"))
}
