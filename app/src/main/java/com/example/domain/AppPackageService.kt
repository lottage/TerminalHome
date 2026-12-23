package com.example.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class AppPackageService(private val context: Context) {

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun loadLaunchableApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val selfPkg = context.packageName

        resolveInfos
            .asSequence()
            .filter { it.activityInfo != null && it.activityInfo.packageName != selfPkg }
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val pkgInfo = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
                val icon = iconCache.getOrPut(pkg) {
                    val drawable = runCatching { info.loadIcon(pm) }.getOrNull()
                    drawableToImageBitmap(drawable)
                }
                val autoCategory = AppAutoCategorizer.classify(
                    packageName = pkg,
                    label = label,
                    appInfo = info.activityInfo.applicationInfo
                )
                InstalledApp(
                    packageName = pkg,
                    activityName = info.activityInfo.name,
                    label = label,
                    firstInstallTime = pkgInfo?.firstInstallTime ?: 0L,
                    lastUpdateTime = pkgInfo?.lastUpdateTime ?: 0L,
                    icon = icon,
                    autoCategory = autoCategory
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun launchApp(packageName: String): Result<String> = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: throw IllegalStateException("No launchable activity for $packageName")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        packageName
    }

    fun openAppInfo(packageName: String): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openUrl(rawUrl: String): Result<String> = runCatching {
        val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        normalized
    }

    fun openSystemSettings(section: String): Result<String> = runCatching {
        val key = section.lowercase().trim()
        if (key == "self" || key == "appinfo") {
            openAppInfo(context.packageName).getOrThrow()
            return@runCatching "APP_INFO (${context.packageName})"
        }
        val intent = when (key) {
            "wifi", "wireless" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "net", "network" -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "bt", "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "dev", "developer", "adb" -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            "apps", "pkg" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
            "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            "battery", "power" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            "battery_opt", "doze" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            "display", "screen" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sound", "audio" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "storage", "disk" -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            "locale", "lang" -> Intent(Settings.ACTION_LOCALE_SETTINGS)
            "accessibility", "a11y" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "security" -> Intent(Settings.ACTION_SECURITY_SETTINGS)
            "notif", "notifications" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            }
            "home", "launcher" -> Intent(Settings.ACTION_HOME_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedAction = runCatching {
            context.startActivity(intent)
            intent.action ?: "SETTINGS"
        }.getOrElse {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            "SETTINGS (fallback)"
        }
        launchedAction.substringAfterLast('.')
    }

    fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    private fun drawableToImageBitmap(drawable: Drawable?): ImageBitmap {
        if (drawable == null) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap.asImageBitmap()
        }
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }
}
