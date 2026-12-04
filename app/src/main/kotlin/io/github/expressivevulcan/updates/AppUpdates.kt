package io.github.expressivevulcan.updates

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.expressivevulcan.BuildConfig
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal enum class UpdatePhase { Idle, Checking, Downloading, Verifying, Ready, CheckFailed, DownloadFailed, InvalidApk, InstallUnavailable }

internal data class UpdateState(
    val release: AppRelease? = null,
    val lastChecked: Long = 0,
    val phase: UpdatePhase = UpdatePhase.Idle,
    val progress: Float? = null,
    val readyToInstall: Boolean = false,
    val alerts: Boolean = true,
    val prompted: String? = null,
) {
    val busy get() = phase == UpdatePhase.Checking || phase == UpdatePhase.Downloading || phase == UpdatePhase.Verifying
}

internal class AppUpdates(
    private val context: Context,
    private val source: UpdateSource = GitHubReleaseFeed(BuildConfig.VERSION_NAME),
    storageName: String = "app_updates",
) {
    private val preferences = context.getSharedPreferences(storageName, Context.MODE_PRIVATE)
    private val guard = Mutex()
    private val folder = File(context.filesDir, "updates/$storageName")
    private val apk = File(folder, "caldera.apk")
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val mutable = MutableStateFlow(
        UpdateState(
            release = cachedRelease(),
            lastChecked = preferences.getLong("last_checked", 0),
            alerts = preferences.getBoolean("alerts", true),
            prompted = preferences.getString("prompted", null),
        ),
    )
    val state = mutable.asStateFlow()

    suspend fun check(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!guard.tryLock()) return@withContext true
        try {
            val now = System.currentTimeMillis()
            val known = mutable.value
            if (!force && now - known.lastChecked in 0 until STALE_MILLIS) {
                known.release?.let { announce(it) }
                return@withContext true
            }
            mutable.update { it.copy(phase = UpdatePhase.Checking) }
            val release = source.latest()
            preferences.edit()
                .putLong("last_checked", now)
                .putString("version", release?.version)
                .putString("url", release?.url)
                .putString("notes", release?.notes)
                .putString("digest", release?.digest)
                .putLong("size", release?.size ?: 0L)
                .apply()
            val ready = release != null && isDownloaded(release)
            if (release == null || !ready) {
                apk.delete()
                preferences.edit().remove("ready_version").apply()
            }
            mutable.update {
                it.copy(release = release, lastChecked = now, phase = if (ready) UpdatePhase.Ready else UpdatePhase.Idle, readyToInstall = ready)
            }
            if (release != null) announce(release) else notifications.cancel(NOTIFICATION_ID)
            true
        } catch (failure: CancellationException) {
            mutable.update { it.copy(phase = UpdatePhase.Idle) }
            throw failure
        } catch (_: Exception) {
            mutable.update { it.copy(phase = UpdatePhase.CheckFailed) }
            false
        } finally {
            guard.unlock()
        }
    }

    init {
        mutable.value.release?.let {
            if (isDownloaded(it)) mutable.value = mutable.value.copy(phase = UpdatePhase.Ready, readyToInstall = true)
        }
    }

    private fun cachedRelease(): AppRelease? {
        val version = preferences.getString("version", null) ?: return null
        if (!isNewerRelease(version, BuildConfig.VERSION_NAME)) return null
        val url = preferences.getString("url", null) ?: return null
        val size = preferences.getLong("size", 0)
        if (size <= 0) return null
        return AppRelease(version, preferences.getString("notes", "").orEmpty(), url, size, preferences.getString("digest", null))
    }

    suspend fun download() = withContext(Dispatchers.IO) {
        if (!guard.tryLock()) return@withContext
        val partial = File(folder, "incoming.apk")
        try {
            val release = mutable.value.release ?: return@withContext
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Update storage unavailable")
            mutable.update { it.copy(phase = UpdatePhase.Downloading, progress = null) }
            source.download(release, partial) { progress -> mutable.update { it.copy(progress = progress) } }
            mutable.update { it.copy(phase = UpdatePhase.Verifying, progress = null) }
            if (!canInstallArchive(partial, release)) throw InvalidUpdate()
            if (apk.exists() && !apk.delete()) throw IOException("Cannot replace update file")
            if (!partial.renameTo(apk)) throw IOException("Cannot save update file")
            if (!preferences.edit().putString("ready_version", release.version).commit()) throw IOException("Cannot record downloaded update")
            mutable.update { it.copy(phase = UpdatePhase.Ready, readyToInstall = true) }
        } catch (failure: CancellationException) {
            mutable.update { it.copy(phase = UpdatePhase.Idle, progress = null) }
            throw failure
        } catch (_: InvalidUpdate) {
            mutable.update { it.copy(phase = UpdatePhase.InvalidApk, progress = null) }
        } catch (_: Exception) {
            mutable.update { it.copy(phase = UpdatePhase.DownloadFailed, progress = null) }
        } finally {
            partial.delete()
            guard.unlock()
        }
    }

    suspend fun installIntent(): Intent? = withContext(Dispatchers.IO) {
        if (!guard.tryLock()) return@withContext null
        try {
            val release = mutable.value.release ?: return@withContext null
            if (!isDownloaded(release) || !canInstallArchive(apk, release)) {
                apk.delete()
                preferences.edit().remove("ready_version").apply()
                mutable.update { it.copy(phase = UpdatePhase.InvalidApk, readyToInstall = false) }
                return@withContext null
            }
            if (!context.packageManager.canRequestPackageInstalls()) {
                return@withContext Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
            }
            val uri = archiveUri()
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newRawUri("Caldera APK", uri) }
            val systemInstaller = context.packageManager.queryIntentActivities(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY,
            ).firstOrNull()?.activityInfo?.packageName ?: throw IOException("Android installer unavailable")
            // The installer forwards the view intent to its confirmation activity. Its package
            // needs to retain read access while it stages the APK across that handoff.
            context.grantUriPermission(systemInstaller, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.setPackage(systemInstaller)
        } catch (_: Exception) {
            installUnavailable()
            null
        } finally {
            guard.unlock()
        }
    }

    fun installUnavailable() {
        finishInstalling()
        mutable.update { it.copy(phase = UpdatePhase.InstallUnavailable) }
    }

    fun finishInstalling() {
        context.revokeUriPermission(archiveUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun archiveUri(): Uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)

    fun markPrompted(version: String) {
        preferences.edit().putString("prompted", version).apply()
        mutable.update { it.copy(prompted = version) }
    }

    fun setAlerts(on: Boolean) {
        preferences.edit().putBoolean("alerts", on).apply()
        mutable.update { it.copy(alerts = on) }
        if (!on) notifications.cancel(NOTIFICATION_ID)
    }

    private fun isDownloaded(release: AppRelease): Boolean =
        preferences.getString("ready_version", null) == release.version && apk.isFile && apk.length() == release.size

    @Suppress("DEPRECATION")
    private fun canInstallArchive(file: File, release: AppRelease): Boolean {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val candidate = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return false
        val signer = signatures(installed)
        return candidate.packageName == installed.packageName &&
            candidate.versionName == release.version &&
            PackageInfoCompat.getLongVersionCode(candidate) > PackageInfoCompat.getLongVersionCode(installed) &&
            signer.isNotEmpty() && signer == signatures(candidate)
    }

    @Suppress("DEPRECATION")
    private fun signatures(info: PackageInfo) =
        (if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures).orEmpty().toSet()

    private fun announce(release: AppRelease) {
        // Android permission may change between the check and the post.
        try {
            notifyOnce(release)
        } catch (_: SecurityException) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifyOnce(release: AppRelease) {
        if (!mutable.value.alerts || preferences.getString("notified", null) == release.version) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (!notifications.areNotificationsEnabled()) return
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.update_alerts), NotificationManager.IMPORTANCE_DEFAULT)
        notifications.createNotificationChannel(channel)
        if (notifications.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_UPDATES)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_volcano)
            .setContentTitle(context.getString(R.string.update_available))
            .setContentText(context.getString(R.string.update_version_label, release.version))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        notifications.notify(NOTIFICATION_ID, notification)
        preferences.edit().putString("notified", release.version).apply()
    }

    companion object {
        const val ACTION_OPEN_UPDATES = "io.github.expressivevulcan.OPEN_UPDATES"
        private const val CHANNEL_ID = "app_updates"
        private const val NOTIFICATION_ID = 8201
        private val STALE_MILLIS = TimeUnit.HOURS.toMillis(6)

        fun schedule(manager: WorkManager) {
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(24, TimeUnit.HOURS).setConstraints(network).build()
            manager.enqueueUniquePeriodicWork("app_updates", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

class AppUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if ((applicationContext as ExpressiveVulcanApp).container.updates.check()) Result.success() else Result.retry()
}
