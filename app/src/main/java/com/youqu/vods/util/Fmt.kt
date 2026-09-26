package com.youqu.vods.util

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
