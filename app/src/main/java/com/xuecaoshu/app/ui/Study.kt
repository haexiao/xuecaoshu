package com.xuecaoshu.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import com.xuecaoshu.app.STREAK_GOAL
import com.xuecaoshu.app.data.StudyMode
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xuecaoshu.app.AppState
import com.xuecaoshu.app.data.TradVariant
import com.xuecaoshu.app.Feedback
import com.xuecaoshu.app.Card
import com.xuecaoshu.app.StudySession

@Composable
fun StudyScreen(onExit: () -> Unit) {
    // 学习/复习页也能下拉查字，和首页共用同一个浮层组件
    PullDownSearchHost { searchOpen ->
        StudyContent(onExit, searchOpen)
    }
}

@Composable
private fun StudyContent(onExit: () -> Unit, searchOpen: Boolean) {
    // 退出时 session 会先被清空，但转场动画还要把这一屏滑出去，
    // 所以留一份最后的内容用来渲染，否则动画期间是空白。
    val live = AppState.session
    var last by remember { mutableStateOf(live) }
    if (live != null) last = live
    val s = live ?: last ?: return

    // 查字面板开着时，返回键先关面板（由 PullDownSearchHost 处理），
    // 这里必须让位，否则一按返回就直接退出学习回到主页
    BackHandler(enabled = !searchOpen) {
        // 先切屏让转场开始，再清会话；反过来的话转场期间这一屏会变成结算页
        onExit()
    }

    val card = s.current
    if (card == null) {
        FinishScreen(s, onExit)
        return
    }

    StudyBody(card, onExit)
}

@Composable
private fun StudyBody(card: Card, onExit: () -> Unit) {
    val p = Ink.palette
    val s = AppState.session ?: return

    val faceFont = cursiveFamily(card.font)

    val promptCursive = card.promptIsCursive
    val answered = s.chosenIndex != -1
    // 答题后点某一格，就把那格的字在草书/楷书间翻一次，再点翻回来。
    // 用集合记录每格各自的状态，点别的格不会把之前的还原。
    var flipped by remember(card.id) { mutableStateOf(emptySet<Int>()) }
    // 当前在看哪一格的写法：-1 = 正确答案
    var lookedAt by remember(card.id) { mutableStateOf(-1) }
    val isRight = s.chosenIndex == card.correctIndex
    val trads = AppState.tradsOf(card.entry.char)


    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹", color = p.ink2, fontSize = 26.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable {
                        Feedback.tap()
                        AppState.endSession()
                        onExit()
                    }
                    .padding(horizontal = 8.dp)
            )
            Text(
                "${s.done.coerceIn(0, s.total)} / ${s.total}",
                color = p.muted, fontSize = 13.sp
            )
            Spacer(Modifier.weight(1f))
            val starred = AppState.progressOf(card.entry.char).starred
            Text(
                if (starred) "★ 已收藏" else "☆ 收藏",
                color = if (starred) p.accent else p.muted,
                fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
                    .clickable {
                        Feedback.tap()
                        AppState.toggleStar()
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Spacer(Modifier.size(6.dp))
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(p.good)
                    .clickable {
                        Feedback.tap()
                        AppState.markKnown()
                    }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text("熟", color = onColor(p.good), fontSize = 12.sp)
            }
        }

        if (s.mode == StudyMode.LEARN) {
            val streak = AppState.progressOf(card.entry.char).f1
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until STREAK_GOAL) {
                    Box(
                        Modifier.padding(horizontal = 4.dp).width(46.dp).height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (i < streak) p.good else p.line)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            Modifier.fillMaxWidth().weight(0.86f).clip(RoundedCornerShape(18.dp))
                .background(p.card),
            contentAlignment = Alignment.Center
        ) {
            // 换卡时题干左右翻页：新字从右侧进，旧字往左出
            AnimatedContent(
                targetState = card,
                transitionSpec = {
                    (
                        fadeIn(tween(160)) +
                            slideInHorizontally(tween(240)) { it / 3 }
                        ).togetherWith(
                        fadeOut(tween(140)) +
                            slideOutHorizontally(tween(240)) { -it / 3 }
                    )
                },
                // 不锁对齐的话，新旧两字的行高不同，翻页时会一上一下地跳
                contentAlignment = Alignment.Center,
                label = "glyph"
            ) { c ->
                Glyph(
                    text = c.entry.char,
                    cursive = c.promptIsCursive,
                    size = if (c.promptIsCursive) 176.sp else 152.sp,
                    color = p.ink,
                    family = cursiveFamily(c.font)
                )
            }
        }

        Spacer(Modifier.height(10.dp))


        // 当前这张卡要显示的解析内容：答对/答错那一刻就已经有了，
        // 所以展开动画每张卡都会正常播。退场动画期间沿用上一份。
        // 正确答案那一行：始终是它自己的写法
        // 看过某个选项时，在它下面追加那个选项的一行（不替换上面的）
        val lookedChar = if (lookedAt in card.options.indices) card.options[lookedAt] else null
        val lookedTrads = if (lookedChar != null && lookedChar != card.entry.char)
            AppState.tradsOf(lookedChar) else emptyList()
        val panelNow = if (answered) {
            PanelData(
                char = card.entry.char,
                trads = trads,
                promptCursive = promptCursive,
                faceFont = faceFont
            )
        } else null
        var lastPanel by remember { mutableStateOf<PanelData?>(null) }
        if (panelNow != null) lastPanel = panelNow

        // 展开动画前 120ms 面板还很窄，看不清内容；这段时间只留占位，
        // 让「6 个字形首次光栅化」延后到动画中段，峰值那一帧就被摊掉了
        var contentReady by remember { mutableStateOf(false) }
        LaunchedEffect(answered) {
            // 只在「开始展开」时重置并延迟；收起过程中保持 true，
            // 否则收缩动画会变成空占位在缩，看起来像瞬间消失
            if (answered) {
                contentReady = false
                delay(40)
                contentReady = true
            }
        }

        AnimatedVisibility(
            // 没有繁体就没有额外写法可看，整块不出现（答题反馈只靠选项变色）
            visible = answered && (trads.isNotEmpty() || lookedTrads.isNotEmpty()),
            // 不给宽度约束的话，AnimatedVisibility 会缩成内容宽度并靠左，
            // 里面的 fillMaxWidth 全部失效 —— 视觉上就是「从左下角冒出来」
            modifier = Modifier.fillMaxWidth(),
            // 向上弹出：高度展开 + 内容从下方滑入，两条一起才有「顶出来」的感觉
            // 从下往上顶出来：底部对齐后向上生长，题干被压扁让位
            enter = PanelEnter,
            exit = PanelExit
        ) {
            val d = panelNow ?: lastPanel ?: return@AnimatedVisibility
            if (contentReady) {
                Column {
                    if (d.trads.isNotEmpty()) {
                        AnswerPanel(d.char, d.trads, d.faceFont, title = "正确答案")
                    }
                    Spacer(Modifier.height(6.dp))
                    ExpandRow(
                        visible = lookedChar != null && lookedTrads.isNotEmpty(),
                        char = lookedChar,
                        trads = lookedTrads,
                        face = d.faceFont
                    )
                }
            } else {
                Spacer(Modifier.height(104.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        // 换题时选项整体淡入淡出（不是硬切）
        Crossfade(targetState = card.id, animationSpec = tween(200), label = "options") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in 0 until 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (col in 0 until 2) {
                        val idx = row * 2 + col
                        OptionCell(
                            modifier = Modifier.weight(1f),
                            text = card.options.getOrNull(idx) ?: "",
                            showCursive = optionShowsCursive(
                                idx, card, s.chosenIndex, answered, flipped, promptCursive
                            ),
                            family = faceFont,
                            state = optionState(idx, card, s.chosenIndex, answered)
                        ) {
                            Feedback.tap()
                            if (!answered) {
                                AppState.answer(idx)
                            } else {
                                flipped = if (idx in flipped) flipped - idx else flipped + idx
                                lookedAt = if (lookedAt == idx) -1 else idx
                            }
                        }
                    }
                }
            }
        }
        }


        Spacer(Modifier.height(20.dp))

        val label = if (answered) "下一字" else "看答案"
        val bg = if (answered) p.good else p.ink
        Box(
            Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(29.dp))
                .background(bg)
                .clickable {
                    Feedback.tap()
                    if (answered) AppState.advance() else AppState.reveal()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = onColor(bg), fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.height(12.dp))
    }
}

/** 面板与追加行共用同一套展开/收起动画，改一处即可 */
private val PanelEnter =
    fadeIn(tween(160)) +
        expandVertically(tween(240), expandFrom = Alignment.Bottom) +
        slideInVertically(tween(240)) { it / 4 }
private val PanelExit =
    fadeOut(tween(120)) +
        shrinkVertically(tween(200), shrinkTowards = Alignment.Bottom) +
        slideOutVertically(tween(200)) { it / 5 }

/** 解析面板要显示的内容，退场动画期间沿用上一份。 */
private data class PanelData(
    val char: String,
    val trads: List<TradVariant>,
    val promptCursive: Boolean,
    val faceFont: FontFamily
)

/** 0=默认 1=正确(绿) 2=选错(红) 3=正在查看 4=变暗 */
/**
 * 某一格该用草书还是楷书。
 * 未答题：题干是草书就用楷书，反之亦然。
 * 答题后：答错的那一格默认翻成另一种字体，一眼看出自己选的是什么写法；
 *        其余格子按点过的状态各翻各的，互不干扰。
 */
private fun optionShowsCursive(
    idx: Int,
    card: Card,
    chosen: Int,
    answered: Boolean,
    flipped: Set<Int>,
    promptCursive: Boolean
): Boolean {
    val base = !promptCursive
    if (!answered) return base
    val wrongPick = idx == chosen && idx != card.correctIndex
    return if (wrongPick.xor(idx in flipped)) promptCursive else base
}

private fun optionState(
    idx: Int, card: Card, chosen: Int, answered: Boolean
): Int {
    if (!answered) return 0
    if (idx == card.correctIndex) return 1
    if (idx == chosen) return 2
    return 4
}

@Composable
private fun OptionCell(
    modifier: Modifier,
    text: String,
    showCursive: Boolean,
    family: FontFamily,
    state: Int,
    onClick: () -> Unit
) {
    val p = Ink.palette
    val bg: Color
    val border: Color
    val width: androidx.compose.ui.unit.Dp
    when (state) {
        1 -> { bg = p.goodSoft; border = p.good; width = 1.8.dp }
        2 -> { bg = p.accentSoft; border = p.accent; width = 1.8.dp }
        3 -> { bg = p.card; border = p.ink2; width = 1.5.dp }
        4 -> { bg = p.card.copy(alpha = 0.55f); border = p.line; width = 1.dp }
        else -> { bg = p.card; border = p.line; width = 1.dp }
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        // clip 放在 clickable 之前：不裁的话点按涟漪会溢出成直角，和卡片圆角对不上
        modifier.height(104.dp)
            .clip(shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        // 背景与边框：只有这一层随选中状态变化（两个小矩形，重绘成本很低）
        Box(
            Modifier.matchParentSize().background(bg, shape)
                .border(width, border, shape)
        )
        Glyph(
            text = text,
            cursive = showCursive,
            size = if (showCursive) 62.sp else 58.sp,
            color = if (state == 4) p.muted else p.ink,
            family = family
        )
    }
}

/**
 * 面板里可展开的一行（点选项时追加的那块）。
 * 收起时必须沿用最后一份内容，否则缩的是空壳，看起来像硬切。
 */
@Composable
private fun ExpandRow(
    visible: Boolean,
    char: String?,
    trads: List<TradVariant>,
    face: FontFamily
) {
    var lastChar by remember { mutableStateOf<String?>(null) }
    var lastTrads by remember { mutableStateOf<List<TradVariant>>(emptyList()) }
    if (char != null && trads.isNotEmpty()) {
        lastChar = char
        lastTrads = trads
    }
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxWidth(),
        enter = PanelEnter,
        exit = PanelExit
    ) {
        val c = lastChar ?: return@AnimatedVisibility
        AnswerPanel(c, lastTrads, face, title = null)
    }
}

/** 正确答案面板里的一个字形格 */
private data class FormCell(
    val text: String,
    val label: String,
    val cursive: Boolean,
    val family: FontFamily?
)

@Composable
private fun AnswerPanel(
    ch: String,
    trads: List<TradVariant>,
    face: FontFamily,
    title: String? = "正确答案"
) {
    val p = Ink.palette
    // 四列定宽：草书 | 楷书 | 繁草N | 繁体N。
    // 多个繁体往下续行时，繁草/繁体始终落在右边两列，不会因为折行居中而错位
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (title != null) {
            Text(title, color = p.accent, fontSize = 11.sp)
            Spacer(Modifier.height(2.dp))
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FormColumn(ch, "草书", true, face, Modifier.weight(1f))
            FormColumn(ch, "楷书", false, null, Modifier.weight(1f))
            TradPair(trads.getOrNull(0))
        }

        // 多个繁体往下续行，右边两列始终对齐在上一行的繁草/繁体下面
        for (i in 1 until trads.size) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
                TradPair(trads[i])
            }
        }
    }
}


/** 一行里的「繁草 + 繁体」两格；没有繁体时占住列位，保持四列对齐 */
@Composable
private fun RowScope.TradPair(v: TradVariant?) {
    if (v == null) {
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.weight(1f))
        return
    }
    val f = AppState.tradFaceOf(v)
    FormColumn(v.text, "繁草", f >= 0, if (f >= 0) cursiveFamily(f) else null, Modifier.weight(1f))
    FormColumn(v.text, "繁体", false, null, Modifier.weight(1f))
}

@Composable
private fun FormColumn(
    text: String,
    label: String,
    cursive: Boolean,
    face: FontFamily?,
    modifier: Modifier = Modifier
) {
    val p = Ink.palette
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Glyph(text, cursive, 46.sp, p.ink, face ?: FontFamily.Default)
        Spacer(Modifier.height(2.dp))
        Text(label, color = p.muted, fontSize = 9.sp)
    }
}



/** 其他字的另一种写法 */

private val PRAISES = listOf(
    "字字有神", "落笔生风", "渐入佳境", "一气呵成",
    "下笔有由", "笔笔生花", "行云流水", "铁画银钩",
    "渐通草法", "一日千里"
)

private var lastPraise: String? = null

private fun nextPraise(): String {
    val pool = PRAISES.filter { it != lastPraise }
    val pick = pool.random()
    lastPraise = pick
    return pick
}

@Composable
private fun FinishScreen(s: StudySession, onExit: () -> Unit) {
    val p = Ink.palette

    val pop = remember { Animatable(0.55f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch {
            pop.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow)
            )
        }
        fade.animateTo(1f, tween(520))
    }

    // 每次结算换一句，且不和上一句重复
    val praise = remember(s) { nextPraise() }
    val rate = if (s.answeredCount == 0) 0
    else (s.firstTryCorrect * 100 / s.answeredCount).coerceIn(0, 100)

    Column(
        Modifier.fillMaxSize().background(p.bg).padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 大字入场
        Box(
            Modifier.fillMaxWidth().height(190.dp),
            contentAlignment = Alignment.Center
        ) {
            Glyph(
                text = "成",
                cursive = true,
                size = 150.sp,
                color = p.ink.copy(alpha = fade.value),
                family = cursiveFamily(AppState.settings.cursiveFace.ordinal)
            )
        }

        Spacer(Modifier.height(10.dp))

        Text(
            if (s.mode == StudyMode.REVIEW) "这一轮复习完了" else "这一组学完了",
            color = p.ink, fontSize = 23.sp, fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(8.dp))
        Text(praise, color = p.accent, fontSize = 14.sp)
        Spacer(Modifier.height(26.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatBox("本组", "${s.total}", "字", p)
            StatBox("答对", "${s.firstTryCorrect}/${s.answeredCount}", "次", p)
            StatBox("正确率", "$rate", "%", p)
        }

        Spacer(Modifier.height(34.dp))

        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp))
                .background(p.ink)
                .clickable {
                    Feedback.tap()
                    AppState.endSession()
                    onExit()
                },
            contentAlignment = Alignment.Center
        ) {
            Text("回到主页", color = onColor(p.ink), fontSize = 15.sp)
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, unit: String, p: Palette) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).background(p.card)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = p.muted, fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = p.accent, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Text(unit, color = p.muted, fontSize = 10.sp)
        }
    }
}
