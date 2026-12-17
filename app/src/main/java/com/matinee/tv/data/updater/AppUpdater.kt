package com.matinee.tv.data.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.matinee.tv.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class UpdateManifest(
    @SerializedName("versionCode") val versionCode: Int = 0,
    @SerializedName("versionName") val versionName: String = "",
    @SerializedName("apkUrl") val apkUrl: String = "",
    @SerializedName("releaseNotes") val releaseNotes: String = ""
) {
    val displayVersion: String
        get() = if (versionName.startsWith("v", ignoreCase = true)) versionName else "v$versionName"
}

sealed interface UpdateCheckResult {
    data object NotConfigured : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface UpdateDialogState {
    data object Hidden : UpdateDialogState
    data class Available(val manifest: UpdateManifest) : UpdateDialogState
    data class Downloading(
        val manifest: UpdateManifest,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDialogState {
        val progress: Float?
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }

    data class Error(
        val manifest: UpdateManifest,
        val message: String
    ) : UpdateDialogState
}

class AppUpdater(
    private val appContext: Context,
    baseOkHttpClient: OkHttpClient,
    private val gson: Gson = Gson()
) {
    private val updateClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _dialogState = MutableStateFlow<UpdateDialogState>(UpdateDialogState.Hidden)
    val dialogState: StateFlow<UpdateDialogState> = _dialogState.asStateFlow()

    private var hasCheckedOnLaunch = false

    suspend fun checkForUpdateOnLaunch(
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ) {
        if (hasCheckedOnLaunch) return
        hasCheckedOnLaunch = true
        val result = checkForUpdate(manifestUrl, currentVersionCode)
        if (result is UpdateCheckResult.UpdateAvailable) {
            _dialogState.value = UpdateDialogState.Available(result.manifest)
        }
    }

    suspend fun checkForUpdate(
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult {
        val trimmedUrl = manifestUrl.trim()
        if (trimmedUrl.isBlank()) {
            return UpdateCheckResult.NotConfigured
        }

        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(trimmedUrl)
                    .header("Accept", "application/json")
                    .header("Cache-Control", "no-cache")
                    .build()

                updateClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult.Error(
                            "Unable to check for updates right now (HTTP ${response.code})."
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val manifest = parseManifest(body)
                        ?: return@withContext UpdateCheckResult.Error(
                            "Update information was unreadable. Please try again later."
                        )

                    if (isUpdateAvailable(manifest, currentVersionCode)) {
                        UpdateCheckResult.UpdateAvailable(manifest)
                    } else {
                        UpdateCheckResult.UpToDate
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateCheckResult.Error(
                    "Unable to check for updates. Please check your internet connection."
                )
            }
        }
    }

    fun showUpdateAvailable(manifest: UpdateManifest) {
        _dialogState.value = UpdateDialogState.Available(manifest)
    }

    fun dismissDialog() {
        _dialogState.value = UpdateDialogState.Hidden
    }

    suspend fun downloadAndInstall(
        activityContext: Context,
        manifest: UpdateManifest
    ) {
        _dialogState.value = UpdateDialogState.Downloading(
            manifest = manifest,
            downloadedBytes = 0L,
            totalBytes = -1L
        )

        val downloadResult = downloadApk(manifest.apkUrl) { downloaded, total ->
            _dialogState.value = UpdateDialogState.Downloading(
                manifest = manifest,
                downloadedBytes = downloaded,
                totalBytes = total
            )
        }

        downloadResult.fold(
            onSuccess = { apkFile ->
                val installResult = launchInstaller(activityContext, apkFile)
                installResult.fold(
                    onSuccess = {
                        _dialogState.value = UpdateDialogState.Hidden
                    },
                    onFailure = { error ->
                        _dialogState.value = UpdateDialogState.Error(
                            manifest = manifest,
                            message = error.message
                                ?: "Unable to open the Android installer on this device."
                        )
                    }
                )
            },
            onFailure = { error ->
                _dialogState.value = UpdateDialogState.Error(
                    manifest = manifest,
                    message = error.message ?: "Download failed. Please try again."
                )
            }
        )
    }

    suspend fun downloadApk(
        apkUrl: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        val targetDir = appContext.externalCacheDir ?: appContext.cacheDir
        val tempFile = File(targetDir, "matinee-update.apk.tmp")
        val finalFile = File(targetDir, "matinee-update.apk")

        try {
            if (tempFile.exists()) tempFile.delete()

            val request = Request.Builder()
                .url(apkUrl)
                .build()

            updateClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP ${response.code}). Please try again.")
                    )
                }

                val body = response.body
                    ?: return@withContext Result.failure(
                        IllegalStateException("Empty update download. Please try again.")
                    )

                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 100L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                lastReportMs = now
                                onProgress(downloadedBytes, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloadedBytes <= 0L) {
                    tempFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException("Downloaded update file was empty. Please try again.")
                    )
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }

                Result.success(finalFile)
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (_: Exception) {
            tempFile.delete()
            Result.failure(
                IllegalStateException("Unable to download the update. Please check your connection and try again.")
            )
        }
    }

    fun launchInstaller(activityContext: Context, apkFile: File): Result<Unit> {
        return try {
            val apkUri: Uri = FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                apkFile
            )

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            // On API 26+ (e.g. Fire OS 8 / Android 11), if unknown-app installs are not yet
            // allowed and the device exposes the permission settings screen, try opening
            // the installer directly first (Fire TV handles the prompt inline); if SecurityException
            // is thrown, fall back to ACTION_MANAGE_UNKNOWN_APP_SOURCES.
            try {
                activityContext.startActivity(installIntent)
                Result.success(Unit)
            } catch (sec: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !activityContext.packageManager.canRequestPackageInstalls()
                ) {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activityContext.packageName}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    activityContext.startActivity(settingsIntent)
                    Result.failure(
                        IllegalStateException(
                            "Please allow Matinee to install unknown apps, then select Update Now again."
                        )
                    )
                } else {
                    Result.failure(sec)
                }
            }
        } catch (_: ActivityNotFoundException) {
            Result.failure(
                IllegalStateException("No package installer was found on this device.")
            )
        } catch (_: Exception) {
            Result.failure(
                IllegalStateException("Unable to start the update installer. Please try again.")
            )
        }
    }

    internal fun parseManifest(json: String): UpdateManifest? =
        Companion.parseManifest(json, gson)

    internal fun isUpdateAvailable(
        manifest: UpdateManifest,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean = Companion.isUpdateAvailable(manifest, currentVersionCode)

    companion object {
        internal fun parseManifest(json: String, gson: Gson = Gson()): UpdateManifest? {
            return try {
                val parsed = gson.fromJson(json, UpdateManifest::class.java) ?: return null
                if (parsed.versionCode <= 0 ||
                    parsed.versionName.isBlank() ||
                    parsed.apkUrl.isBlank() ||
                    (!parsed.apkUrl.startsWith("https://", ignoreCase = true) &&
                        !parsed.apkUrl.startsWith("http://", ignoreCase = true))
                ) {
                    null
                } else {
                    parsed
                }
            } catch (_: Exception) {
                null
            }
        }

        internal fun isUpdateAvailable(
            manifest: UpdateManifest,
            currentVersionCode: Int = BuildConfig.VERSION_CODE
        ): Boolean = manifest.versionCode > currentVersionCode
    }
}
