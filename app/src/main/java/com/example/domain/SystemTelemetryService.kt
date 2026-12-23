package com.example.domain

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SystemTelemetryService(
    private val context: Context,
    private val appPackageService: AppPackageService
) {

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val dateFmt = SimpleDateFormat("EEE MMM dd", Locale.US)

    fun readSnapshot(): SystemTelemetry {
        val now = Date()
        val (batteryPct, charging) = readBattery()
        val (availMb, totalMb) = readMemoryMb()
        val (freeGb, totalGb) = readStorageGb()
        return SystemTelemetry(
            timeText = timeFmt.format(now),
            dateText = dateFmt.format(now).uppercase(Locale.US),
            batteryPercent = batteryPct,
            isCharging = charging,
            availRamMb = availMb,
            totalRamMb = totalMb,
            networkLabel = readNetworkLabel(),
            isDefaultLauncher = appPackageService.isDefaultLauncher(),
            freeStorageGb = freeGb,
            totalStorageGb = totalGb
        )
    }

    fun buildSysInfoLines(): List<String> {
        val snap = readSnapshot()
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        return listOf(
            "host      : ${Build.MANUFACTURER} ${Build.MODEL}",
            "os        : Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "arch      : $abis",
            "memory    : ${snap.availRamMb}MB free / ${snap.totalRamMb}MB total",
            "storage   : ${String.format(Locale.US, "%.1f", snap.freeStorageGb)}GB free / ${String.format(Locale.US, "%.1f", snap.totalStorageGb)}GB total",
            "power     : ${snap.batteryPercent}%${if (snap.isCharging) " [CHG]" else ""}",
            "network   : ${snap.networkLabel}",
            "launcher  : ${if (snap.isDefaultLauncher) "ACTIVE HOME" else "NOT DEFAULT (run `settings home`)"}"
        )
    }

    fun readLocalIpv4Addresses(): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        out.add(iface.name to ip)
                    }
                }
            }
        }
        return out
    }

    fun buildDevDiagnosticsLines(): List<String> {
        val snap = readSnapshot()
        val rt = Runtime.getRuntime()
        val usedHeapMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val maxHeapMb = rt.maxMemory() / (1024L * 1024L)
        val dm = context.resources.displayMetrics
        val ips = readLocalIpv4Addresses()
        val ipSummary = if (ips.isEmpty()) "none (offline)" else ips.joinToString(", ") { "${it.first}=${it.second}" }
        val patch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "n/a"
        return listOf(
            "device    : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
            "android   : ${Build.VERSION.RELEASE} | API ${Build.VERSION.SDK_INT} | Patch $patch",
            "cpu/abi   : ${rt.availableProcessors()} cores | ${Build.SUPPORTED_ABIS.joinToString(", ")}",
            "jvm heap  : ${usedHeapMb}MB used / ${maxHeapMb}MB max",
            "sys ram   : ${snap.availRamMb}MB free / ${snap.totalRamMb}MB total",
            "display   : ${dm.widthPixels}x${dm.heightPixels}px @ ${dm.densityDpi}dpi (${String.format(Locale.US, "%.2f", dm.density)}x)",
            "ipv4      : $ipSummary",
            "pkg       : ${context.packageName}"
        )
    }

    fun readCompactDevSummary(): String {
        val rt = Runtime.getRuntime()
        val usedHeapMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val maxHeapMb = rt.maxMemory() / (1024L * 1024L)
        val ip = readLocalIpv4Addresses().firstOrNull()?.second ?: "127.0.0.1"
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"
        return "API ${Build.VERSION.SDK_INT} • $abi • ${rt.availableProcessors()}c • Heap ${usedHeapMb}/${maxHeapMb}M • IP $ip"
    }

    private fun readBattery(): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    private fun readMemoryMb(): Pair<Long, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return 0L to 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return (info.availMem / (1024L * 1024L)) to (info.totalMem / (1024L * 1024L))
    }

    private fun readStorageGb(): Pair<Double, Double> {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val free = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            val total = stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            free to total
        } catch (_: Exception) {
            0.0 to 0.0
        }
    }

    private fun readNetworkLabel(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "OFFLINE"
        val network = cm.activeNetwork ?: return "OFFLINE"
        val caps = cm.getNetworkCapabilities(network) ?: return "OFFLINE"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETH"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELL"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "NET"
        }
    }
}
