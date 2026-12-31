package com.dparadox.hibiki.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.data.DayStats
import com.dparadox.hibiki.data.StatsSnapshot
import com.dparadox.hibiki.data.StatsStore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Stats page (0.5.60): listening time by day / week / month / year
 * with Digital-Wellbeing-style bars, under a Garden hero card in
 * the same style as the Home hero (gradient, companion pose in
 * Waifu Theme, translucent glass tint so the waifu background
 * still reads behind it — never a heavy opaque block).
 *
 * Counting started with this update; earlier listening was never
 * recorded, and the page says so instead of pretending otherwise.
 */
private enum class StatsRange(val label: String) {
    DAY("Day"), WEEK("Week"), MONTH("Month"), YEAR("Year")
}

private data class StatsBar(
    val label: String,
    val detailLabel: String,
    val audioMs: Long,
    val videoMs: Long,
    val foregroundMs: Long,
    val backgroundMs: Long
) {
    val totalMs: Long get() = audioMs + videoMs
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsSettingsSection() {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf<StatsSnapshot?>(null) }
    var range by remember { mutableStateOf(StatsRange.DAY) }
    LaunchedEffect(Unit) {
        StatsStore.init(context)
        while (true) {
            snapshot = StatsStore.snapshot()
            delay(5_000L)
        }
    }
    val stats = snapshot
    if (stats == null) {
        Text(
            text = "Loading stats...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    GardenHeroCard(stats)
    Spacer(Modifier.height(18.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatsRange.entries.forEach { item ->
            FilterChip(
                selected = range == item,
                onClick = { range = item },
                label = { Text(item.label) }
            )
        }
    }
    Spacer(Modifier.height(14.dp))

    val bars = remember(stats, range) { barsFor(stats, range) }
    var selectedBar by remember(range) { mutableStateOf<Int?>(null) }
    val period = remember(stats, range) { periodTotals(stats, range) }
    StatsCard {
        Text(
            text = when (range) {
                StatsRange.DAY -> "Last 7 days"
                StatsRange.WEEK -> "Last 8 weeks"
                StatsRange.MONTH -> "Last 12 months"
                StatsRange.YEAR -> "By year"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Audio ${formatDuration(period.audioMs)}  ·  " +
                "Video ${formatDuration(period.videoMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        StatsBarChart(bars, selectedBar) { selectedBar = it }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot(MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text("Audio", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(16.dp))
            LegendDot(MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(6.dp))
            Text("Video", style = MaterialTheme.typography.labelMedium)
        }
        val selected = selectedBar?.let { bars.getOrNull(it) }
        if (selected != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = selected.detailLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            StatRow("Total listening", formatDuration(selected.totalMs))
            StatRow("Audio played", formatDuration(selected.audioMs))
            StatRow("Video played", formatDuration(selected.videoMs))
            StatRow("Time in app", formatDuration(selected.foregroundMs))
            StatRow("Background playback", formatDuration(selected.backgroundMs))
        } else {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Tap a bar to see that period in detail.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(Modifier.height(14.dp))

    StatsCard {
        StatRow("Total listening", formatTotalListening(stats.totalListeningMs))
        StatRow("Audio played", formatDuration(stats.totalAudioMs))
        StatRow("Video played", formatDuration(stats.totalVideoMs))
        StatRow("Time in app", formatDuration(stats.totalForegroundMs))
        StatRow("Background playback", formatDuration(stats.totalBackgroundMs))
        val best = stats.mostActiveDay
        if (best != null && best.listeningMs > 0L) {
            StatRow(
                "Most active day",
                "${prettyDate(best.date)} · ${formatDuration(best.listeningMs)}"
            )
        }
    }
    Spacer(Modifier.height(14.dp))

    StatsCard {
        Text(
            text = "Top 5 songs",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        if (stats.topSongs.isEmpty()) {
            Text(
                text = "No songs counted yet. Play something and it will show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            stats.topSongs.forEachIndexed { index, song ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title.ifBlank { "Unknown title" },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (song.artist.isNotBlank()) {
                            Text(
                                text = song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = "${song.playCount} " +
                            (if (song.playCount == 1) "play" else "plays") +
                            " · ${formatDuration(song.listenedMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))

    StatsCard {
        Text(
            text = "Top 5 artists",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        if (stats.topArtists.isEmpty()) {
            Text(
                text = "No artists counted yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            stats.topArtists.forEachIndexed { index, artist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${artist.songCount} " +
                                (if (artist.songCount == 1) {
                                    "song"
                                } else {
                                    "songs"
                                }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${artist.playCount} " +
                            (if (artist.playCount == 1) {
                                "play"
                            } else {
                                "plays"
                            }) +
                            " · ${formatDuration(artist.listenedMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Text(
        text = "Counting started ${prettyDateTime(stats.sinceMs)}. " +
            "Listening from before this update was never recorded, " +
            "so it cannot be added back.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Garden hero card: same recipe as the Home hero card. */
@Composable
private fun GardenHeroCard(stats: StatsSnapshot) {
    val companion = rememberCurrentCompanion()
    // Grow with large accessibility fonts so the total and
    // subline never clip inside the fixed-height card.
    val heroFontScale =
        androidx.compose.ui.platform.LocalDensity.current
            .fontScale.coerceIn(1f, 1.35f)
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(MaterialTheme.colorScheme.primaryContainer)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height((160f * heroFontScale).dp)
            .liquidGlass(RoundedCornerShape(24.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer
                                .copy(alpha = if (LocalWaifuTheme.current) 0.72f else 1f),
                            MaterialTheme.colorScheme.secondaryContainer
                                .copy(alpha = if (LocalWaifuTheme.current) 0.72f else 1f)
                        )
                    )
                )
        ) {
            if (LocalWaifuTheme.current) {
                Image(
                    painter = painterResource(companion.poseRes),
                    contentDescription = companion.name,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(0.42f)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer
                                        .copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.primaryContainer
                                        .copy(alpha = 0.45f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your listening garden",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Every song grows it a little",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                .copy(alpha = 0.85f)
                        )
                    }
                    CompanionFace(
                        character = companion,
                        size = 52.dp,
                        animated = true
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = formatTotalListening(stats.totalListeningMs),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "total listening · " +
                        "${formatDuration(stats.totalForegroundMs)} in app · " +
                        "${formatDuration(stats.totalBackgroundMs)} background",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                        .copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun StatsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = glassCardColor(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ),
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(18.dp)) { content() }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun LegendDot(color: Color) {
    Box(
        modifier = Modifier
            .size(10.dp)
            .background(color, RoundedCornerShape(3.dp))
    )
}

/** Rounded stacked bars, audio under video, wellbeing style. */
@Composable
private fun StatsBarChart(bars: List<StatsBar>, selected: Int?, onSelect: (Int) -> Unit) {
    val audioColor = MaterialTheme.colorScheme.primary
    val videoColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val selectedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
    val maxMs = bars.maxOfOrNull { it.totalMs }?.coerceAtLeast(1L) ?: 1L
    Column {
        Box {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            if (bars.isEmpty()) return@Canvas
            val slot = size.width / bars.size
            val barWidth = (slot * 0.52f).coerceAtMost(34.dp.toPx())
            val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
            bars.forEachIndexed { index, bar ->
                val x = slot * index + (slot - barWidth) / 2f
                // Faint full-height track behind every bar.
                drawRoundRect(
                    color = if (index == selected) selectedTrackColor else trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = radius
                )
                val audioH = size.height * (bar.audioMs.toFloat() / maxMs)
                val videoH = size.height * (bar.videoMs.toFloat() / maxMs)
                if (audioH > 0f) {
                    drawRoundRect(
                        color = audioColor,
                        topLeft = Offset(x, size.height - audioH),
                        size = Size(barWidth, audioH),
                        cornerRadius = radius
                    )
                }
                if (videoH > 0f) {
                    drawRoundRect(
                        color = videoColor,
                        topLeft = Offset(x, size.height - audioH - videoH),
                        size = Size(barWidth, videoH),
                        cornerRadius = radius
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            bars.forEachIndexed { index, _ ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) }
                )
            }
        }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            bars.forEachIndexed { index, bar ->
                Text(
                    text = bar.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (index == selected) FontWeight.Bold else null,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

private data class PeriodTotals(val audioMs: Long, val videoMs: Long)

private fun barsFor(stats: StatsSnapshot, range: StatsRange): List<StatsBar> {
    val byDate = stats.days.associateBy { it.date }
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun dayAt(cal: Calendar): DayStats? = byDate[dayFmt.format(cal.time)]
    return when (range) {
        StatsRange.DAY -> (6 downTo 0).map { ago ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -ago)
            val d = dayAt(cal)
            StatsBar(
                label = SimpleDateFormat("EEE", Locale.US).format(cal.time),
                detailLabel = SimpleDateFormat("EEEE, d MMM yyyy", Locale.US)
                    .format(cal.time),
                audioMs = d?.audioMs ?: 0L,
                videoMs = d?.videoMs ?: 0L,
                foregroundMs = d?.foregroundMs ?: 0L,
                backgroundMs = d?.backgroundMs ?: 0L
            )
        }
        StatsRange.WEEK -> (7 downTo 0).map { weeksAgo ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.WEEK_OF_YEAR, -weeksAgo)
            // Monday-start week containing that day.
            val shift = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            cal.add(Calendar.DAY_OF_YEAR, -shift)
            var audio = 0L
            var video = 0L
            var foreground = 0L
            var background = 0L
            val weekStart = cal.time
            repeat(7) {
                val d = dayAt(cal)
                audio += d?.audioMs ?: 0L
                video += d?.videoMs ?: 0L
                foreground += d?.foregroundMs ?: 0L
                background += d?.backgroundMs ?: 0L
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val weekEnd = cal.time
            StatsBar(
                label = SimpleDateFormat("d MMM", Locale.US).format(weekStart),
                detailLabel = "Week of " +
                    SimpleDateFormat("d MMM", Locale.US).format(weekStart) +
                    " - " +
                    SimpleDateFormat("d MMM yyyy", Locale.US).format(weekEnd),
                audioMs = audio,
                videoMs = video,
                foregroundMs = foreground,
                backgroundMs = background
            )
        }
        StatsRange.MONTH -> (11 downTo 0).map { monthsAgo ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.MONTH, -monthsAgo)
            val prefix = SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
            val inMonth = stats.days.filter { it.date.startsWith(prefix) }
            StatsBar(
                label = SimpleDateFormat("MMM", Locale.US).format(cal.time),
                detailLabel = SimpleDateFormat("MMMM yyyy", Locale.US)
                    .format(cal.time),
                audioMs = inMonth.sumOf { it.audioMs },
                videoMs = inMonth.sumOf { it.videoMs },
                foregroundMs = inMonth.sumOf { it.foregroundMs },
                backgroundMs = inMonth.sumOf { it.backgroundMs }
            )
        }
        StatsRange.YEAR -> {
            val years = stats.days.map { it.date.take(4) }.distinct().sorted()
            val shown = if (years.isEmpty()) {
                listOf(SimpleDateFormat("yyyy", Locale.US).format(Date()))
            } else {
                years
            }
            shown.map { year ->
                val inYear = stats.days.filter { it.date.startsWith(year) }
                StatsBar(
                    label = year,
                    detailLabel = "Year $year",
                    audioMs = inYear.sumOf { it.audioMs },
                    videoMs = inYear.sumOf { it.videoMs },
                    foregroundMs = inYear.sumOf { it.foregroundMs },
                    backgroundMs = inYear.sumOf { it.backgroundMs }
                )
            }
        }
    }
}

private fun periodTotals(stats: StatsSnapshot, range: StatsRange): PeriodTotals {
    val bars = barsFor(stats, range)
    return PeriodTotals(
        audioMs = bars.sumOf { it.audioMs },
        videoMs = bars.sumOf { it.videoMs }
    )
}

/** "45 min", "3.5 h", "2 d 4 h" for the big total. */
private fun formatTotalListening(ms: Long): String {
    if (ms < 60_000L) return "0 min"
    val totalMinutes = ms / 60_000L
    if (totalMinutes < 60L) return "$totalMinutes min"
    val hours = totalMinutes / 60L
    if (hours < 48L) {
        val tenth = (totalMinutes % 60L) * 10L / 60L
        return if (tenth == 0L) "$hours h" else "$hours.$tenth h"
    }
    val days = hours / 24L
    val restHours = hours % 24L
    return if (restHours == 0L) "$days days" else "$days d $restHours h"
}

private fun formatDuration(ms: Long): String {
    if (ms < 60_000L) return "0 min"
    val totalMinutes = ms / 60_000L
    if (totalMinutes < 60L) return "$totalMinutes min"
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (minutes == 0L) "$hours h" else "$hours h $minutes min"
}

private fun prettyDate(dateKey: String): String = try {
    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)
    if (parsed == null) dateKey
    else SimpleDateFormat("d MMM yyyy", Locale.US).format(parsed)
} catch (e: Exception) {
    dateKey
}

private fun prettyDateTime(ms: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(ms))
