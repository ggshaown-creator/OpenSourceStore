package com.ggshaown.opensourcestore

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DeviceTools {
    @Suppress("DEPRECATION")
    fun code(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    @Suppress("DEPRECATION")
    fun installed(context: Context, includeSystem: Boolean = false): List<Installed> {
        val pm = context.packageManager
        return pm.getInstalledPackages(0).mapNotNull { p ->
            val a = p.applicationInfo ?: return@mapNotNull null
            if (!includeSystem && a.flags and ApplicationInfo.FLAG_SYSTEM != 0) return@mapNotNull null
            Installed(p.packageName, a.loadLabel(pm).toString(), p.versionName.orEmpty(), code(p))
        }.sortedBy { it.label.lowercase() }
    }
    fun openWebsite(context: Context, url: String) {
        require(Uri.parse(url).scheme == "https") { "仅支持 HTTPS 地址" }
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
    fun download(context: Context, asset: Asset): Long {
        require(Uri.parse(asset.url).scheme == "https")
        val filename = asset.name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(120)
        require(filename.endsWith(".apk", true))
        val request = DownloadManager.Request(Uri.parse(asset.url))
            .setTitle(asset.name).setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
        val unique = UUID.randomUUID().toString().take(8) + "-" + filename
        if (Build.VERSION.SDK_INT >= 29) request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, unique)
        else request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, unique)
        return context.getSystemService(DownloadManager::class.java).enqueue(request)
    }
    data class Inspection(val file: File, val packageId: String, val version: String, val versionCode: Long, val installedVersion: String?, val message: String, val allowed: Boolean)
    @Suppress("DEPRECATION")
    private fun signatures(p: PackageInfo): Set<String> {
        val list = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
        return list.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) } }.toSet()
    }
    @Suppress("DEPRECATION")
    suspend fun inspect(context: Context, uri: Uri): Inspection = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "inspected").apply { mkdirs() }
        // Keep only the newest inspection. The APK is never executed by this check.
        val file = File(dir, UUID.randomUUID().toString() + ".apk")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= 1024L * 1024 * 1024) { "测试版 APK 检查上限为 1GB" }
                        out.write(buffer, 0, n)
                    }
                }
            } ?: error("无法读取 APK")
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: error("不是可识别的单体 APK")
            val old = try { pm.getPackageInfo(archive.packageName, flags) } catch (_: PackageManager.NameNotFoundException) { null }
            val sig = signatures(archive)
            val same = old != null && sig.isNotEmpty() && sig == signatures(old)
            val allowed = sig.isNotEmpty() && (old == null || (same && code(archive) >= code(old)))
            val message = when {
                sig.isEmpty() -> "无法获取签名，禁止通过本工具安装"
                old == null -> "未安装：系统仍需验证安装包；确认来源后再安装"
                !same -> "签名与本机不一致：不允许覆盖安装（不自动接受签名轮换）"
                code(archive) < code(old) -> "版本低于本机：不允许降级"
                code(archive) == code(old) -> "包名与签名匹配，版本号相同"
                else -> "包名与签名匹配，versionCode 更高：可尝试覆盖更新"
            }
            dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
            Inspection(file, archive.packageName, archive.versionName.orEmpty(), code(archive), old?.versionName, message, allowed)
        } catch (e: Exception) { file.delete(); throw e }
    }
    fun install(context: Context, result: Inspection) {
        require(result.allowed)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", result.file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
