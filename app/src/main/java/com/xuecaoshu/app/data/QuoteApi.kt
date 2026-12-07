package com.xuecaoshu.app.data

import android.content.Context
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * 一言：优先取 hitokoto.cn 的诗词/文学句子，失败时回落到内置古诗列表。
 * 全程 4 秒超时，不阻塞主线程。
 */
object QuoteApi {

    // c=i 是「诗词」，纯中文；原来还挂了 c=d（文学），会混进轻小说台词和日文原句
    private const val ENDPOINT = "https://v1.hitokoto.cn/?c=i&encode=json"

    /** 兜底用的内置句子。 */
    val FALLBACK = listOf(
        "明月松间照", "清泉石上流", "大漠孤烟直", "长河落日圆",
        "空山新雨后", "天气晚来秋", "山随平野尽", "江入大荒流",
        "海内存知己", "天涯若比邻", "行到水穷处", "坐看云起时",
        "云无心以出岫", "鸟倦飞而知还", "落霞与孤鹜齐飞", "秋水共长天一色",
        "天街小雨润如酥", "草色遥看近却无", "山高月小", "水落石出",
        "野旷天低树", "江清月近人", "月落乌啼霜满天", "江枫渔火对愁眠",
        "孤帆远影碧空尽", "唯见长江天际流", "随风潜入夜", "润物细无声",
        "春潮带雨晚来急", "野渡无人舟自横", "竹外桃花三两枝", "春江水暖鸭先知",
        "不识庐山真面目", "只缘身在此山中", "纸上得来终觉浅", "绝知此事要躬行",
        "问渠那得清如许", "为有源头活水来", "沉舟侧畔千帆过", "病树前头万木春",
        "留连戏蝶时时舞", "自在娇莺恰恰啼", "黑云翻墨未遮山", "白雨跳珠乱入船",
        "莫听穿林打叶声", "何妨吟啸且徐行", "小楼一夜听春雨", "深巷明朝卖杏花"
    )

    data class Quote(val text: String, val from: String, val online: Boolean)

    fun fallback(): Quote =
        Quote(FALLBACK.random(), "", false)

    private const val PREFS = "quote_cache"

    /** 上次成功拿到的那条，冷启动时先用它。 */
    fun loadCache(ctx: Context): Quote? {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val text = sp.getString("text", null) ?: return null
        if (text.isBlank()) return null
        return Quote(text, sp.getString("from", "").orEmpty(), false)
    }

    fun saveCache(ctx: Context, q: Quote) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("text", q.text)
            .putString("from", q.from)
            .putLong("at", System.currentTimeMillis())
            .apply()
    }

    /** 上次成功抓取的时间；0 表示从没成功过。 */
    fun cacheTime(ctx: Context): Long =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("at", 0L)

    /** 上一次 fetchBlocking 是否因为网络失败（而不是句子不合适）。 */
    @Volatile
    private var networkFailed = false

    fun lastFailedByNetwork(): Boolean = networkFailed

    /** 竖排最多能排多少字：每列约 8 字，横向最多 5 列。 */
    private const val MAX_LEN = 40

    /**
     * 只接受中文：汉字 + 中文标点 + 空白。
     * 出现假名、拉丁字母、其他文字一律拒掉，避免混进日语或英文句子。
     */
    private fun isChinese(s: String): Boolean {
        var han = 0
        for (c in s) {
            when {
                c in '\u4e00'..'\u9fff' -> han++
                c in '\u3400'..'\u4dbf' -> han++      // 扩展 A
                c in '\u3000'..'\u303f' -> {}          // 中文标点
                c in '\uff00'..'\uffef' -> {}          // 全角符号
                c.isWhitespace() -> {}
                else -> return false                      // 假名 / 拉丁 / 其他语种
            }
        }
        return han >= 4
    }

    /**
     * 同步阻塞调用，请在 IO 线程执行。
     *
     * 一次请求拿到的句子太长时会再要一条（最多 3 次），
     * 只有真的连不上才把 networkFailed 置位。
     */
    fun fetchBlocking(): Quote? {
        networkFailed = false
        repeat(5) {
            val (ok, q) = fetchOnce()
            if (!ok) {
                networkFailed = true
                return@repeat
            }
            if (q != null) return q          // 拿到长度合适的句子
            // 太长或空句：换一条再来
        }
        return null
    }

    /** @return (网络是否正常, 可用的句子) */
    private fun fetchOnce(): Pair<Boolean, Quote?> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "xuecaoshu/1.0")
            }
            if (conn.responseCode !in 200..299) return false to null
            val body = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use {
                it.readText()
            }
            val o = JSONObject(body)
            val text = o.optString("hitokoto").replace("\n", "").trim()
            // 句子不合适（太长 / 不是中文）不算网络失败，换一条再来
            if (text.isEmpty() || text.length > MAX_LEN || !isChinese(text)) {
                return true to null
            }
            true to Quote(text, o.optString("from"), true)
        } catch (t: Throwable) {
            false to null
        } finally {
            conn?.disconnect()
        }
    }
}
