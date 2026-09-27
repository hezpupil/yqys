package com.youqu.vods.util

import com.youqu.vods.data.remote.MacCmsApi
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * 图片加载专用 HTTP 客户端：
 * 1. 补 Referer（图片自身站点）+ 浏览器 UA + Accept，绕过采集站图片防盗链
 * 2. 加载失败自动重试：https↔http 互换、去掉 Referer 再试
 * 3. 宽容自签名/过期证书（大量中小资源站 https 证书不规范）
 */
object ImageHttp {

    val client: OkHttpClient by lazy { build() }

    private fun build(): OkHttpClient {
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ssl = SSLContext.getInstance("SSL").apply {
            init(null, arrayOf(trustAll), SecureRandom())
        }
        return OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, trustAll)
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor(HeaderInterceptor)
            .addInterceptor(RetryInterceptor)
            .build()
    }
}

/** 补防盗链相关请求头 */
private object HeaderInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val referer = runCatching {
            val u = URL(req.url.toString())
            "${u.protocol}://${u.host}/"
        }.getOrDefault("https://www.baidu.com/")
        val newReq = req.newBuilder()
            .header("User-Agent", MacCmsApi.UA)
            .header("Referer", referer)
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .build()
        return chain.proceed(newReq)
    }
}

/** 失败自动重试：换协议 / 去 Referer */
private object RetryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        try {
            val resp = chain.proceed(req)
            if (resp.isSuccessful) return resp
            resp.close()
        } catch (e: IOException) {
            // 落入重试
        }

        val alts = mutableListOf<Request>()
        Fmt.flipScheme(req.url.toString())?.let {
            alts += req.newBuilder().url(it).build()
        }
        alts += req.newBuilder().removeHeader("Referer").build()

        for (alt in alts) {
            try {
                val resp = chain.proceed(alt)
                if (resp.isSuccessful) return resp
                resp.close()
            } catch (e: IOException) {
                // 继续下一个候选
            }
        }

        // 全部失败：返回 404 空响应，让 Coil 走 error 占位
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(404)
            .message("image unavailable")
            .body(ByteArray(0).toResponseBody(null))
            .build()
    }
}
