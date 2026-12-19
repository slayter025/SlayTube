package com.slaytercitytv.slaytube.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slaytercitytv.slaytube.ui.NavDest
import com.slaytercitytv.slaytube.ui.theme.Brand
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Style animacji dolnego paska (wartości zapisywane w ustawieniach) */
object NavAnim {
    const val NOTCH = "notch"   // wcięcie z pływającą kulką
    const val WAVE = "wave"     // fala z wypukłością
    const val PILL = "pill"     // rozciągana pigułka
    const val LINE = "line"     // gumowa kreska z podskokiem
    val all = listOf(NOTCH, WAVE, PILL, LINE)
}

/** Ile pasek wystaje ponad swoją wysokość (kulka). Ten pas jest przezroczysty, pod nim widać treść. */
fun slayBottomBarOverhang(style: String): Dp = if (style == NavAnim.PILL || style == NavAnim.LINE) 0.dp else 30.dp

private val BarHeight = 64.dp
private val Bubble = 48.dp
// inny kolor niż czerwone liczniki, żeby było je widać na kulce
private val BubbleBrush = Brush.linearGradient(listOf(Brand.Pink, Brand.Violet))

@Composable
fun SlayBottomBar(
    dests: List<NavDest>,
    selected: Int,
    onSelect: (Int) -> Unit,
    style: String = NavAnim.NOTCH,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    when (style) {
        NavAnim.PILL, NavAnim.LINE -> FlatBar(dests, selected, onSelect, line = style == NavAnim.LINE, animate, modifier)
        else -> CurveBar(dests, selected, onSelect, bump = style == NavAnim.WAVE, animate, modifier)
    }
}

/** Wcięcie albo wypukłość z kulką, przy zmianie karty kształt płynie po pasku jak fala */
@Composable
private fun CurveBar(
    dests: List<NavDest>,
    selected: Int,
    onSelect: (Int) -> Unit,
    bump: Boolean,
    animate: Boolean,
    modifier: Modifier,
) {
    val overhang = 30.dp
    val dir = if (bump) -1f else 1f
    val depth = if (bump) 18.dp else 30.dp
    val half = if (bump) 44.dp else 40.dp
    val bubbleCenter = if (bump) overhang else overhang - 6.dp

    val barColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val edgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val accent = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.onSurfaceVariant

    // pozycja w "indeksach kart", żeby nie zależeć od szerokości ekranu
    var fromPos by remember { mutableFloatStateOf(selected.toFloat()) }
    var target by remember { mutableIntStateOf(selected) }
    val prog = remember { Animatable(1f) }
    val pop = remember { Animatable(1f) }

    LaunchedEffect(selected, animate) {
        if (!animate) {
            fromPos = selected.toFloat(); target = selected
            prog.snapTo(1f); pop.snapTo(1f)
            return@LaunchedEffect
        }
        if (selected == target && prog.value == 1f) return@LaunchedEffect
        // start z miejsca, w którym fala jest teraz (też gdy ktoś klika w trakcie animacji)
        fromPos += (target - fromPos) * ease(prog.value)
        target = selected
        prog.snapTo(0f)
        prog.animateTo(0.5f, tween(325, easing = LinearEasing))
        pop.snapTo(0f)
        launch { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        prog.animateTo(1f, tween(325, easing = LinearEasing))
        fromPos = target.toFloat()
    }

    val t = prog.value
    val pos = fromPos + (target - fromPos) * ease(t)
    val wave = sin(PI * t).toFloat()
    val depthScale = 1f - 0.6f * wave
    val widthScale = 1f + 0.9f * wave
    val bubbleScale = if (t < 0.5f) 1f - 2f * t else pop.value
    val bubbleIndex = if (t < 0.5f) fromPos.roundToInt().coerceIn(dests.indices) else target

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val y = overhang.toPx()
                val itemW = size.width / dests.size
                val cx = itemW * (pos + 0.5f)
                val w = half.toPx() * widthScale
                val pk = y + dir * depth.toPx() * depthScale
                val a = cx - w
                val b = cx + w
                // górna krawędź osobno, żeby obrysować ją kolorem marki
                val edge = Path().apply {
                    moveTo(0f, y)
                    lineTo(a, y)
                    cubicTo(a + w * .45f, y, cx - w * .55f, pk, cx, pk)
                    cubicTo(cx + w * .55f, pk, b - w * .45f, y, b, y)
                    lineTo(size.width, y)
                }
                val fill = Path().apply {
                    addPath(edge)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(fill, barColor)
                drawPath(edge, edgeColor, style = Stroke(width = 1.5.dp.toPx()))
            }
            .navigationBarsPadding()
    ) {
        val itemW = maxWidth / dests.size
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = overhang)
                .height(BarHeight)
        ) {
            dests.forEachIndexed { i, d ->
                NavItem(d, i == selected, accent, idle, iconTint = idle, iconAlpha = if (i == bubbleIndex) 0f else 1f, topGap = 10.dp) { onSelect(i) }
            }
        }

        val cxDp = itemW * (pos + 0.5f)
        Box(
            Modifier
                .offset { IntOffset((cxDp - Bubble / 2).roundToPx(), (bubbleCenter - Bubble / 2).roundToPx()) }
                .size(Bubble)
                .scale(bubbleScale)
                .background(BubbleBrush, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            BadgeIcon(dests[bubbleIndex], tint = Color.White, onBubble = true)
        }
    }
}

/** Płaski pasek: rozciągana pigułka albo gumowa kreska z podskokiem ikony */
@Composable
private fun FlatBar(
    dests: List<NavDest>,
    selected: Int,
    onSelect: (Int) -> Unit,
    line: Boolean,
    animate: Boolean,
    modifier: Modifier,
) {
    val barColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val edgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
    val accent = MaterialTheme.colorScheme.primary
    val idle = MaterialTheme.colorScheme.onSurfaceVariant
    val pillColor = accent.copy(alpha = 0.2f)

    // lewa i prawa krawędź wskaźnika w "indeksach kart"
    val left = remember { Animatable(selected.toFloat()) }
    val right = remember { Animatable(selected.toFloat()) }
    val hop = remember { Animatable(1f) }
    val ring = remember { Animatable(1f) }

    LaunchedEffect(selected, animate) {
        val s = selected.toFloat()
        if (!animate) {
            left.snapTo(s); right.snapTo(s); hop.snapTo(1f); ring.snapTo(1f)
            return@LaunchedEffect
        }
        if (left.value == s && right.value == s) return@LaunchedEffect
        if (line) {
            launch { hop.snapTo(0f); hop.animateTo(1f, tween(450, easing = LinearEasing)) }
            launch { ring.snapTo(0f); ring.animateTo(1f, tween(500, easing = LinearOutSlowInEasing)) }
        }
        val spec = tween<Float>(200, easing = FastOutSlowInEasing)
        when {
            // najpierw rozciąga się przednia krawędź, potem dociąga tylna
            s >= right.value -> { right.animateTo(s, spec); left.animateTo(s, spec) }
            s <= left.value -> { left.animateTo(s, spec); right.animateTo(s, spec) }
            else -> { launch { left.animateTo(s, spec) }; right.animateTo(s, spec) }
        }
    }

    val iconTop = if (line) 14.dp else 15.dp
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(barColor)
                val itemW = size.width / dests.size
                if (line) {
                    val hw = 14.dp.toPx()
                    val x0 = itemW * (left.value + .5f) - hw
                    val x1 = itemW * (right.value + .5f) + hw
                    drawRoundRect(accent, Offset(x0, 0f), Size(x1 - x0, 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                    val r = ring.value
                    if (r < 1f) {
                        drawCircle(
                            accent.copy(alpha = 0.9f * (1f - r)),
                            radius = 22.dp.toPx() * (0.4f + 1.1f * r),
                            center = Offset(itemW * (selected + .5f), (iconTop + 12.dp).toPx()),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                } else {
                    drawLine(edgeColor, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    val hw = 30.dp.toPx()
                    val x0 = itemW * (left.value + .5f) - hw
                    val x1 = itemW * (right.value + .5f) + hw
                    drawRoundRect(pillColor, Offset(x0, 10.dp.toPx()), Size(x1 - x0, 34.dp.toPx()), CornerRadius(17.dp.toPx()))
                }
            }
            .navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().height(BarHeight + 4.dp)) {
            dests.forEachIndexed { i, d ->
                val on = i == selected
                // podskok: w górę o 8 dp i z powrotem
                val hopY = if (line && on) (-8f * sin(PI * hop.value).toFloat()) else 0f
                NavItem(
                    d, on, accent, idle,
                    iconTint = if (on) accent else idle,
                    topGap = iconTop,
                    iconModifier = Modifier.offset(y = hopY.dp),
                ) { onSelect(i) }
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(
    d: NavDest,
    on: Boolean,
    accent: Color,
    idle: Color,
    iconTint: Color,
    iconAlpha: Float = 1f,
    topGap: Dp,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = on,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(topGap))
        Box(iconModifier.alpha(iconAlpha)) { BadgeIcon(d, tint = iconTint) }
        Spacer(Modifier.height(6.dp))
        Text(
            d.label,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (on) accent else idle,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
private fun BadgeIcon(d: NavDest, tint: Color, onBubble: Boolean = false) {
    if (d.badge > 0) {
        BadgedBox(badge = {
            // na kulce licznik jest biały z kolorową cyfrą, inaczej zlewa się z tłem
            Badge(
                containerColor = if (onBubble) Color.White else d.badgeColor,
                contentColor = if (onBubble) d.badgeColor else Color.White,
            ) { Text(if (d.badge > 99) "99+" else "${d.badge}", fontWeight = if (onBubble) FontWeight.Bold else null) }
        }) { Icon(d.icon, d.label, tint = tint) }
    } else {
        Icon(d.icon, d.label, tint = tint)
    }
}

/** ease-in-out cubic */
private fun ease(t: Float): Float =
    if (t < .5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
