package io.github.expressivevulcan.ui.today

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.ui.components.pressScale
import io.github.expressivevulcan.ui.components.trackBounds
import io.github.expressivevulcan.ui.format.lessonStatusLine
import io.github.expressivevulcan.ui.format.lessonTime
import io.github.expressivevulcan.ui.format.weekdayName
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import io.github.expressivevulcan.ui.theme.fine
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

private val BadgeSize = 72.dp

/** What the badge turns through while a lesson is on. All of them leave a number room in the middle. */
private val LIVE_SHAPES = listOf(
    MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Cookie7Sided, MaterialShapes.SoftBurst, MaterialShapes.Cookie12Sided,
)
private const val SHAPE_MILLIS = 3_500L
private const val SHAPE_TURN = 40f

/** The lesson and its words, which fade as one when another lesson takes over. */
private data class Shown(val hero: TodayHero, val lesson: LessonEntity?, val date: LocalDate)

/** What is on now or comes next, with the day's lucky number. It sits on the page itself, as tall as its words need. */
@Composable
internal fun NextLesson(state: TodayUiState, onOpen: (LessonEntity, Rect) -> Unit, modifier: Modifier = Modifier) {
    val hero = state.hero
    val lesson = when (hero) {
        is TodayHero.Current -> hero.lesson
        is TodayHero.Next -> hero.lesson
        is TodayHero.Finished -> hero.next
        is TodayHero.NoLessons -> hero.next
        is TodayHero.Holiday -> hero.next
        TodayHero.Empty -> null
    }
    val source = remember { MutableInteractionSource() }
    val bounds = remember { mutableStateOf(Rect.Zero) }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .pressScale(source)
            .trackBounds(bounds)
            .then(if (lesson != null) Modifier.clickable(source, null) { onOpen(lesson, bounds.value) } else Modifier)
            .testTag("next_lesson")
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (lesson != null) LessonBadge(lesson, live = hero is TodayHero.Current)
            AnimatedContent(
                targetState = Shown(hero, lesson, state.date),
                contentKey = { Triple(it.hero::class, it.lesson?.id, it.date) },
                transitionSpec = {
                    fadeIn(AppSpring.stackFade()) togetherWith fadeOut(AppSpring.stackFade()) using SizeTransform(clip = false) { _, _ -> AppSpring.view() }
                },
                modifier = Modifier.weight(1f),
                label = "lesson",
            ) { shown -> LessonWords(shown, state) }
        }
        val part = (hero as? TodayHero.Current)?.let { lessonProgress(it.lesson, state.now) }
        // Held while it closes, so it doesn't empty on the way out.
        var last by remember { mutableFloatStateOf(0f) }
        if (part != null) SideEffect { last = part }
        AnimatedVisibility(
            visible = part != null,
            enter = fadeIn(AppSpring.stackFade()) + expandVertically(AppSpring.view()),
            exit = fadeOut(AppSpring.stackFade()) + shrinkVertically(AppSpring.popAway()),
        ) {
            LinearWavyProgressIndicator(progress = { part ?: last }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LessonWords(shown: Shown, state: TodayUiState) {
    val scheme = MaterialTheme.colorScheme
    val (hero, lesson) = shown
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (lesson != null) {
            Text(
                text = if (hero is TodayHero.Current) stringResource(R.string.today_now)
                    else stringResource(R.string.today_next_class, weekdayName(lesson.date)),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
            // No line limit: school names run long, and a cut one is no use to anybody.
            Text(
                text = lesson.subjectName.orEmpty(),
                style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading, hyphens = Hyphens.Auto),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        } else {
            val day = capitalisedWeekday(shown.date)
            Text(
                text = when (hero) {
                    is TodayHero.Finished -> stringResource(R.string.today_finished, day)
                    TodayHero.Empty -> stringResource(R.string.today_empty)
                    else -> stringResource(R.string.today_no_lessons, day)
                },
                style = if (hero == TodayHero.Empty) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
            )
        }
        val time = lesson?.let { lessonTime(it.startTime, it.endTime) }
        val room = lesson?.room?.takeIf { it.isNotBlank() }
        val change = lesson?.let { lessonStatusLine(it) }
        if (time != null || room != null || change != null || state.luckyNumber != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                time?.let { Fact(R.drawable.ic_schedule, it) }
                room?.let { Fact(R.drawable.ic_door, it) }
                change?.let { Fact(R.drawable.ic_sync, it, scheme.error) }
                state.luckyNumber?.let { LuckyNumber(it, state.isLucky) }
            }
        }
    }
}

/** How much of [lesson] has gone by, or null without both its times. */
internal fun lessonProgress(lesson: LessonEntity, now: LocalDateTime): Float? {
    val start = lesson.startTime?.let(lesson.date::atTime) ?: return null
    val end = lesson.endTime?.let(lesson.date::atTime)?.takeIf { it > start } ?: return null
    return (Duration.between(start, now).seconds.toFloat() / Duration.between(start, end).seconds).coerceIn(0f, 1f)
}

/**
 * The lesson's number in the day. Something that isn't a lesson has none, so it gets an icon. While the lesson is
 * [live] the badge springs from one shape to the next every few seconds, and a new lesson makes it jump once.
 */
@Composable
private fun LessonBadge(lesson: LessonEntity, live: Boolean) {
    val scheme = MaterialTheme.colorScheme
    var step by remember { mutableIntStateOf(0) }
    val turn = remember { Animatable(0f) }
    val spring = AppSpring.pop<Float>().fine()
    var seen by remember { mutableStateOf(lesson.id) }
    LaunchedEffect(live, lesson.id) {
        suspend fun next(target: Int) {
            step = target
            turn.animateTo(target.toFloat(), spring)
        }
        if (seen != lesson.id) {
            seen = lesson.id
            next(step + 1)
        }
        while (live) {
            delay(SHAPE_MILLIS)
            next(step + 1)
        }
        // At rest it is always the same shape.
        if (step % LIVE_SHAPES.size != 0) next((step / LIVE_SHAPES.size + 1) * LIVE_SHAPES.size)
    }
    val morphs = remember { LIVE_SHAPES.indices.map { Morph(LIVE_SHAPES[it], LIVE_SHAPES[(it + 1) % LIVE_SHAPES.size]) } }
    val path = remember { Path() }
    val color = scheme.primary
    Box(
        Modifier.size(BadgeSize).drawBehind {
            // Read against the step it is heading for, so the bounce at the end stays within one pair of shapes.
            val from = (step - 1).coerceAtLeast(0)
            val part = turn.value - from
            morphs[from % morphs.size].toPath(part.coerceAtLeast(0f), path)
            rotate(turn.value * SHAPE_TURN) {
                scale(size.width, size.height, pivot = Offset.Zero) { drawPath(path, color) }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            lesson.position,
            transitionSpec = { fadeIn(AppSpring.stackFade()) togetherWith fadeOut(AppSpring.stackFade()) using null },
            contentAlignment = Alignment.Center,
            label = "number",
        ) { number ->
            if (number > 0) {
                Text(number.toString(), color = scheme.onPrimary, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
            } else {
                Icon(painterResource(R.drawable.ic_event_note), null, Modifier.size(32.dp), scheme.onPrimary)
            }
        }
    }
}

@Composable
private fun Fact(@DrawableRes icon: Int, text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), color)
        Text(text, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun LuckyNumber(number: Int, mine: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val lucky = LocalAppTokens.current.attendancePresent
    val color = if (mine) lucky else scheme.onSurfaceVariant
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("lucky_number"),
    ) {
        Box(
            Modifier.size(28.dp).background(if (mine) lucky else scheme.secondaryContainer, MaterialShapes.Clover4Leaf.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (mine) scheme.surface else scheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
        Text(stringResource(if (mine) R.string.today_lucky_yours else R.string.today_lucky_number), style = MaterialTheme.typography.titleSmall, color = color)
    }
}
