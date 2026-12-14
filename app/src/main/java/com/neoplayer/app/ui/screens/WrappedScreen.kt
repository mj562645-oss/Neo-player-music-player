package com.neoplayer.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.ui.components.NeoAlbumArtwork
import com.neoplayer.app.ui.theme.AmbientChromaticCanvas
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.autoInk
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.wrapped.WrappedSummary

/**
 * Neo Wrapped: the year in listening, as a tappable story.
 *
 * Deliberately not a list of charts — Stats already does that. This is one idea per screen, read at a
 * glance, in the same glass language as the rest of the player.
 *
 * Every number here comes from [WrappedSummary], which is unit-tested, so a slide can never claim
 * something the listening history does not support.
 */
@Composable
fun WrappedScreen(
    summary: WrappedSummary,
    onBack: () -> Unit
) {
    val neo = LocalNeoTheme.current
    val metrics = LocalScreenMetrics.current
    val slides = remember(summary) { wrappedSlides(summary) }
    val pagerState = rememberPagerState(pageCount = { slides.size })

    // Ambient backdrop keyed to the player's own chameleon colours, so Wrapped still looks like Neo.
    Box(modifier = Modifier.fillMaxSize()) {
        AmbientChromaticCanvas(modifier = Modifier.fillMaxSize(), artworkUri = summary.topTrackArtworkUri)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = metrics.gutter, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .liquidGlass(shape = CircleShape, borderWidth = 1.1.dp, elevated = true)
                        .clickable(onClick = onBack)
                        .testTag("wrapped_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close Wrapped",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Neo Wrapped",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = summary.year.toString(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            if (summary.isEmpty) {
                WrappedEmptyState(
                    summary = summary,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    pageSpacing = 12.dp
                ) { page ->
                    WrappedSlideCard(
                        slide = slides[page],
                        accent = neo.activeAccent,
                        secondary = neo.palette.secondary
                    )
                }

                // Progress: one pip per slide, so the shape of the story is visible.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    slides.indices.forEach { index ->
                        val selected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .size(width = if (selected) 18.dp else 6.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) neo.activeAccent
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
                                )
                        )
                    }
                }
            }
        }
    }
}

/** One line of the story. */
internal data class WrappedSlide(
    val eyebrow: String,
    val headline: String,
    val detail: String?,
    val bigNumber: String?,
    val artworkUri: String? = null
)

/**
 * Turns a summary into slides.
 *
 * Kept separate from the composable so the wording can be tested without a device: the numbers and
 * the sentences that describe them have to stay in step.
 */
internal fun wrappedSlides(summary: WrappedSummary): List<WrappedSlide> {
    val slides = mutableListOf<WrappedSlide>()

    slides += WrappedSlide(
        eyebrow = "Your ${summary.year} in music",
        headline = "You listened for",
        detail = "Across ${summary.plays} plays of ${summary.uniqueTracks} different songs.",
        bigNumber = formatMinutes(summary.totalMinutes)
    )

    summary.topArtist?.let { artist ->
        slides += WrappedSlide(
            eyebrow = "Top artist",
            headline = artist,
            detail = "${formatMinutes(summary.topArtistMinutes)} together. One of ${summary.uniqueArtists} artists you played.",
            bigNumber = null
        )
    }

    summary.topTrackTitle?.let { title ->
        slides += WrappedSlide(
            eyebrow = "On repeat",
            headline = title,
            detail = summary.topTrackArtist?.let { "$it · ${formatMinutes(summary.topTrackMinutes)}" },
            bigNumber = null,
            artworkUri = summary.topTrackArtworkUri
        )
    }

    summary.topGenre?.let { genre ->
        slides += WrappedSlide(
            eyebrow = "Your sound",
            headline = genre,
            detail = "${summary.topGenrePercent}% of everything you listened to.",
            bigNumber = "${summary.topGenrePercent}%"
        )
    }

    summary.favouriteTimeOfDay?.let { time ->
        slides += WrappedSlide(
            eyebrow = "Your hours",
            headline = "You listen most in the",
            detail = if (summary.busiestDay != null) {
                "Your biggest day was ${summary.busiestDay}, with ${formatMinutes(summary.busiestDayMinutes)}."
            } else null,
            bigNumber = time
        )
    }

    if (summary.longestStreakDays > 1) {
        slides += WrappedSlide(
            eyebrow = "The streak",
            headline = "Days in a row with music",
            detail = if (summary.longestStreakDays >= 7) {
                "That is a habit, not a phase."
            } else {
                "Not bad at all."
            },
            bigNumber = summary.longestStreakDays.toString()
        )
    }

    slides += WrappedSlide(
        eyebrow = "That was ${summary.year}",
        headline = "Same time next year?",
        detail = "Your listening stays on this device. Neo only counts what you actually played.",
        bigNumber = null
    )

    return slides
}

/** "41 min", "2 h 05", "12 h" — short enough for a headline, precise enough to trust. */
internal fun formatMinutes(totalMinutes: Int): String {
    if (totalMinutes < 60) return "$totalMinutes min"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0) "$hours h" else "$hours h ${minutes.toString().padStart(2, '0')}"
}

@Composable
private fun WrappedSlideCard(
    slide: WrappedSlide,
    accent: Color,
    secondary: Color
) {
    // A gentle grow-in per page so swiping feels alive without being a slideshow.
    val appear by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 520),
        label = "wrappedAppear"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp)
            .liquidGlass(shape = RoundedCornerShape(28.dp), highlightBorder = true, elevated = true)
            .padding(horizontal = 22.dp, vertical = 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = slide.eyebrow.uppercase(),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                color = accent.copy(alpha = 0.92f),
                textAlign = TextAlign.Center
            )

            if (slide.artworkUri != null) {
                Spacer(Modifier.height(22.dp))
                NeoAlbumArtwork(
                    artworkUri = slide.artworkUri,
                    seed = slide.headline,
                    modifier = Modifier
                        .size(148.dp)
                        .clip(RoundedCornerShape(20.dp)),
                    cornerRadius = 20.dp
                )
            }

            Spacer(Modifier.height(18.dp))

            if (slide.bigNumber != null) {
                Text(
                    text = slide.bigNumber,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 58.sp,
                    color = MaterialTheme.colorScheme.autoInk,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
            }

            Text(
                text = slide.headline,
                fontSize = if (slide.bigNumber != null) 19.sp else 27.sp,
                fontWeight = if (slide.bigNumber != null) FontWeight.Medium else FontWeight.ExtraBold,
                lineHeight = if (slide.bigNumber != null) 26.sp else 33.sp,
                color = MaterialTheme.colorScheme.autoInk,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            slide.detail?.let { detail ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = detail,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(18.dp))

            // A thin accent rule anchors the card; it also keeps very short slides from floating.
            Box(
                modifier = Modifier
                    .width((72 * appear).dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(accent, secondary)))
            )
        }
    }
}

@Composable
private fun WrappedEmptyState(
    summary: WrappedSummary,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .liquidGlass(shape = RoundedCornerShape(24.dp))
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Not enough listening yet",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.autoInk,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Wrapped needs at least ${WrappedSummary.MIN_PLAYS_FOR_STORY} plays in ${summary.year}. " +
                    "You have ${summary.plays}. Play a few songs and come back.",
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

