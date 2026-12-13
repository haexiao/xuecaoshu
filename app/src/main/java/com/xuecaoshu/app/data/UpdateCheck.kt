package com.xuecaoshu.app.data

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 检查 GitHub 上有没有新版本。
 *
 * 国内环境要点：api.github.com 在不少网络下会被阻断或超时，所以：
 *  1. 先直连官方 API；
 *  2. 失败后依次尝试几个公共反代（gh-proxy / ghfast），它们能转发 api.github.com；
 *  3. 全部失败就如实报「检查失败」，不要假装已是最新。
 * 超时压得比较短（连接 6s），避免用户傻等。
 */
object UpdateCheck {

    private const val REPO = "haexiao/xuecaoshu"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    /** 反代前缀，按顺序尝试；前缀 + 原始 URL 即可访问 */
    private val MIRRORS = listOf(
        "",                       // 直连
        "https://gh-proxy.com/",
        "https://ghfast.top/",
        "https://ghproxy.net/"
    )

    data class Result(
        val ok: Boolean,          // 是否成功拿到远端版本
        val latest: String?,      // 远端最新版本号（形如 1.8）
        val url: String?,         // 该版本的下载页（浏览器打开用）
        val apkUrl: String? = null, // 该版本 APK 的原始下载地址（可能被墙）
        val error: String? = null
    )

    suspend fun check(): Result = withContext(Dispatchers.IO) {
        val reasons = ArrayList<String>(MIRRORS.size)
        for (prefix in MIRRORS) {
            val target = prefix + API
            try {
                val fetched = get(target)
                val body = fetched.body
                if (body == null) {
                    reasons += (fetched.reason ?: "未知错误")
                    continue
                }
                val o = JSONObject(body)
                val tag = o.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
                if (tag.isEmpty()) {
                    reasons += "返回内容里没有版本号"
                    continue
                }
                val page = o.optString("html_url", "https://github.com/$REPO/releases")
                val apk = runCatching {
                    val arr = o.optJSONArray("assets")
                    if (arr == null) null else (0 until arr.length())
                        .map { arr.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk", true) }
                        ?.optString("browser_download_url")
                }.getOrNull()
                return@withContext Result(true, tag, page, apk)
            } catch (e: Exception) {
                reasons += e.javaClass.simpleName
            }
        }
        // 所有镜像都失败：给出最常见的那类原因，最多列两个，太长就省略
        val summary = reasons.distinct().take(2).joinToString("/").ifEmpty { "网络不可用" }
        Result(false, null, null, summary)
    }

    /** 一次请求的结果：要么拿到正文，要么带一个能看懂的原因 */
    private class Fetch(val body: String?, val reason: String?)

    private fun get(url: String): Fetch {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "xuecaoshu/" + Build.VERSION.SDK_INT)
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                // 保留状态码：403 是限流、404 是没有 release，原因完全不同
                Fetch(null, when (code) {
                    403, 429 -> "HTTP $code 被限流"
                    404 -> "HTTP 404 没有发布版本"
                    else -> "HTTP $code"
                })
            } else {
                Fetch(conn.inputStream.bufferedReader().use { it.readText() }, null)
            }
        } catch (e: java.net.SocketTimeoutException) {
            Fetch(null, "超时")
        } catch (e: java.net.UnknownHostException) {
            Fetch(null, "域名解析失败")
        } catch (e: java.net.ConnectException) {
            Fetch(null, "连不上")
        } catch (e: javax.net.ssl.SSLException) {
            Fetch(null, "TLS 握手失败")
        } catch (e: Exception) {
            Fetch(null, e.javaClass.simpleName)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * 把 GitHub 直链转成可用的下载地址。
     * 国内直连 github.com 常常超时，优先走反代；反代失败再由调用方回退直链。
     */
    fun mirrorApkUrl(raw: String, mirrorIndex: Int = 1): String {
        val prefix = MIRRORS.getOrElse(mirrorIndex) { "" }
        return prefix + raw
    }

    /** 可用的下载地址列表：依次尝试反代与直连 */
    fun apkCandidates(raw: String): List<String> =
        MIRRORS.map { it + raw }.distinct()

    /**
     * 把 APK 下到 cacheDir，边下边回报进度（0..100）。
     * @return 保存后的文件，失败返回 null
     */
    suspend fun downloadApk(
        rawUrl: String,
        destFile: java.io.File,
        onProgress: (Int) -> Unit
    ): java.io.File? = withContext(Dispatchers.IO) {
        for (cand in apkCandidates(rawUrl)) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(cand).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "xuecaoshu/" + Build.VERSION.SDK_INT)
                }
                if (conn.responseCode !in 200..299) continue
                val total = conn.contentLength.toLong()
                destFile.parentFile?.mkdirs()
                var read = 0L
                conn.inputStream.use { input ->
                    destFile.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress(((read * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
                // 校验：APK 本质是 zip，至少 1MB 且头两字节为 PK
                if (destFile.length() > 1_000_000L && isApk(destFile)) {
                    onProgress(100)
                    return@withContext destFile
                } else {
                    runCatching { destFile.delete() }
                }
            } catch (e: Exception) {
                runCatching { conn?.disconnect() }
                runCatching { destFile.delete() }
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        null
    }

    private fun isApk(f: java.io.File): Boolean = runCatching {
        f.inputStream().use { val a = it.read(); val b = it.read(); a == 'P'.code && b == 'K'.code }
    }.getOrDefault(false)

    /** 比较版本号：远端比当前新就返回 true。支持 1.7 / 1.7.1 这种分段比较 */
    fun isNewer(remote: String, current: String): Boolean {
        val a = remote.split(".").mapNotNull { it.toIntOrNull() }
        val b = current.split(".").mapNotNull { it.toIntOrNull() }
        if (a.isEmpty() || b.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
