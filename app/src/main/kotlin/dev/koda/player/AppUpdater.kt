package dev.koda.player

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.koda.core.model.AppUpdateInfo
import java.io.File
import java.security.MessageDigest

object AppUpdater {
    private const val CHANNEL_ID = "koda_updates"
    private const val NOTIFICATION_ID = 7001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.update_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.update_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun cleanStaleUpdateApks(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "updates")
            if (!dir.exists()) return
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".apk", ignoreCase = true)) {
                    file.delete()
                }
            }
        }
    }

    fun showUpdateNotification(context: Context, info: AppUpdateInfo) {
        ensureChannel(context)
        if (!isHttpsUrl(info.releaseUrl)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl))
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_koda)
            .setContentTitle(context.getString(R.string.update_available_title, info.versionTag))
            .setContentText(context.getString(R.string.update_notification_body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun verifyDownloadedApkSignature(context: Context, apkFile: File): Boolean {
        if (!apkFile.isFile) return false
        return runCatching {
            val pm = context.packageManager
            val installedDigests = getInstalledSigningDigests(pm, context.packageName)
            if (installedDigests.isEmpty()) return@runCatching false

            val archiveDigests = getArchiveSigningDigests(pm, apkFile.absolutePath, context.packageName)
            archiveDigests.any { it in installedDigests }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun getInstalledSigningDigests(pm: PackageManager, packageName: String): Set<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return emptySet()
            val sigs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            sigs.orEmpty().map(::sha256Hex).toSet()
        } else {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            info.signatures.orEmpty().map(::sha256Hex).toSet()
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchiveSigningDigests(
        pm: PackageManager,
        apkPath: String,
        expectedPackage: String
    ): Set<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: return emptySet()
            if (info.packageName != expectedPackage) return emptySet()
            val signingInfo = info.signingInfo ?: return emptySet()
            val sigs = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            sigs.orEmpty().map(::sha256Hex).toSet()
        } else {
            val info = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
                ?: return emptySet()
            if (info.packageName != expectedPackage) return emptySet()
            info.signatures.orEmpty().map(::sha256Hex).toSet()
        }
    }

    private fun sha256Hex(sig: android.content.pm.Signature): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!verifyDownloadedApkSignature(context, apkFile)) {
            runCatching { apkFile.delete() }
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openReleasePage(context: Context, url: String) {
        if (!isHttpsUrl(url)) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    private fun isHttpsUrl(url: String): Boolean {
        return runCatching { Uri.parse(url.trim()).scheme.equals("https", ignoreCase = true) }
            .getOrDefault(false)
    }
}
