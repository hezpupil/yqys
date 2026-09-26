package com.youqu.vods.data.model

/**
 * 远程更新信息（对应服务端 update.json）
 *
 * 服务端最简示例：
 * {
 *   "versionCode": 2,
 *   "versionName": "1.1.0",
 *   "apkUrl": "https://example.com/youqu-1.1.0.apk",
 *   "size": 17800000,
 *   "changelog": "新增在线更新",
 *   "force": false,
 *   "md5": ""
 * }
 */
data class UpdateInfo(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkUrl: String = "",
    val size: Long = 0L,
    val changelog: String = "",
    val force: Boolean = false,
    val md5: String = "",
) {
    val valid: Boolean get() = versionCode > 0 && apkUrl.isNotBlank()
}
