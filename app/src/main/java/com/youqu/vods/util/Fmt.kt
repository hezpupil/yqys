package com.youqu.vods.util

import java.net.URL
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

object Fmt {

    /** 老旧 CMS 接口同一字段可能返回数字或字符串，统一容错取字符串 */
    fun anyStr(e: JsonElement?): String = when (e) {
        null, is JsonNull -> ""
        is JsonPrimitive -> e.content
        else -> e.toString()
    }

    fun anyInt(e: JsonElement?): Int = anyStr(e).trim().toDoubleOrNull()?.toInt() ?: 0

    /**
     * 归一化封面图地址：相对路径 → 基于 API 域名的绝对地址；"//" 开头补协议。
     * 很多采集站 vod_pic 返回相对路径，直接交给图片库会加载失败。
     */
    fun absPicUrl(raw: String, apiBase: String): String {
        val u = raw.trim()
        if (u.isBlank()) return ""
        if (u.startsWith("//")) return "https:$u"
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        val host = hostRoot(apiBase)
        if (host.isBlank()) return u
        return if (u.startsWith("/")) host + u else "$host/$u"
    }

    /** 从接口地址提取协议+域名根，如 https://host */
    fun hostRoot(apiBase: String): String {
        val s = apiBase.trim()
        if (s.isBlank()) return ""
        val withScheme = if (s.startsWith("http")) s else "http://$s"
        return runCatching {
            val u = URL(withScheme)
            val sb = StringBuilder("${u.protocol}://${u.host}")
            if (u.port > 0) sb.append(":").append(u.port)
            sb.toString()
        }.getOrDefault("")
    }

    /** https↔http 互换（部分站点单协议可用） */
    fun flipScheme(url: String): String? = when {
        url.startsWith("https://") -> url.replaceFirst("https://", "http://")
        url.startsWith("http://") -> url.replaceFirst("http://", "https://")
        else -> null
    }

    fun formatMs(ms: Long): String {
        if (ms <= 0) return "00:00"
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, m, s)
        } else {
            String.format("%02d:%02d", m, s)
        }
    }

    /** 去掉 CMS 简介里的 HTML 标签 */
    fun stripHtml(html: String): String =
        html.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
}
