package com.youqu.vods.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.youqu.vods.data.model.UpdateInfo
import com.youqu.vods.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 在线更新：拉取远程 update.json → 比对版本号 → 下载 APK → 调起系统安装器。
 * 全程走 OkHttp，支持进度回调与可选的 MD5 校验。
 */
class AppUpdater(private val context: Context, http: OkHttpClient) {

    private val client = http.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 当前安装版本的 versionCode */
    fun currentVersionCode(): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }.getOrDefault(0L)

    /** 当前安装版本的 versionName */
    fun currentVersionName(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    /** 拉取远程版本信息 */
    suspend fun fetch(updateUrl: String): UpdateInfo = withContext(Dispatchers.IO) {
        val url = updateUrl.trim()
        if (url.isBlank()) throw IOException("尚未配置更新地址")
        val req = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("User-Agent", UA)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) throw IOException("空响应")
            val o = json.parseToJsonElement(body).jsonObject
            val rawUrl = Fmt.anyStr(o["apkUrl"]).ifBlank { Fmt.anyStr(o["apk_url"]) }
                .ifBlank { Fmt.anyStr(o["downloadUrl"]) }.ifBlank { Fmt.anyStr(o["url"]) }
            UpdateInfo(
                versionCode = Fmt.anyInt(o["versionCode"]).let {
                    if (it > 0) it else Fmt.anyInt(o["version_code"])
                },
                versionName = Fmt.anyStr(o["versionName"]).ifBlank { Fmt.anyStr(o["version"]) }
                    .ifBlank { Fmt.anyStr(o["version_name"]) },
                apkUrl = if (rawUrl.isBlank()) "" else resolve(rawUrl, url),
                size = Fmt.anyInt(o["size"]).toLong(),
                changelog = Fmt.anyStr(o["changelog"]).ifBlank { Fmt.anyStr(o["updateLog"]) }
                    .ifBlank { Fmt.anyStr(o["desc"]) }.ifBlank { Fmt.anyStr(o["note"]) },
                force = Fmt.anyStr(o["force"]).equals("true", true) ||
                    Fmt.anyStr(o["force"]).equals("1", true),
                md5 = Fmt.anyStr(o["md5"]),
            )
        }
    }

    /** 下载 APK，onProgress 返回 0~1 */
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val url = info.apkUrl
        if (url.isBlank()) throw IOException("更新文件地址为空")
        val dir = apkDir()
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "youqu-${info.versionName.ifBlank { info.versionCode.toString() }}.apk")
        if (file.exists()) file.delete()

        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("下载失败 HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("空响应")
            val total = body.contentLength()
            val input = body.byteStream()
            input.use { src ->
                file.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var done = 0L
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        done += read
                        if (total > 0L) onProgress((done.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
        }
        onProgress(1f)

        if (info.md5.isNotBlank() && !md5(file).equals(info.md5, ignoreCase = true)) {
            file.delete()
            throw IOException("安装包校验失败（MD5 不匹配）")
        }
        file
    }

    /** 是否拥有「安装未知应用」权限（Android 8.0+） */
    fun canInstallPackages(): Boolean {
        if (Build.VERSION.SDK_INT < 26) return true
        return runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
    }

    /** 跳转到「允许安装未知应用」设置页 */
    fun openInstallPermissionSetting() {
        if (Build.VERSION.SDK_INT < 26) return
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** 调起系统安装器安装已下载的 APK */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** APK 下载目录（应用私有外部目录，无需存储权限） */
    fun apkDir(): File =
        context.getExternalFilesDir("apks") ?: File(context.filesDir, "apks")

    private fun resolve(raw: String, baseUrl: String): String {
        val u = raw.trim()
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        return baseUrl.substringBeforeLast('/').trimEnd('/') + "/" + u.trimStart('/')
    }

    private fun md5(file: File): String = runCatching {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    companion object {
        const val UA = "YouQuVods/1.1 (Android; update)"
    }
}
