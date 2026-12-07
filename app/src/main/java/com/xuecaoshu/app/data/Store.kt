package com.xuecaoshu.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Disk side of the app: character books, similarity/variant tables,
 * progress archive, settings. Everything is plain JSON/CSV so a progress
 * export is just a copy of one file.
 */
class Store(private val ctx: Context) {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun today(): String = dateFmt.format(Date())

    // ---------------------------------------------------------------- books
    fun loadBooks(): List<CharEntry> {
        val out = ArrayList<CharEntry>(7000)
        ctx.assets.open("characters.csv").bufferedReader().useLines { lines ->
            lines.forEachIndexed { i, line ->
                if (i == 0 || line.isBlank()) return@forEachIndexed
                val parts = line.split(',')
                if (parts.size >= 3) {
                    val lv = parts[0].trim().toIntOrNull() ?: return@forEachIndexed
                    val idx = parts[1].trim().toIntOrNull() ?: return@forEachIndexed
                    out.add(CharEntry(lv, idx, parts[2].trim()))
                }
            }
        }
        return out
    }

    /**
     * char -> 形近字候选。
     * 楷书用 similar_kai.csv、草书用 similar_cao.csv，两套独立数据。
     */
    fun loadSimilar(name: String): Map<String, List<String>> {
        val map = HashMap<String, List<String>>(7000)
        runCatching {
            ctx.assets.open(name).bufferedReader().useLines { lines ->
                lines.forEachIndexed { i, line ->
                    if (i == 0 || line.isEmpty()) return@forEachIndexed
                    // 手写扫描：不 split(',') / split('|')，省掉几千个临时数组
                    val bar = line.indexOf(',')
                    if (bar <= 0) return@forEachIndexed
                    val key = line.substring(0, bar).trim()
                    if (key.isEmpty()) return@forEachIndexed
                    val list = ArrayList<String>(8)
                    var s = bar + 1
                    val n = line.length
                    while (s < n) {
                        var e = line.indexOf('|', s)
                        if (e < 0) e = n
                        if (e > s) list.add(line.substring(s, e))
                        s = e + 1
                    }
                    if (list.isNotEmpty()) map[key] = list
                }
            }
        }
        return map
    }

    /**
     * simplified -> 全部繁体/异体。
     * 一个字可能有多行（一对多），这里全部保留，展示时一并列出；
     * 行序仍按文件顺序，第一行是标准繁体。
     */
    fun loadVariants(): Map<String, List<TradVariant>> {
        val map = HashMap<String, MutableList<TradVariant>>(3000)
        runCatching {
            ctx.assets.open("variants.csv").bufferedReader().useLines { lines ->
                lines.forEachIndexed { i, line ->
                    if (i == 0 || line.isBlank()) return@forEachIndexed
                    val parts = line.split(',')
                    if (parts.size >= 2) {
                        fun flag(k: Int) = parts.size > k && parts[k].trim() == "1"
                        val v = TradVariant(
                            text = parts[1].trim(),
                            xy = if (parts.size <= 2) true else flag(2),
                            zq = flag(3),
                            mt = flag(4)
                        )
                        val key = parts[0].trim()
                        val list = map.getOrPut(key) { ArrayList(2) }
                        if (list.none { it.text == v.text }) list.add(v)
                    }
                }
            }
        }
        return map
    }

    /** char -> 字频排名（1 = 最常用）；0 表示词表里没有它。 */
    fun loadFreq(): Map<String, Int> {
        val map = HashMap<String, Int>(8000)
        runCatching {
            ctx.assets.open("freq.csv").bufferedReader().useLines { lines ->
                lines.forEachIndexed { i, line ->
                    if (i == 0 || line.isBlank()) return@forEachIndexed
                    val parts = line.split(',')
                    if (parts.size >= 2) {
                        val rank = parts[1].trim().toIntOrNull() ?: 0
                        if (rank > 0) map[parts[0].trim()] = rank
                    }
                }
            }
        }
        return map
    }

    // ------------------------------------------------------------- progress
    private fun progressFile() = File(ctx.filesDir, "progress.json")
    private fun backupFile() = File(ctx.filesDir, "progress.bak.json")

    /** 每天留一份备份，主文件被清空或写坏时还能捞回来。 */
    fun backupIfStale() {
        runCatching {
            val f = progressFile()
            if (!f.exists() || f.length() < 20) return
            val bak = backupFile()
            val stale = !bak.exists() ||
                System.currentTimeMillis() - bak.lastModified() > 24L * 3600_000L
            if (stale) f.copyTo(bak, overwrite = true)
        }
    }

    /**
     * 主文件不存在、太短、或者 JSON 解析不出来时，用备份顶上。
     * 注意：主动「清除学习进度」后主文件是合法的空进度，不会被误恢复
     * —— 因为 clearProgress 会同时删掉备份。
     */
    fun restoreFromBackupIfMissing(): Boolean = runCatching {
        val f = progressFile()
        val bak = backupFile()
        if (!bak.exists() || bak.length() < 20) return false
        if (!f.exists() || f.length() < 20) {
            bak.copyTo(f, overwrite = true)
            return true
        }
        val ok = runCatching { JSONObject(f.readText()) }.isSuccess
        if (!ok) {
            bak.copyTo(f, overwrite = true)
            return true
        }
        false
    }.getOrDefault(false)

    /** 用户主动清进度时，备份也要一起作废，否则会被自动恢复回来。 */
    fun dropBackup() {
        runCatching { backupFile().delete() }
    }

    fun loadProgress(): MutableMap<String, CharProgress> {
        val map = HashMap<String, CharProgress>()
        restoreFromBackupIfMissing()
        val f = progressFile()
        if (!f.exists()) return map
        runCatching {
            val root = JSONObject(f.readText())
            val chars = root.optJSONObject("chars") ?: JSONObject()
            chars.keys().forEach { ch ->
                val o = chars.getJSONObject(ch)
                // schema 2: f1/f2 是「累计答对次数」，l 表示已学会
                // schema 3: f1/f2 变成「连击」，多出 ef / interval / mastered
                val learned = o.optBoolean("l", false)
                val f1 = o.optInt("f1", o.optInt("c", 0))
                val f2 = o.optInt("f2", 0)
                val ef = o.optDouble("ef", 2.5).toFloat()
                val interval = o.optInt("iv", 0)
                // schema 2 里 f1/f2 是「累计答对次数」，当连击用会虚高，封顶到 3；
                // schema 3 起它们就是连击，复习答对还能继续加，不能再压。
                val legacy = root.optInt("schema", 2) < 3
                // 老的到期时间是「学完时刻 + 24 小时」，统一对齐到当天 00:00，
                // 这样复习按自然日走，不会出现「晚上 23 点学的要等第二天 23 点」。
                val rawDue = o.optLong("d", 0L)
                val due = if (rawDue > 0L && rawDue < Long.MAX_VALUE / 2) {
                    val c = java.util.Calendar.getInstance()
                    c.timeInMillis = rawDue
                    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
                    c.set(java.util.Calendar.MINUTE, 0)
                    c.set(java.util.Calendar.SECOND, 0)
                    c.set(java.util.Calendar.MILLISECOND, 0)
                    c.timeInMillis
                } else rawDue
                // 标熟的新语义：视为已会、永不复习。
                // 旧版本标熟只打了 k 标记、仍然排复习，这里统一纠正过来。
                val isKnown = o.optBoolean("k", false)
                // f2 是历史遗留：早期「两种草书都学」用它存另一套连击，
                // 后来字体编号误当槽位时也写进过 f2。连击只认 f1，
                // 这里把 f2 合并回来，免得换过字体的用户进度凭空清零。
                val streak = maxOf(f1, f2)
                map[ch] = CharProgress(
                    f1 = if (legacy) streak.coerceIn(0, 3) else streak,
                    f2 = 0,
                    ef = ef.coerceIn(1.3f, 3.0f),
                    interval = interval,
                    // 标熟的一律按「已会、永不复习」纠正（旧版本标熟仍会排复习）
                    mastered = o.optBoolean("m", false) || isKnown,
                    wrong = o.optInt("w", 0),
                    starred = o.optBoolean("s", false),
                    known = isKnown,
                    learned = learned || isKnown,
                    dueAt = if (isKnown) Long.MAX_VALUE else due,
                    lastSeen = o.optLong("t", 0L)
                )
            }
        }
        return map
    }

    fun saveProgress(progress: Map<String, CharProgress>, stats: Map<String, DayStat>) {
        runCatching {
            val root = JSONObject()
            val chars = JSONObject()
            progress.forEach { (ch, p) ->
                if (p == CharProgress()) return@forEach
                chars.put(ch, JSONObject().apply {
                    put("f1", p.f1)
                    put("f2", p.f2)
                    put("ef", p.ef.toDouble())
                    put("iv", p.interval)
                    if (p.mastered) put("m", true)
                    put("w", p.wrong)
                    put("s", p.starred)
                    put("k", p.known)
                    put("l", p.learned)
                    put("d", p.dueAt)
                    put("t", p.lastSeen)
                })
            }
            root.put("chars", chars)
            val st = JSONObject()
            stats.forEach { (day, s) ->
                st.put(day, JSONObject().apply {
                    put("l", s.learned)
                    put("r", s.reviewed)
                    put("s", s.seconds)
                })
            }
            root.put("stats", st)
            root.put("exportedAt", System.currentTimeMillis())
            root.put("schema", 3)
            progressFile().writeText(root.toString())
        }
    }

    fun loadStats(): MutableMap<String, DayStat> {
        val map = HashMap<String, DayStat>()
        val f = progressFile()
        if (!f.exists()) return map
        runCatching {
            val st = JSONObject(f.readText()).optJSONObject("stats") ?: return map
            st.keys().forEach { day ->
                val o = st.getJSONObject(day)
                map[day] = DayStat(o.optInt("l", 0), o.optInt("r", 0), o.optInt("s", 0))
            }
        }
        return map
    }

    fun importFromText(text: String): Boolean = runCatching {
        JSONObject(text)
        progressFile().writeText(text)
        true
    }.getOrDefault(false)

    // -------------------------------------------------------------- session
    private val sessionPrefs by lazy {
        ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
    }

    fun saveSession(json: String) {
        sessionPrefs.edit().putString("state", json).apply()
    }

    fun loadSession(): String? = sessionPrefs.getString("state", null)

    fun clearSession() {
        sessionPrefs.edit().remove("state").apply()
    }

    // ------------------------------------------------------------- settings
    private val prefs by lazy { ctx.getSharedPreferences("settings", Context.MODE_PRIVATE) }

    fun loadSettings(): Settings = Settings(
        darkTheme = prefs.getBoolean("dark", false),
        level = prefs.getInt("level", 1),
        starredBook = prefs.getBoolean("starredBook", false),
        cursiveFace = when (prefs.getInt("face", 0)) {
            1 -> CursiveFace.ZHONGQI
            2 -> CursiveFace.MAOTI
            else -> CursiveFace.XINGYUN
        },
        regularFont = when (prefs.getInt("rfont", 0)) {
            0 -> RegularFont.SYSTEM
            1 -> RegularFont.WENKAI
            else -> RegularFont.NOTO
        },
        dailyNew = prefs.getInt("dailyNew", 15),
        dailyReview = prefs.getInt("dailyReview", 15),
        similarFace = when (prefs.getInt("simFace", 0)) {
            1 -> SimilarFace.CAO
            else -> SimilarFace.KAI
        },
        order = when (prefs.getInt("order", 0)) {
            1 -> LearnOrder.BOOK
            2 -> LearnOrder.RANDOM
            else -> LearnOrder.FREQ
        },
        quoteSize = prefs.getInt("quoteSize", 48).coerceIn(28, 80),
        soundLevel = prefs.getInt(
            "soundLevel",
            if (prefs.getBoolean("sound", true)) 60 else 0
        ),
        vibrateLevel = prefs.getInt(
            "vibrateLevel",
            if (prefs.getBoolean("vibrate", true)) 50 else 0
        )
    )

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putBoolean("dark", s.darkTheme)
            .putInt("level", s.level)
            .putBoolean("starredBook", s.starredBook)
            .putInt("face", when (s.cursiveFace) {
                CursiveFace.XINGYUN -> 0
                CursiveFace.ZHONGQI -> 1
                CursiveFace.MAOTI -> 2
            })
            .putInt("rfont", when (s.regularFont) {
                RegularFont.SYSTEM -> 0
                RegularFont.WENKAI -> 1
                else -> 2
            })
            .putInt("dailyNew", s.dailyNew)
            .putInt("simFace", if (s.similarFace == SimilarFace.CAO) 1 else 0)
            .putInt("dailyReview", s.dailyReview)
            .putInt("order", when (s.order) {
                LearnOrder.FREQ -> 0
                LearnOrder.BOOK -> 1
                LearnOrder.RANDOM -> 2
            })
            .putInt("quoteSize", s.quoteSize)
            .putInt("soundLevel", s.soundLevel)
            .putInt("vibrateLevel", s.vibrateLevel)
            .apply()
    }
}
