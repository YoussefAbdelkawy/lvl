package lvl.feature.train

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import lvl.core.designsystem.LvlColors
import lvl.core.designsystem.glow
import lvl.core.model.BodyGroup
import lvl.core.model.Exercise

/** What one card shows. [exercise] is null when nothing in the library fits what was said. */
internal data class CardFace(val exercise: Exercise?, val said: String, val sets: String, val sure: Boolean)

/** The sealed pack. Tapping it tears the top off, then [onOpened] brings the cards. */
@Composable
internal fun ExercisePack(count: Int, onOpened: () -> Unit, modifier: Modifier = Modifier) {
    val tear = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val label = if (count == 1) "1 exercise" else "$count exercises"
    fun open() {
        if (tear.isRunning || tear.value > 0f) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            tear.animateTo(1f, tween(750, easing = LinearEasing))
            onOpened()
        }
    }
    Column(modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(
            Modifier.width(236.dp).height(340.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null) { open() }
                .clearAndSetSemantics {
                    contentDescription = "Card pack, $label. Open it"
                    role = Role.Button
                    onClick { open(); true }
                },
        ) {
            val t = tear.value
            // The light inside grows as the top comes off.
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    Brush.radialGradient(listOf(LvlColors.Text.copy(alpha = 0.9f * t), LvlColors.Accent.copy(alpha = 0.5f * t), Color.Transparent), radius = size.width * (0.4f + t)),
                    radius = size.width * (0.4f + t), center = center.copy(y = size.height * 0.2f),
                )
            }
            Column(Modifier.fillMaxSize()) {
                Canvas(
                    Modifier.fillMaxWidth().height(48.dp).graphicsLayer {
                        translationY = -140.dp.toPx() * t
                        translationX = 70.dp.toPx() * t
                        rotationZ = 28f * t
                        alpha = 1f - t * t
                    },
                ) { foil(top = true) }
                Box(
                    Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                        val fall = ((t - 0.5f) * 2f).coerceIn(0f, 1f)
                        translationY = 120.dp.toPx() * fall * fall
                        alpha = 1f - fall
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) { foil(top = false) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Emblem(LvlColors.Accent, Modifier.size(112.dp))
                        Text("YOUR WORKOUT", style = MaterialTheme.typography.titleLarge, color = LvlColors.Text)
                        Text(label, style = MaterialTheme.typography.titleMedium, color = LvlColors.Accent)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(if (tear.value == 0f) "Tap the pack to open it" else "", color = LvlColors.Muted)
    }
}

/** The wrapper: a dark sheen with a crimped edge at the top (the part that tears off) or at the bottom. */
private fun DrawScope.foil(top: Boolean) {
    val tooth = size.width / 18
    val path = Path().apply {
        if (top) {
            moveTo(0f, size.height)
            lineTo(0f, tooth)
            for (i in 0 until 18) { lineTo(tooth * (i + 0.5f), 0f); lineTo(tooth * (i + 1), tooth) }
            lineTo(size.width, size.height)
        } else {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - tooth)
            for (i in 17 downTo 0) { lineTo(tooth * (i + 0.5f), size.height); lineTo(tooth * i, size.height - tooth) }
        }
        close()
    }
    val sheen = if (top) listOf(LvlColors.Line, LvlColors.Accent.copy(alpha = 0.55f), LvlColors.Line)
    else listOf(LvlColors.Panel, LvlColors.Line, LvlColors.Panel, LvlColors.Line.copy(alpha = 0.8f))
    drawPath(path, LvlColors.Panel)
    drawPath(path, Brush.linearGradient(sheen))
    drawPath(path, LvlColors.Accent.copy(alpha = 0.6f), style = Stroke(1.5.dp.toPx()))
}

/**
 * The cards, one at a time. Each turns over the first time it comes to the middle. [revealed] holds the cards already
 * turned, so going back, or returning from the exercise list, doesn't replay it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExerciseCardDeck(
    cards: List<CardFace>,
    state: PagerState,
    revealed: Set<Int>,
    onRevealed: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(state, modifier, contentPadding = PaddingValues(horizontal = 44.dp), pageSpacing = 16.dp) { page ->
        val card = cards.getOrNull(page) ?: return@HorizontalPager
        val current = state.settledPage == page
        Box(Modifier.fillMaxSize().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            FlipCard(card, current, page in revealed, { onRevealed(page) }, { onEdit(page) }, Modifier.widthIn(max = 340.dp).heightIn(max = 540.dp).fillMaxSize())
        }
    }
}

@Composable
private fun FlipCard(card: CardFace, current: Boolean, revealed: Boolean, onRevealed: () -> Unit, onEdit: () -> Unit, modifier: Modifier) {
    val turn = remember { Animatable(if (revealed) 0f else 180f) }
    val haptics = LocalHapticFeedback.current
    var turned by remember { mutableStateOf(revealed) }
    LaunchedEffect(current) {
        if (!current || turned) return@LaunchedEffect
        turned = true
        turn.animateTo(0f, tween(520, delayMillis = 120, easing = FastOutSlowInEasing))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onRevealed()
    }
    // Swiping away in mid-turn finishes the turn instead of leaving the card on its edge.
    LaunchedEffect(current, turned) {
        if (!current && turned && turn.value != 0f) { turn.snapTo(0f); onRevealed() }
    }
    val color = cardColor(card)
    Box(
        modifier.graphicsLayer {
            rotationY = turn.value
            cameraDistance = 14f * density
        }.then(if (current) Modifier.glow(color, CARD_CORNER) else Modifier),
    ) {
        if (turn.value > 90f) CardBack(Modifier.fillMaxSize()) else CardFront(card, color, playing = current && turn.value == 0f, onEdit, Modifier.fillMaxSize())
    }
}

@Composable
private fun CardBack(modifier: Modifier) {
    Surface(modifier, shape = CardShape, color = LvlColors.Panel, border = BorderStroke(1.dp, LvlColors.Accent)) {
        Box(Modifier.background(Brush.radialGradient(listOf(LvlColors.Line, LvlColors.Panel))), contentAlignment = Alignment.Center) {
            Emblem(LvlColors.Accent, Modifier.size(96.dp))
        }
    }
}

@Composable
private fun CardFront(card: CardFace, color: Color, playing: Boolean, onEdit: () -> Unit, modifier: Modifier) {
    val name = card.exercise?.name ?: "No match yet"
    Surface(modifier, shape = CardShape, color = LvlColors.Panel, border = BorderStroke(1.dp, color)) {
        Column {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                CardArt(card.exercise, color, playing, Modifier.fillMaxSize())
                Text(
                    (card.exercise?.primary?.firstOrNull()?.group?.label ?: "Unknown").uppercase(),
                    Modifier.padding(16.dp).background(LvlColors.Background.copy(alpha = 0.8f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = color,
                )
                Surface(
                    onEdit, Modifier.align(Alignment.TopEnd).padding(10.dp).size(48.dp),
                    shape = CircleShape, color = LvlColors.Background, border = BorderStroke(1.5.dp, color),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Edit, "Edit $name", tint = color, modifier = Modifier.size(22.dp)) }
                }
            }
            // Scrolls rather than cuts off when the user's text size is very large.
            Column(
                Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!card.sure) Text(
                    if (card.exercise == null) "Tap the pencil to pick the exercise" else "Closest match. Is it right?",
                    style = MaterialTheme.typography.labelLarge, color = if (card.exercise == null) LvlColors.Red else LvlColors.Gold,
                )
                Text(name, style = MaterialTheme.typography.headlineMedium)
                Text(card.sets, style = MaterialTheme.typography.titleLarge, color = color)
                Text("You said: “${card.said}”", style = MaterialTheme.typography.bodySmall, color = LvlColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The picture part of a card. */
@Composable
private fun CardArt(exercise: Exercise?, color: Color, playing: Boolean, modifier: Modifier) {
    Box(
        modifier.background(Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), LvlColors.Panel))),
        contentAlignment = Alignment.Center,
    ) {
        if (exercise == null) Text("?", style = MaterialTheme.typography.displayLarge, color = color, textAlign = TextAlign.Center)
        else CardPicture(exercise, playing, Modifier.fillMaxSize()) { Emblem(color, Modifier.size(120.dp)) }
    }
}

/** A dumbbell inside the System's diamond, drawn in code like the rest of the game art. */
@Composable
private fun Emblem(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val diamond = Path().apply { moveTo(w / 2, 0f); lineTo(w, h / 2); lineTo(w / 2, h); lineTo(0f, h / 2); close() }
        drawPath(diamond, color.copy(alpha = 0.12f))
        drawPath(diamond, color, style = Stroke(w * 0.02f))
        fun bar(cx: Float, half: Float, thick: Float) = drawRoundRect(
            color, topLeft = Offset(w * (cx - thick / 2), h * (0.5f - half)),
            size = Size(w * thick, h * half * 2),
            cornerRadius = CornerRadius(w * 0.02f),
        )
        bar(0.5f, 0.025f, 0.34f)
        bar(0.35f, 0.15f, 0.07f)
        bar(0.65f, 0.15f, 0.07f)
        bar(0.27f, 0.095f, 0.055f)
        bar(0.73f, 0.095f, 0.055f)
    }
}

private fun cardColor(card: CardFace): Color = when (card.exercise?.primary?.firstOrNull()?.group) {
    BodyGroup.CHEST, BodyGroup.SHOULDERS -> LvlColors.Accent
    BodyGroup.BACK, BodyGroup.ARMS -> LvlColors.Green
    BodyGroup.LEGS, BodyGroup.CORE -> LvlColors.Gold
    null -> if (card.exercise == null) LvlColors.Red else LvlColors.Accent
}

private val CARD_CORNER = 20.dp
private val CardShape = RoundedCornerShape(CARD_CORNER)
