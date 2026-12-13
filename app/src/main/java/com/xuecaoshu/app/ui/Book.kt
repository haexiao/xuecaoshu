package com.xuecaoshu.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuecaoshu.app.AppState
import com.xuecaoshu.app.Feedback
import com.xuecaoshu.app.data.DayStat
import com.xuecaoshu.app.data.LearnOrder
import java.util.Calendar
import kotlin.math.ceil
import kotlin.random.Random

enum class Metric { COUNT, TIME }
enum class ChartView { WEEK, MONTH }

@Composable
fun BookScreen(
    onBack: () -> Unit,
    initialList: String? = null,
    onOpenHandwriting: (String?) -> Unit = {}
) {
    var listMode by remember { mutableStateOf(initialList) }
    BackHandler {
        if (listMode != null) listMode = null else onBack()
    }
    AnimatedContent(
        targetState = listMode,
        transitionSpec = {
            // 进字表 = 前进（从右滑入）；回字库首页 = 后退（向右滑出）
            val back = targetState == null
            val dir = if (back) -1 else 1
            (fadeIn(tween(200)) + slideInHorizontally(tween(240)) { dir * it / 6 })
                .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -dir * it / 8 })
        },
        label = "book"
    ) { mode ->
        if (mode != null) {
            CharListScreen(
                onlyStarred = mode == "star",
                onOpenHandwriting = { onOpenHandwriting(mode) }
            ) { listMode = null }
        } else {
            BookHome(onBack = onBack, onOpenList = { listMode = it })
        }
    }
}

// ------------------------------------------------------------------ 字库主页
@Composable
private fun BookHome(onBack: () -> Unit, onOpenList: (String) -> Unit) {
    val p = Ink.palette
    var metric by remember { mutableStateOf(Metric.COUNT) }
    var view by remember { mutableStateOf(ChartView.WEEK) }
    var selected by remember { mutableStateOf(-1) }
    // 换视图时清掉选中，避免下标越界
    LaunchedEffect(view) { selected = -1 }

    val total = AppState.charsOfLevel(AppState.settings.level).size
    val learned = AppState.learnedCount()
    val ratio = if (total == 0) 0f else learned.toFloat() / total
    val starred = AppState.starredChars().size
    val today = AppState.todayStat()
    val all = AppState.totalStat()

    val series = if (view == ChartView.WEEK) {
        AppState.daySeries(AppState.historyDays())
    } else {
        AppState.monthSeries12(AppState.historyMonths())
    }

    Column(
        Modifier.fillMaxSize().background(p.bg).padding(horizontal = 22.dp)
    ) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹", color = p.ink2, fontSize = 26.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable { onBack() }.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.size(4.dp))
            Text("字库", color = p.ink, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("$learned / $total", color = p.muted, fontSize = 11.sp)
        }

        Text(AppState.levelName, color = p.muted, fontSize = 10.sp)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(p.line)
        ) {
            Box(
                Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f))
                    .height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(p.accent)
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EntryRow("全部字库", "$total 字", Modifier.weight(1f)) { onOpenList("all") }
            EntryRow("我的收藏", "$starred 字", Modifier.weight(1f)) { onOpenList("star") }
        }

        Spacer(Modifier.height(14.dp))
        SectionLabel("学习统计")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("今日字数", "${today.learned}", "字", Modifier.weight(1f),
                second = "${today.reviewed}")
            MiniStat("累计字数", "${all.learned}", "字", Modifier.weight(1f),
                second = "${all.reviewed}")
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("今日时长", "${ceil(today.seconds / 60.0).toInt()}", "分钟",
                Modifier.weight(1f))
            MiniStat("累计时长", "${ceil(all.seconds / 60.0).toInt()}", "分钟",
                Modifier.weight(1f))
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("趋势")
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("字数", metric == Metric.COUNT) { metric = Metric.COUNT }
            Spacer(Modifier.size(6.dp))
            Chip("时间", metric == Metric.TIME) { metric = Metric.TIME }
            Spacer(Modifier.weight(1f))
            Chip("最近一周", view == ChartView.WEEK) { view = ChartView.WEEK }
            Spacer(Modifier.size(6.dp))
            Chip("按月查看", view == ChartView.MONTH) { view = ChartView.MONTH }
        }
        Spacer(Modifier.height(10.dp))
        TrendChart(
            series, metric, view, selected,
            modifier = Modifier.weight(1f)
        ) { selected = it }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    val p = Ink.palette
    Text(text, color = p.muted, fontSize = 11.sp)
}

@Composable
private fun EntryRow(title: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val p = Ink.palette
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(p.card)
            .clickable {
                Feedback.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("›", color = p.muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, color = p.accent, fontSize = 13.sp)
    }
}

@Composable
private fun StatCard(label: String, value: String, unit: String, modifier: Modifier) {
    val p = Ink.palette
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(p.card)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(label, color = p.muted, fontSize = 10.sp)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.size(4.dp))
            Text(unit, color = p.muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier,
    /** 第二个数（复习量）；给 null 就只显示一个数 */
    second: String? = null
) {
    val p = Ink.palette
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(p.card)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(label, color = p.muted, fontSize = 9.sp)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = p.accent, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            if (second != null) {
                Text(" / ", color = p.muted, fontSize = 13.sp)
                Text(second, color = p.good, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.size(2.dp))
            Text(unit, color = p.muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val p = Ink.palette
    Box(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (on) p.accent else p.card)
            .clickable {
                Feedback.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(text, color = if (on) onColor(p.accent) else p.ink2, fontSize = 12.sp)
    }
}

/** 新学与复习堆叠成一根柱子，点一下看具体数值。 */
@Composable
private fun TrendChart(
    series: List<Pair<String, DayStat>>,
    metric: Metric,
    view: ChartView,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val p = Ink.palette

    // 柱子等宽：一周视图用固定宽度（可横滑），月视图平分 12 格
    // 两种视图都用固定柱宽，超出屏幕就横滑
    val barW = 34.dp
    // 两种视图各自一份滚动状态：共用一份的话，从月视图（滚到过右边）切回周视图时，
    // 内容变窄、旧位置被强行夹回 0，画面会瞬间右移——这就是「月→周才闪」的原因
    val scroll = remember(view) { ScrollState(0) }
    // 新视图首次布局后直接定位到最右（最近的一天）
    LaunchedEffect(view, scroll.maxValue) {
        if (scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue)
    }

    val learnedVals = series.map { it.second.learned }
    val reviewVals = series.map { it.second.reviewed }
    val timeVals = series.map { it.second.seconds }

    val maxTotal = if (metric == Metric.COUNT) {
        series.maxOfOrNull { it.second.learned + it.second.reviewed } ?: 0
    } else {
        timeVals.maxOrNull() ?: 0
    }.coerceAtLeast(1)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val areaH = maxHeight - 44.dp          // 上面一行数字 + 下面一行日期
        Row(
            Modifier
                .fillMaxSize()
                .horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            series.forEachIndexed { i, (key, _) ->
                val on = i == selected
                val a = learnedVals[i]
                val b = reviewVals[i]
                val total = if (metric == Metric.COUNT) a + b else timeVals[i]
                val label = if (view == ChartView.WEEK) key.takeLast(5) else key.takeLast(2)
                val tip = if (metric == Metric.COUNT) "$total"
                else "${ceil(timeVals[i] / 60.0).toInt()}"

                Column(
                    Modifier
                        .width(barW)
                        .fillMaxHeight()
                        .pointerInput(i) {
                            detectTapGestures { onSelect(if (selected == i) -1 else i) }
                        }
                ) {
                    // 选中的柱子：数字写在柱子上面
                    Text(
                        if (on) tip else "",
                        color = if (metric == Metric.COUNT) p.ink else p.ink,
                        fontSize = 9.sp,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().height(16.dp),
                        textAlign = TextAlign.Center
                    )

                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (total == 0) {
                            Box(
                                Modifier.fillMaxWidth(0.7f).height(2.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(p.line)
                            )
                        } else if (metric == Metric.COUNT) {
                            Column(
                                Modifier.fillMaxWidth(0.72f),
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                if (b > 0) Box(
                                    Modifier.fillMaxWidth()
                                        .height(areaH * (b.toFloat() / maxTotal))
                                        .clip(
                                            RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                                        )
                                        .background(if (on) p.good else p.good.copy(alpha = 0.6f))
                                )
                                if (a > 0) Box(
                                    Modifier.fillMaxWidth()
                                        .height(areaH * (a.toFloat() / maxTotal))
                                        .clip(
                                            if (b > 0) RoundedCornerShape(0.dp)
                                            else RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                                        )
                                        .background(if (on) p.accent else p.accent.copy(alpha = 0.6f))
                                )
                            }
                        } else {
                            Box(
                                Modifier.fillMaxWidth(0.72f)
                                    .height(
                                        (areaH * (total.toFloat() / maxTotal))
                                            .coerceAtLeast(3.dp)
                                    )
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(
                                        if (on) p.ink else p.ink.copy(alpha = 0.45f)
                                    )
                            )
                        }
                    }

                    Text(
                        label,
                        color = if (on) p.accent else p.muted,
                        fontSize = 8.sp,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().height(16.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    val p = Ink.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(text, color = p.muted, fontSize = 9.sp)
    }
}

/** 周显示星期，月显示日期，年显示月份。 */

// ------------------------------------------------------------------ 字表
/** 列表里每一格需要的东西，全部提前算好，滚动时不再查 map。 */
private data class CharCell(
    val char: String,
    val index: Int,
    val learned: Boolean,
    val mastered: Boolean,
    val starred: Boolean,
    val known: Boolean,
    val rank: Int
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CharListScreen(
    onlyStarred: Boolean,
    onOpenHandwriting: () -> Unit = {},
    /** 选择模式：点一个字就回调，不切草楷、不进多选 */
    pickMode: Boolean = false,
    /** 选择模式下每个字右下角的小角标（手写练习用它显示已采集张数） */
    badges: Map<String, Int> = emptyMap(),
    onPick: ((String) -> Unit)? = null,
    onBack: () -> Unit
) {
    // 选择模式下按「已采集张数」筛：0=全部，-1=未书写，1..5，6=6+
    var cntPick by remember { mutableStateOf(0) }
    val p = Ink.palette
    // 根布局把内容限到 760dp，这里按实际可见宽度算列数
    val contentWidthDp = LocalConfiguration.current.screenWidthDp.coerceAtMost(760)
    val pager = rememberPagerState(pageCount = { 5 })
    val filter = pager.currentPage
    val scope = rememberCoroutineScope()
    var order by remember { mutableStateOf(AppState.settings.order) }
    var edit by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    val flipped = remember { mutableStateMapOf<String, Boolean>() }
    val listState = rememberLazyListState()

    val version = AppState.dataVersion
    val level = AppState.settings.level

    // 只在筛选/排序/等级/进度变化时重算，滚动时不重新过滤排序
    // 某一档的全部字（按档 + 排序缓存；页面用 Pager 时每页各算一份）
    fun buildShown(f: Int): List<CharCell> {
        val base = if (onlyStarred) AppState.starredChars()
        else AppState.charsOfLevel(level)
        val filtered = ArrayList<CharCell>(base.size)
        base.forEach { e ->
            val g = AppState.progressOf(e.char)
            val keep = when (f) {
                1 -> !g.learned
                2 -> g.learned && !g.mastered      // 复习中（标熟的已算毕业）
                3 -> g.mastered && !g.known        // 正常毕业
                4 -> g.known                       // 标熟
                else -> true
            }
            if (keep) {
                if (pickMode && cntPick != 0) {
                    val n = badges[e.char] ?: 0
                    val pass = when (cntPick) {
                        -1 -> n == 0
                        10 -> n >= 10
                        else -> n == cntPick
                    }
                    if (!pass) return@forEach
                }
                filtered.add(
                    CharCell(
                        char = e.char,
                        index = e.index,
                        learned = g.learned,
                        mastered = g.mastered,
                        starred = g.starred,
                        known = g.known,
                        rank = AppState.freq[e.char] ?: Int.MAX_VALUE
                    )
                )
            }
        }
        return when (order) {
            LearnOrder.FREQ -> filtered.sortedBy { it.rank }
            LearnOrder.BOOK -> filtered.sortedBy { it.index }
            else -> filtered.shuffled(Random(f))
        }
    }

    // 当前页的字（编辑栏的「全选」用）
    val shownNow = remember(filter, order, onlyStarred, level, version,
        AppState.settings.starredBook) { buildShown(filter) }

    val tabs = listOf("全部", "未学习", "复习中", "复习完成", "已标熟")
    val orderName = when (order) {
        LearnOrder.FREQ -> "字频顺序"
        LearnOrder.BOOK -> "字库顺序"
        else -> "乱序"
    }

    fun commit(action: String) {
        val chars = selected.keys.toList()
        if (chars.isEmpty()) return
        when (action) {
            "known" -> AppState.markKnownBatch(chars)
            "reset" -> AppState.resetBatch(chars)
            "star" -> AppState.starBatch(chars, true)
            "unstar" -> AppState.starBatch(chars, false)
        }
        selected.clear()
        edit = false
        Feedback.tap()
    }

    Column(Modifier.fillMaxSize().background(p.bg)) {
        if (edit) {
            Row(
                Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "取消", color = p.ink2, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { selected.clear(); edit = false }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    "已选 ${selected.size}", color = p.ink, fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (selected.size == shownNow.size) "取消全选" else "全选",
                    color = p.accent, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (selected.size == shownNow.size) selected.clear()
                            else shownNow.forEach { selected[it.char] = true }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val actions = when (filter) {
                    1 -> listOf("known" to "标熟", "star" to "收藏")
                    4 -> listOf("reset" to "重学", "unstar" to "取消收藏")
                    2, 3 -> listOf("known" to "标熟", "reset" to "重学", "star" to "收藏")
                    else -> listOf("known" to "标熟", "reset" to "重学", "star" to "收藏")
                }
                actions.forEach { (key, label) ->
                    val on = selected.isNotEmpty()
                    Box(
                        Modifier.weight(1f).height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (on) p.ink else p.line)
                            .clickable(enabled = on) { commit(key) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label, color = if (on) onColor(p.ink) else p.muted,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        } else {
            Row(
                Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "‹", color = p.ink2, fontSize = 26.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { onBack() }.padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    if (pickMode) "选一个字" else if (onlyStarred) "我的收藏" else "全部字库",
                    color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Box {
                    Text(
                        "$orderName · ${shownNow.size} 字 ⌄",
                        color = p.muted, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .clickable { sortOpen = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    DropdownMenu(
                        expanded = sortOpen,
                        onDismissRequest = { sortOpen = false }
                    ) {
                        listOf(
                            LearnOrder.FREQ to "字频顺序",
                            LearnOrder.BOOK to "字库顺序",
                            LearnOrder.RANDOM to "乱序"
                        ).forEach { (o, name) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        name,
                                        color = if (o == order) p.accent else p.ink,
                                        fontSize = 14.sp
                                    )
                                },
                                onClick = {
                                    Feedback.tap()
                                    order = o
                                    sortOpen = false
                                }
                            )
                        }
                    }
                }
            }

            if (!onlyStarred && pickMode) {
                // 两行：第一行档位（与全部字库一致），第二行按已采集张数
                // 注意不能套进外层 horizontalScroll 的 Row，否则内层滚动会收到无限约束
                Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tabs.forEachIndexed { i, label ->
                                    val on = filter == i
                                    Box(
                                        Modifier.clip(RoundedCornerShape(14.dp))
                                            .background(if (on) p.ink else p.card)
                                            .clickable {
                                                Feedback.tap()
                                                scope.launch { pager.animateScrollToPage(i) }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            label,
                                            color = if (on) onColor(p.ink) else p.ink2,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(7.dp))
                            val countTabs = listOf(
                                0 to "全部", -1 to "未书写",
                                1 to "1", 2 to "2", 3 to "3", 4 to "4", 5 to "5",
                                6 to "6", 7 to "7", 8 to "8", 9 to "9", 10 to "10+"
                            )
                            Row(
                                Modifier.fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                countTabs.forEach { (k, label) ->
                                    val on = cntPick == k
                                    Box(
                                        Modifier.clip(RoundedCornerShape(12.dp))
                                            .background(if (on) p.accent else p.card)
                                            .clickable { Feedback.tap(); cntPick = k }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            label,
                                            color = if (on) onColor(p.accent) else p.ink2,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                }
            } else if (!onlyStarred) {
                Row(
                    Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { i, label ->
                        val on = filter == i
                        Box(
                            Modifier.clip(RoundedCornerShape(14.dp))
                                .background(if (on) p.ink else p.card)
                                .clickable {
                                    Feedback.tap()
                                    scope.launch { pager.animateScrollToPage(i) }
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                label, color = if (on) onColor(p.ink) else p.ink2,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        // 五个档位用 Pager 承载：左右滑动跟手，点标签也是平滑滚过去
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f)
        ) { page ->
            val shown = remember(
                page, order, onlyStarred, level, version,
                AppState.settings.starredBook, cntPick
            ) { buildShown(page) }
            // 每格约 52dp：手机 360dp 得 8 列，平板限宽 760dp 得 14 列
            val cols = (contentWidthDp / 52).coerceIn(8, 14)
            val rows = remember(shown, cols) { shown.chunked(cols) }
            val pageListState = rememberLazyListState()
            // 整个列表共用一个测量器：平板一屏两百多个字，缓存小了每次都重新排版
            val glyphMeasurer = rememberTextMeasurer(cacheSize = 320)

            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (onlyStarred) "还没有收藏的字" else "这一档还没有字",
                        color = p.muted, fontSize = 13.sp
                    )
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                            state = pageListState,
                            contentPadding = PaddingValues(
                                start = 18.dp, end = 26.dp, top = 8.dp, bottom = 8.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(rows, key = { r -> r.first().index }) { rowCells ->
                                // 整行只做一次测量和一次绘制：不再为每个字建 Text 节点
                                // measurer 在列表外共享（缓存 320 个字形），否则每行各建一个、
                                // 每屏两百多个字全都 miss，平板 144Hz 下直接掉帧
                                val measurer = glyphMeasurer
                                val face = cursiveFamily(AppState.settings.cursiveFace.ordinal)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .drawWithCache {
                                            val gap = 4.dp.toPx()
                                            val cellW = (size.width - gap * (cols - 1)) / cols
                                            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                            val stroke = Stroke(width = 1.5.dp.toPx())

                                            // 每格的样式、颜色、背景，全部在缓存块里算好
                                            data class Cell(
                                                val layout: TextLayoutResult,
                                                val bg: Color,
                                                val picked: Boolean,
                                                val fg: Color
                                            )

                                            // 选择模式下的张数角标
                                            val badgeLay = if (pickMode) rowCells.map { e ->
                                                val n = badges[e.char] ?: 0
                                                if (n > 0) measurer.measure(
                                                    "$n",
                                                    TextStyle(
                                                        fontSize = 9.sp,
                                                        color = p.accent,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                ) else null
                                            } else null

                                            val cells = rowCells.map { e ->
                                                val picked = selected.containsKey(e.char)
                                                val cursive = flipped[e.char] ?: e.learned
                                                val style = TextStyle(
                                                    fontSize = 22.sp,
                                                    fontFamily = if (cursive) face else FontFamily.Default,
                                                    color = Color.Black
                                                )
                                                val fg = when {
                                                    picked -> p.ink
                                                    e.starred -> p.accent
                                                    e.known -> p.good
                                                    e.mastered -> p.good
                                                    e.learned -> p.ink
                                                    else -> p.muted.copy(alpha = 0.7f)
                                                }
                                                val bg = when {
                                                    picked -> p.ink.copy(alpha = 0.18f)
                                                    e.mastered -> p.goodSoft
                                                    e.learned -> p.card
                                                    else -> Color.Transparent
                                                }
                                                Cell(
                                                    measurer.measure(e.char, style),
                                                    bg, picked, fg
                                                )
                                            }

                                            onDrawBehind {
                                                cells.forEachIndexed { i, c ->
                                                    val left = i * (cellW + gap)
                                                    if (c.bg != Color.Transparent) {
                                                        drawRoundRect(
                                                            color = c.bg,
                                                            topLeft = Offset(left, 0f),
                                                            size = Size(cellW, size.height),
                                                            cornerRadius = radius
                                                        )
                                                    }
                                                    if (c.picked) {
                                                        drawRoundRect(
                                                            color = p.accent,
                                                            topLeft = Offset(left, 0f),
                                                            size = Size(cellW, size.height),
                                                            cornerRadius = radius,
                                                            style = stroke
                                                        )
                                                    }
                                                    val lay = c.layout
                                                    drawText(
                                                        textLayoutResult = lay,
                                                        color = c.fg,
                                                        topLeft = Offset(
                                                            left + (cellW - lay.size.width) / 2f,
                                                            (size.height - lay.size.height) / 2f
                                                        )
                                                    )
                                                    badgeLay?.getOrNull(i)?.let { b ->
                                                        drawText(
                                                            textLayoutResult = b,
                                                            topLeft = Offset(
                                                                left + cellW - b.size.width - 3.dp.toPx(),
                                                                size.height - b.size.height - 1.dp.toPx()
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        .pointerInput(edit, rowCells) {
                                            val gap = 4.dp.toPx()
                                            fun indexAt(x: Float): Int {
                                                val cellW = (size.width - gap * (cols - 1)) / cols
                                                if (cellW <= 0f) return -1
                                                return (x / (cellW + gap)).toInt()
                                                    .coerceIn(0, cols - 1)
                                            }
                                            fun fire(idx: Int, long: Boolean) {
                                                val entry = rowCells.getOrNull(idx) ?: return
                                                if (pickMode) {
                                                    if (!long) {
                                                        Feedback.tap()
                                                        onPick?.invoke(entry.char)
                                                    }
                                                    return
                                                }
                                                if (long) {
                                                    Feedback.tap()
                                                    edit = true
                                                    selected[entry.char] = true
                                                } else if (edit) {
                                                    if (selected.containsKey(entry.char)) {
                                                        selected.remove(entry.char)
                                                    } else {
                                                        selected[entry.char] = true
                                                    }
                                                } else {
                                                    Feedback.tap()
                                                    val cur = flipped[entry.char] ?: entry.learned
                                                    flipped[entry.char] = !cur
                                                }
                                            }
                                            detectTapGestures(
                                                onTap = { fire(indexAt(it.x), false) },
                                                onLongPress = { fire(indexAt(it.x), true) }
                                            )
                                        }
                                )
                            }
                        }
                    FastScroller(
                        pageListState, rows.size, Modifier.align(Alignment.CenterEnd)
                    )
                }
            }
        }

        // 列表底部：手写练习入口
        if (!onlyStarred && !pickMode) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
                    .height(42.dp).clip(RoundedCornerShape(21.dp)).background(p.ink)
                    .clickable { Feedback.tap(); onOpenHandwriting() },
                contentAlignment = Alignment.Center
            ) {
                Text("手写练习", color = onColor(p.ink), fontSize = 13.sp)
            }
        }
    }
}

/** 右侧拖动条：按住拖可以把 3755 个字快速拉到任意位置。 */
@Composable
private fun FastScroller(state: LazyListState, count: Int, modifier: Modifier = Modifier) {
    if (count <= 20) return
    val p = Ink.palette
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier.width(26.dp).fillMaxHeight()) {
        val trackH = maxHeight
        val thumbH = (trackH * 0.16f).coerceAtLeast(40.dp)
        val first = state.firstVisibleItemIndex
        val frac = if (count <= 1) 0f else (first.toFloat() / (count - 1)).coerceIn(0f, 1f)
        val thumbTop = (trackH - thumbH) * frac

        // 轨道
        Box(
            Modifier.align(Alignment.Center).width(3.dp).fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(p.line.copy(alpha = 0.5f))
        )
        Box(
            Modifier.align(Alignment.TopCenter)
                .offset(y = thumbTop)
                .width(6.dp).height(thumbH)
                .clip(RoundedCornerShape(3.dp))
                .background(p.muted.copy(alpha = 0.55f))
        )
        // 整条轨道都能拖
        Box(
            Modifier.fillMaxSize().pointerInput(count) {
                fun jump(y: Float) {
                    val f = (y / size.height).coerceIn(0f, 1f)
                    scope.launch {
                        state.scrollToItem((f * (count - 1)).toInt().coerceIn(0, count - 1))
                    }
                }
                detectTapGestures { jump(it.y) }
            }
            .pointerInput(count) {
                fun jump(y: Float) {
                    val f = (y / size.height).coerceIn(0f, 1f)
                    scope.launch {
                        state.scrollToItem((f * (count - 1)).toInt().coerceIn(0, count - 1))
                    }
                }
                detectVerticalDragGestures(
                    onDragStart = { jump(it.y) },
                    onVerticalDrag = { ch, _ -> jump(ch.position.y) }
                )
            }
        )
    }
}
