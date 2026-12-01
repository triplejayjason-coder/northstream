package ca.goattees.northstream.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Result of an update check against version.json (plan §9.2). */
sealed class UpdateCheck {
    /** The descriptor could not be fetched or parsed — reported honestly. */
    data class Unavailable(val reason: String) : UpdateCheck()
    data class UpToDate(val descriptor: VersionDescriptor) : UpdateCheck()
    data class Available(val descriptor: VersionDescriptor) : UpdateCheck()
}

/** Result of an APK download + validation. */
sealed class DownloadResult {
    data class Ready(val file: File) : DownloadResult()
    data class Failed(val reason: String) : DownloadResult()
}

/**
 * In-app updating (plan §9.2): check, download, SHA-256-validate,
 * signature-validate, install.
 *
 * - Check reads the version descriptor at
 *   https://northstream.goat-tees.ca/version.json. If it is missing or
 *   unreachable the screen says "couldn't check for updates" — the
 *   result is never faked.
 * - Download goes to the app cache over HTTPS, with progress.
 * - Validation: (a) the file's SHA-256 against the descriptor, and
 *   (b) the APK's signing certificate fingerprint against the
 *   certificate of the currently installed app. A mismatch on either
 *   aborts the update — never install an unverified or wrongly-signed
 *   file. A descriptor with no usable SHA-256 (e.g. the release-time
 *   placeholder) is not downloaded at all.
 * - Install fires the system install flow (ACTION_VIEW via FileProvider).
 *   On Fire TV this needs "Install unknown apps" for NorthStream; the
 *   Updates screen explains it. The system handles the install.
 */
class UpdateManager(private val context: Context) {

    companion object {
        const val VERSION_JSON_URL = "https://northstream.goat-tees.ca/version.json"
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(currentVersionCode: Int): UpdateCheck =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(VERSION_JSON_URL).build()
            val body = try {
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheck.Unavailable(
                            "Version descriptor returned HTTP ${response.code}"
                        )
                    }
                    response.body?.string()
                        ?: return@withContext UpdateCheck.Unavailable(
                            "Version descriptor was empty"
                        )
                }
            } catch (e: Exception) {
                return@withContext UpdateCheck.Unavailable(
                    e.message ?: e.javaClass.simpleName
                )
            }
            val descriptor = runCatching {
                json.decodeFromString<VersionDescriptor>(body)
            }.getOrNull() ?: return@withContext UpdateCheck.Unavailable(
                "Version descriptor could not be read"
            )
            val code = descriptor.versionCode
                ?: return@withContext UpdateCheck.Unavailable(
                    "Version descriptor has no version code"
                )
            if (code > currentVersionCode) UpdateCheck.Available(descriptor)
            else UpdateCheck.UpToDate(descriptor)
        }

    /**
     * Download + validate. [onProgress] gets 0..100. The file is
     * written to the app cache; on any failure the partial file is
     * deleted and the reason returned.
     */
    suspend fun downloadAndValidate(
        descriptor: VersionDescriptor,
        onProgress: (Int) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val apkUrl = descriptor.apkUrl
        if (apkUrl.isNullOrBlank()) {
            return@withContext DownloadResult.Failed(
                "The update descriptor has no download link"
            )
        }
        if (!descriptor.hasUsableSha256) {
            return@withContext DownloadResult.Failed(
                "The update is listed but its release file is not verified " +
                    "yet — try again later"
            )
        }
        val expectedSha = descriptor.sha256!!.lowercase()
        val file = File(context.cacheDir, "northstream-update.apk")
        try {
            val request = Request.Builder().url(apkUrl).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext DownloadResult.Failed(
                        "Download returned HTTP ${response.code}"
                    )
                }
                val body = response.body
                    ?: return@withContext DownloadResult.Failed("Download was empty")
                val total = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                file.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        var done = 0L
                        while (input.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress(((done * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
                onProgress(100)
            }
        } catch (e: Exception) {
            file.delete()
            return@withContext DownloadResult.Failed(
                "Download failed: ${e.message ?: e.javaClass.simpleName}"
            )
        }
        val actualSha = FileInputStream(file).use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        if (actualSha != expectedSha) {
            file.delete()
            return@withContext DownloadResult.Failed(
                "Downloaded file failed its SHA-256 check — it was discarded, not installed"
            )
        }
        if (!signerMatchesInstalled(file)) {
            file.delete()
            return@withContext DownloadResult.Failed(
                "Downloaded file is not signed with the same key as the " +
                    "installed app — it was discarded, not installed"
            )
        }
        DownloadResult.Ready(file)
    }

    /** True when the APK's signing certificate matches the installed app's. */
    private fun signerMatchesInstalled(apkFile: File): Boolean {
        val pm = context.packageManager
        val installed = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                ).signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                ).signatures
            }
        } catch (e: Exception) {
            null
        } ?: return false
        val downloaded = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )?.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNATURES
                )?.signatures
            }
        } catch (e: Exception) {
            null
        } ?: return false
        val installedHashes = installed.map { certSha256(it.toByteArray()) }.toSet()
        val downloadedHashes = downloaded.map { certSha256(it.toByteArray()) }.toSet()
        return installedHashes.isNotEmpty() &&
            downloadedHashes.isNotEmpty() &&
            installedHashes.intersect(downloadedHashes).isNotEmpty()
    }

    private fun certSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    /** Fire the system install flow for a validated APK file. */
    fun installIntent(file: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
