package com.xuecaoshu.app

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xuecaoshu.app.data.CharEntry
import com.xuecaoshu.app.data.CharProgress
import com.xuecaoshu.app.data.DayStat
import com.xuecaoshu.app.data.LearnOrder
import com.xuecaoshu.app.data.Settings
import com.xuecaoshu.app.data.SimilarFace
import com.xuecaoshu.app.data.TradVariant
import com.xuecaoshu.app.data.Store
import com.xuecaoshu.app.data.StudyMode
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

private const val DAY_MS = 24L * 60L * 60L * 1000L

/**
 * 第 offset 天的 00:00（本地时间）。
 * 复习按「自然日」调度：今天学完的字，明天零点起就能复习，
 * 而不是「学完那一刻 + 24 小时」——否则晚上 23 点学的字，
 * 要等到第二天 23 点才算到期，白天看永远是「没有要复习的」。
 */
private fun dayStart(offset: Int): Long {
    val c = java.util.Calendar.getInstance()
    c.add(java.util.Calendar.DAY_OF_YEAR, offset)
    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
    c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

/** 连击达标线：连对 3 次。 */
const val STREAK_GOAL = 3

/** 间隔超过这个天数就算毕业。 */
private const val MASTER_DAYS = 100

/** A single quiz card. */
data class Card(
    val id: Long = 0L,             // 每张卡唯一，用来驱动换卡动画
    val entry: CharEntry,
    val promptIsCursive: Boolean,
    /** 用哪套草书字体显示：0 行云 / 1 钟齐 / 2 毛体。只影响渲染。 */
    val font: Int,
    val options: List<String>,
    val correctIndex: Int
)

/** Running state of one study session. */
class StudySession(val mode: StudyMode, queue: List<CharEntry>) {
    /** 本轮还没毕业的字（学习模式用来算进度）。 */
    val pool = ArrayList(queue)
    /** 出题队列：字答完后按「间隔」重新插回这里，实现穿插。 */
    val upcoming = ArrayDeque<String>().apply { queue.forEach { add(it.char) } }
    /** 最近出过的字，用来保证同一个字至少隔两张卡。 */
    val recent = ArrayDeque<String>()
    var total by mutableStateOf(queue.size)
    var done by mutableStateOf(0)
    var current by mutableStateOf<Card?>(null)
    /** 下一张卡：提前生成好，advance 时直接拿来用（渲染管线也会提前画它） */
    var nextCard by mutableStateOf<Card?>(null)
    var chosenIndex by mutableStateOf(-1)
    var revealed by mutableStateOf(false)
    /** option currently being inspected after answering */
    var inspectIndex by mutableStateOf(-1)
    var firstTryCorrect by mutableStateOf(0)
    /** 本轮一共作答了多少张卡（含重复出现的字）。 */
    var answeredCount by mutableStateOf(0)

    val answered: Boolean get() = chosenIndex != -1
    val correct: Boolean get() = chosenIndex >= 0 && chosenIndex == current?.correctIndex
}

object AppState {
    private lateinit var store: Store
    var ready by mutableStateOf(false)
        private set

    private val byLevel = HashMap<Int, List<CharEntry>>(2)
    private val EMPTY = CharProgress()
    var book by mutableStateOf<List<CharEntry>>(emptyList())
        private set
    private val levelMap = HashMap<String, Int>(8192)

    /** 这个字属于一级还是二级（干扰项按级配平用）。 */
    fun levelOf(ch: String): Int = levelMap[ch] ?: 1
    /** 两套形近字表按需加载，读完就缓存（切换设置时才读另一张） */
    private val similarCache = HashMap<SimilarFace, Map<String, List<String>>>(2)

    /** 按「干扰项相似度」设置取当前该用的表 */
    fun similarNow(): Map<String, List<String>> {
        val face = settings.similarFace
        similarCache[face]?.let { return it }
        val name = if (face == SimilarFace.CAO) "similar_cao.csv" else "similar_kai.csv"
        val loaded = store.loadSimilar(name)
        similarCache[face] = loaded
        return loaded
    }

    var variants by mutableStateOf<Map<String, List<TradVariant>>>(emptyMap())
        private set
    var freq by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    val progress = mutableStateMapOf<String, CharProgress>()
    val stats = mutableStateMapOf<String, DayStat>()
    var settings by mutableStateOf(Settings())
        private set

    var session by mutableStateOf<StudySession?>(null)

    /** 进度每次落盘都 +1，页面靠它判断要不要重算列表。 */
    var dataVersion by mutableStateOf(0)
        private set

    private var cardSeq = 0L
    private var tickAt = 0L

    // ------------------------------------------------------------------ init
    fun init(s: Store) {
        store = s
        book = s.loadBooks()
        levelMap.clear()
        book.forEach { levelMap[it.char] = it.level }
        byLevel.clear()
        book.groupBy { it.level }.forEach { (k, v) -> byLevel[k] = v }
        similarCache.clear()
        similarNow()          // 只预载当前设置要用的那一张
        variants = s.loadVariants()
        freq = s.loadFreq()
        s.restoreFromBackupIfMissing()
        progress.putAll(s.loadProgress())
        stats.putAll(s.loadStats())
        s.backupIfStale()
        settings = s.loadSettings()
        Feedback.configure(settings.soundLevel, settings.vibrateLevel)
        ready = true
    }

    // --------------------------------------------------------------- queries
    /** level: 1 = 一级，2 = 二级，0 = 一级 + 二级。 */
    fun charsOfLevel(level: Int): List<CharEntry> {
        // 字库来源切成「我的收藏」时，学习 / 复习 / 统计都只看收藏的字
        if (settings.starredBook) {
            return book.filter { progress[it.char]?.starred == true }
        }
        return when (level) {
            0 -> (byLevel[1] ?: emptyList()) + (byLevel[2] ?: emptyList())
            else -> byLevel[level] ?: emptyList()
        }
    }

    val levelName: String
        get() {
            if (settings.starredBook) return "我的收藏"
            return when (settings.level) {
                0 -> "GB2312 一级 + 二级"
                2 -> "GB2312 二级"
                else -> "GB2312 一级"
            }
        }

    fun progressOf(ch: String): CharProgress = progress[ch] ?: EMPTY

    /** 没记录时按字频给一个 ef 初值。 */
    private fun baseProgress(ch: String): CharProgress =
        progress[ch] ?: CharProgress(ef = efPrior(ch))

    fun freqRank(ch: String): Int = freq[ch] ?: Int.MAX_VALUE

    /** 字频 → ef 先验：越罕用起点越低。 */
    fun efPrior(ch: String): Float {
        val r = freq[ch] ?: Int.MAX_VALUE
        return when {
            r <= 500 -> 2.70f
            r <= 1500 -> 2.55f
            r <= 3000 -> 2.40f
            r <= 5000 -> 2.20f
            else -> 2.00f
        }
    }

    /** 某个字已经连对几次。 */
    fun streakOf(ch: String): Int = progress[ch]?.f1 ?: 0

    private fun reachedGoal(p: CharProgress): Boolean = p.f1 >= STREAK_GOAL

    /** 这个字的全部繁体/异体（可能 0 个、1 个或多个）。 */
    fun tradsOf(ch: String): List<TradVariant> =
        variants[ch]?.filter { it.text != ch } ?: emptyList()

    /** 标准繁体，没有就返回 null。 */
    fun traditionalOf(ch: String): String? = tradsOf(ch).firstOrNull()?.text

    /**
     * 某个繁体草书用哪个字体：优先当前选中的草书字体，没有字形就退回行云；
     * 三款字体都没有返回 -1（那就只显示楷体繁体）。
     */
    fun tradFaceOf(v: TradVariant): Int {
        val cur = settings.cursiveFace.ordinal
        if (v.has(cur)) return cur
        if (v.xy) return 0
        return -1
    }

    fun tradFaceOf(ch: String): Int = tradsOf(ch).firstOrNull()?.let { tradFaceOf(it) } ?: -1

    fun unlearnedCount(): Int =
        charsOfLevel(settings.level).count { !progressOf(it.char).learned }

    fun learnedCount(): Int =
        charsOfLevel(settings.level).count {
            val p = progressOf(it.char); p.learned && !p.mastered
        }

    fun masteredCount(): Int =
        charsOfLevel(settings.level).count { progressOf(it.char).mastered }

    fun dueCount(): Int {
        val now = System.currentTimeMillis()
        return charsOfLevel(settings.level).count {
            val p = progressOf(it.char)
            p.learned && !p.mastered && p.dueAt <= now
        }
    }

    fun starredChars(): List<CharEntry> = book.filter { progressOf(it.char).starred }

    fun todayStat(): DayStat = stats[store.today()] ?: DayStat()

    fun totalStat(): DayStat = stats.values.fold(DayStat()) { a, b ->
        DayStat(a.learned + b.learned, a.reviewed + b.reviewed, a.seconds + b.seconds)
    }

    private val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

    private fun dayKey(offset: Int): String {
        val c = java.util.Calendar.getInstance()
        c.add(java.util.Calendar.DAY_OF_YEAR, -offset)
        return dayFmt.format(c.time)
    }

    /** 7 days, oldest first. */
    fun weekSeries(): List<Pair<String, DayStat>> =
        (6 downTo 0).map { dayKey(it) to (stats[dayKey(it)] ?: DayStat()) }

    /** 最近 n 天（含今天），从旧到新。 */
    fun daySeries(n: Int): List<Pair<String, DayStat>> =
        (n - 1 downTo 0).map { dayKey(it) to (stats[dayKey(it)] ?: DayStat()) }

    /** 从有记录的第一天到今天一共多少天（至少 30、最多 180），保证总能往左滑看更早。 */
    fun historyDays(): Int {
        val first = stats.keys.minOrNull() ?: return 7
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val start = runCatching { fmt.parse(first) }.getOrNull() ?: return 7
        val days = ((System.currentTimeMillis() - start.time) / 86_400_000L).toInt() + 1
        return days.coerceIn(30, 180)
    }

    /** 从有记录的第一个月到现在的月数（至少 12、最多 36），用于按月视图横滑。 */
    fun historyMonths(): Int {
        val first = stats.keys.minOrNull() ?: return 12
        val fy = first.take(4).toIntOrNull() ?: return 12
        val fm = first.drop(5).take(2).toIntOrNull() ?: return 12
        val cal = java.util.Calendar.getInstance()
        val months = (cal.get(java.util.Calendar.YEAR) - fy) * 12 +
            (cal.get(java.util.Calendar.MONTH) + 1 - fm) + 1
        return months.coerceIn(12, 36)
    }

    /** 最近 n 个月（含本月），从旧到新。 */
    fun monthSeries12(n: Int = 12): List<Pair<String, DayStat>> {
        val fmt = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val count = n.coerceIn(1, 60)
        cal.add(java.util.Calendar.MONTH, -(count - 1))
        val out = ArrayList<Pair<String, DayStat>>(count)
        repeat(count) {
            val key = fmt.format(cal.time)
            var l = 0
            var r = 0
            var sec = 0
            stats.forEach { (k, v) ->
                if (k.startsWith(key)) {
                    l += v.learned; r += v.reviewed; sec += v.seconds
                }
            }
            out.add(key to DayStat(l, r, sec))
            cal.add(java.util.Calendar.MONTH, 1)
        }
        return out
    }

    /** 30 days, oldest first. */
    fun monthSeries(): List<Pair<String, DayStat>> =
        (29 downTo 0).map { dayKey(it) to (stats[dayKey(it)] ?: DayStat()) }

    /** 12 months of the current year, oldest first. */
    fun yearSeries(): List<Pair<String, DayStat>> {
        val cal = java.util.Calendar.getInstance()
        val year = cal.get(java.util.Calendar.YEAR)
        val mFmt = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US)
        val out = ArrayList<Pair<String, DayStat>>(12)
        for (m in 0 until 12) {
            val c = java.util.Calendar.getInstance()
            c.set(year, m, 1, 0, 0, 0)
            c.set(java.util.Calendar.MILLISECOND, 0)
            val key = mFmt.format(c.time)
            val sum = stats.entries.filter { it.key.startsWith(key) }
                .fold(DayStat()) { a, b ->
                    DayStat(a.learned + b.value.learned, a.reviewed + b.value.reviewed,
                        a.seconds + b.value.seconds)
                }
            out.add(key to sum)
        }
        return out
    }

    // -------------------------------------------------------------- settings
    fun updateSettings(block: (Settings) -> Settings) {
        val before = settings
        settings = block(settings)
        // 换了字库（档次 / 收藏）就丢掉当前会话：
        // 否则池子里还是旧字库的字，恢复时会被截断，计数也对不上
        if (before.level != settings.level || before.starredBook != settings.starredBook) {
            store.clearSession()
            session = null
            dataVersion++
        }
        store.saveSettings(settings)
        Feedback.configure(settings.soundLevel, settings.vibrateLevel)
    }

    // --------------------------------------------------------------- session
    fun buildQueue(mode: StudyMode): List<CharEntry> {
        val pool = charsOfLevel(settings.level)
        val now = System.currentTimeMillis()
        return when (mode) {
            StudyMode.LEARN -> {
                val fresh = pool.filter { !progressOf(it.char).learned }
                val ordered = when (settings.order) {
                    LearnOrder.FREQ -> fresh.sortedBy { freqRank(it.char) }
                    LearnOrder.BOOK -> fresh
                    LearnOrder.RANDOM -> fresh.shuffled(Random(System.nanoTime()))
                }
                ordered.take(settings.dailyNew)
            }

            StudyMode.REVIEW -> pool.filter {
                val p = progressOf(it.char)
                p.learned && !p.mastered && p.dueAt <= now
            }.sortedBy { progressOf(it.char).dueAt }.take(settings.dailyReview)

            StudyMode.FINAL -> pool.filter {
                val p = progressOf(it.char); p.learned
            }.shuffled(Random(System.nanoTime())).take(settings.dailyReview)
        }
    }

    fun startSession(mode: StudyMode) {
        tickAt = SystemClock.elapsedRealtime()
        // 只有学习续接：复习是每次点进去才分组，中途退出后没复习的字
        // 自然还是「到期」状态，下次点复习重新成组
        if (mode == StudyMode.LEARN) {
            val restored = restoreSession()
            if (restored != null && restored.mode == StudyMode.LEARN) {
                session = restored
                nextCard()
                return
            }
        }
        session = StudySession(mode, buildQueue(mode))
        nextCard()
        saveSessionState()
    }

    /** 学习前提醒用：当前总共有多少字等着复习。 */
    fun pendingReviewCount(): Int = dueCount()

    fun endSession() {
        saveSessionState()
        session = null
    }

    // ------------------------------------------------------------ 会话存档
    private fun entryOf(ch: String): CharEntry? =
        charsOfLevel(settings.level).firstOrNull { it.char == ch }

    /**
     * 只存「今天这一轮学习还没学完的部分」。
     * 复习不存：复习是点进去那一刻按到期字现分组，中途退出后已复习的字
     * 到期时间已经往后挪，没复习的仍然到期，下次重新成组即可。
     * 复习时也不动存档，免得把没学完的那一轮顶掉。
     */
    private fun saveSessionState() {
        val s = session
        if (s == null || s.mode != StudyMode.LEARN) {
            if (s == null) store.clearSession()
            return
        }
        val alive = s.pool.filter { !progressOf(it.char).learned }
        if (alive.isEmpty()) {
            store.clearSession()
            return
        }
        val o = JSONObject()
        o.put("mode", s.mode.name)
        o.put("day", store.today())
        o.put("total", s.total)
        o.put("done", s.done)
        o.put("answered", s.answeredCount)
        o.put("right", s.firstTryCorrect)
        val arr = JSONArray()
        alive.forEach { arr.put(it.char) }
        o.put("pool", arr)
        store.saveSession(o.toString())
    }

    private fun restoreSession(): StudySession? {
        val raw = store.loadSession() ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (o.optString("day") != store.today()) {
            store.clearSession()
            return null
        }
        val arr = o.optJSONArray("pool") ?: return null
        val ents = ArrayList<CharEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val ch = arr.optString(i)
            if (ch.isEmpty()) continue
            entryOf(ch)?.let { ents.add(it) }
        }
        if (ents.isEmpty()) {
            store.clearSession()
            return null
        }
        val mode = runCatching { StudyMode.valueOf(o.optString("mode", "LEARN")) }
            .getOrDefault(StudyMode.LEARN)
        val s = StudySession(mode, ents)
        if (mode == StudyMode.LEARN) {
            s.upcoming.clear()
            ents.shuffled().forEach { s.upcoming.add(it.char) }
        }
        s.total = o.optInt("total", ents.size).coerceAtLeast(ents.size)
        s.done = o.optInt("done", 0).coerceIn(0, s.total)
        s.answeredCount = o.optInt("answered", 0)
        s.firstTryCorrect = o.optInt("right", 0)
        return s
    }

    fun nextCard() {
        val s = session ?: return
        s.chosenIndex = -1
        s.revealed = false
        s.inspectIndex = -1
        if (s.mode == StudyMode.LEARN) {
            // 连击达标的字移出本轮
            s.pool.removeAll { progressOf(it.char).learned }
            s.upcoming.removeAll { progressOf(it).learned }
            s.done = s.total - s.pool.size
            if (s.pool.isEmpty()) {
                // 这一轮学完了，清掉存档
                store.clearSession()
                s.current = null
                return
            }
            if (s.upcoming.isEmpty()) {
                // 兜底：队列空了就把剩下没毕业的重新打乱排一遍
                s.upcoming.addAll(s.pool.map { it.char }.shuffled())
            }
            val ch = s.upcoming.removeFirst()
            // 预生成的那张如果正好是这个字就用它，省掉现场出题
            val cached = s.nextCard?.takeIf { it.entry.char == ch }
            s.nextCard = null
            s.current = cached ?: makeCard(entryOf(ch) ?: s.pool.first())
            primeNext(s)
        } else {
            if (s.pool.isEmpty()) {
                s.current = null
                return
            }
            s.done = s.total - s.pool.size
            val head = s.pool.first().char
            val cached = s.nextCard?.takeIf { it.entry.char == head }
            s.nextCard = null
            s.pool.removeAt(0)
            s.current = cached ?: makeCard(entryOf(head) ?: s.pool.firstOrNull() ?: return)
            primeNext(s)
        }
    }

    /**
     * 提前把下一张卡生成好。
     *
     * 只读队列头部的字，不 remove、不动 pool，所以进度和出题顺序完全不受影响；
     * advance 时如果头部还是这个字就直接用，否则（极少见）重新生成。
     */
    private fun primeNext(s: StudySession) {
        if (s.nextCard != null) return
        val ch = when (s.mode) {
            StudyMode.LEARN -> s.upcoming.firstOrNull()
            else -> s.pool.firstOrNull()?.char
        } ?: return
        val e = entryOf(ch) ?: return
        s.nextCard = makeCard(e)
    }

    /**
     * 出题间隔：答错很快回来，连对越多隔得越远。
     * 20 个字的池子里，这样会形成 A B C D … A B C D 的穿插，而不是
     * 先把几个字刷毕业再换下一批。
     */
    private fun reschedule(s: StudySession, ch: String, wrong: Boolean) {
        if (s.mode != StudyMode.LEARN) return
        val p = progressOf(ch)
        if (p.learned) return                       // 已经毕业，不再排
        val (lo, hi) = when {
            wrong -> 1 to 3
            p.f1 <= 1 -> 3 to 6
            else -> 6 to 10
        }
        val gap = Random.nextInt(lo, hi + 1)
        val pos = gap.coerceAtMost(s.upcoming.size)
        s.upcoming.add(pos, ch)
    }

    private fun makeCard(entry: CharEntry): Card {
        val pool = charsOfLevel(settings.level)
        val correct = entry.char


        // 干扰项：从形近字里随机挑 3 个
        //  - 剔除纯部件字（字频为 0 的基本都是 宀/丌/乇 这类偏旁）
        //  - 一级字尽量配一级干扰项，二级字随便
        val cands = (similarNow()[correct] ?: emptyList())
            .filter { it != correct && it.length == 1 && freqRank(it) > 0 }
        val sameLevel = if (levelOf(correct) == 1) cands.filter { levelOf(it) == 1 } else emptyList()
        val ordered = (sameLevel + cands).distinct()
        val picked = LinkedHashSet(ordered.shuffled(Random(System.nanoTime())).take(3))
        var guard = 0
        while (picked.size < 3 && guard < 400) {
            guard++
            val c = pool[Random.nextInt(pool.size)].char
            if (c != correct && freqRank(c) > 0) picked.add(c)
        }
        val opts = (picked + correct).shuffled(Random(System.nanoTime()))
        return Card(
            id = cardSeq++,
            entry = entry,
            promptIsCursive = Random.nextBoolean(),
            // 0 = 行云，1 = 钟齐，2 = 毛体，跟着「草书字体」设置走
            font = settings.cursiveFace.ordinal,
            options = opts,
            correctIndex = opts.indexOf(correct)
        )
    }

    // ---------------------------------------------------------------- answer
    fun answer(index: Int) {
        val s = session ?: return
        if (s.answered) return
        val card = s.current ?: return
        s.chosenIndex = index
        s.inspectIndex = index
        val isRight = index == card.correctIndex
        s.answeredCount++
        if (isRight) s.firstTryCorrect++

        val now = System.currentTimeMillis()
        val old = baseProgress(card.entry.char)

        val np = if (isRight) {
            var p = old.copy(f1 = old.f1 + 1)
            when {
                !p.learned && reachedGoal(p) ->
                    // 刚连对 3 次：进复习队列，明天第一次复习
                    p.copy(learned = true, interval = 1, dueAt = dayStart(1), lastSeen = now)

                p.learned -> {
                    val ni = (p.interval.coerceAtLeast(1) * p.ef).toInt().coerceIn(1, 400)
                    val nef = (p.ef + 0.1f).coerceAtMost(3.0f)
                    if (ni > MASTER_DAYS) {
                        p.copy(
                            interval = ni, ef = nef, mastered = true,
                            dueAt = Long.MAX_VALUE, lastSeen = now
                        )
                    } else {
                        p.copy(interval = ni, ef = nef, dueAt = dayStart(ni), lastSeen = now)
                    }
                }

                else -> p.copy(lastSeen = now)
            }
        } else {
            var p = old.copy(f1 = 0, wrong = old.wrong + 1, lastSeen = now)
            p = if (old.learned) {
                p.copy(
                    interval = 1,
                    ef = (old.ef - 0.2f).coerceAtLeast(1.3f),
                    dueAt = dayStart(1)
                )
            } else {
                p.copy(dueAt = now)
            }
            p
        }

        progress[card.entry.char] = np
        reschedule(s, card.entry.char, wrong = !isRight)
        bumpStats(if (s.mode == StudyMode.LEARN) "l" else "r")
        persist()
        saveSessionState()
    }

    /** 答题后点其它选项：只切换正在查看的对照，不改判分 */
    fun inspect(index: Int) {
        val s = session ?: return
        if (!s.answered) return
        s.inspectIndex = index
    }

    fun reveal() {
        val s = session ?: return
        if (s.answered) return
        val card = s.current ?: return
        s.revealed = true
        s.chosenIndex = -2
        s.answeredCount++
        val now = System.currentTimeMillis()
        val old = baseProgress(card.entry.char)
        var np = old.copy(f1 = 0, wrong = old.wrong + 1, lastSeen = now)
        np = if (old.learned) {
            np.copy(interval = 1, ef = (old.ef - 0.2f).coerceAtLeast(1.3f), dueAt = dayStart(1))
        } else {
            np.copy(dueAt = now)
        }
        progress[card.entry.char] = np
        reschedule(s, card.entry.char, wrong = true)
        bumpStats(if (s.mode == StudyMode.LEARN) "l" else "r")
        persist()
    }

    fun markKnown() {
        val s = session ?: return
        val card = s.current ?: return
        markKnownBatch(listOf(card.entry.char))
        advance()
    }

    // ------------------------------------------------------------ 批量编辑
    /** 批量标熟：直接算学会，明天进复习。 */
    fun markKnownBatch(chars: Collection<String>) {
        val now = System.currentTimeMillis()
        chars.forEach { ch ->
            val old = baseProgress(ch)
            // 标熟 = 已经会了：直接当毕业，不再进复习队列
            progress[ch] = old.copy(
                f1 = STREAK_GOAL, f2 = STREAK_GOAL,
                learned = true, known = true, mastered = true,
                interval = MASTER_DAYS, dueAt = Long.MAX_VALUE, lastSeen = now
            )
        }
        persist()
    }

    /** 批量重学：连击清零、退回复习队列之外，收藏与错次保留。 */
    fun resetBatch(chars: Collection<String>) {
        chars.forEach { ch ->
            val old = progress[ch] ?: return@forEach
            // 重学：连击、标熟标记都清掉，但保留收藏
            progress[ch] = CharProgress(
                ef = efPrior(ch),
                wrong = old.wrong,
                starred = old.starred
            )
        }
        persist()
    }

    fun starBatch(chars: Collection<String>, on: Boolean) {
        chars.forEach { ch ->
            progress[ch] = baseProgress(ch).copy(starred = on)
        }
        persist()
    }

    fun toggleStar() {
        val s = session ?: return
        val card = s.current ?: return
        // 用 baseProgress：没记录的字先把字频先验填进去，
        // 否则收藏出来的记录 ef 会是默认 2.5，跟正常学会的字不一致
        val old = baseProgress(card.entry.char)
        progress[card.entry.char] = old.copy(starred = !old.starred)
        persist()
    }

    fun advance() {
        val s = session ?: return
        s.done += 1
        nextCard()
    }

    // ----------------------------------------------------------------- stats
    private fun bumpStats(kind: String) {
        val key = store.today()
        val cur = stats[key] ?: DayStat()
        val now = SystemClock.elapsedRealtime()
        // 挂机不算学习时间：单次间隔超过 2 分钟就按 2 分钟封顶
        val secs = ((now - tickAt) / 1000L).toInt().coerceIn(0, 120)
        tickAt = now
        stats[key] = when (kind) {
            "l" -> cur.copy(learned = cur.learned + 1, seconds = cur.seconds + secs)
            else -> cur.copy(reviewed = cur.reviewed + 1, seconds = cur.seconds + secs)
        }
    }

    /** 写盘放到单线程队列，答题时不再阻塞主线程；按顺序写，不会互相覆盖。 */
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "progress-io").apply { isDaemon = true }
    }

    fun persist() {
        val chars = progress.toMap()
        val days = stats.toMap()
        dataVersion++
        io.execute { runCatching { store.saveProgress(chars, days) } }
    }

    /** 退出前把队列里的写盘都做完。 */
    fun flush() {
        runCatching {
            val f = java.util.concurrent.FutureTask<Unit> { }
            io.execute(f)
            f.get(2, java.util.concurrent.TimeUnit.SECONDS)
        }
    }

    // -------------------------------------------------------------- archive
    /** 清空全部学习进度与统计（设置保留）。 */
    fun clearProgress() {
        progress.clear()
        stats.clear()
        store.dropBackup()
        store.clearSession()
        session = null
        persist()
    }

    fun importArchive(bytes: ByteArray): Boolean = runCatching {
        val ok = store.importFromText(String(bytes, Charsets.UTF_8))
        if (ok) {
            progress.clear()
            progress.putAll(store.loadProgress())
            stats.clear()
            stats.putAll(store.loadStats())
            // 导入的是另一份存档，原来的半截会话已经对不上了
            store.clearSession()
            session = null
            dataVersion++
        }
        ok
    }.getOrDefault(false)
}
