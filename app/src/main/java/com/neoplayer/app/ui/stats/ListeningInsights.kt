package com.neoplayer.app.ui.stats

import com.neoplayer.app.data.local.ListeningHistoryEntity

/**
 * A year (or any window) of listening distilled into the handful of facts listening insights need.
 *
 * This is computed from `ListeningHistoryEntity` rather than from play counts, so a track you played
 * ten times for twenty seconds each does not beat one you listened to all the way through. Every
 * field is derived here and nowhere else, which keeps the listening insights and the tests honest about
 * what the numbers mean.
 */
data class ListeningInsights(
    val year: Int,
    val plays: Int,
    val totalMinutes: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    /** Most-played artist, by time listened. */
    val topArtist: String?,
    val topArtistMinutes: Int,
    /** Most-played track, by time listened. */
    val topTrackTitle: String?,
    val topTrackArtist: String?,
    val topTrackArtworkUri: String?,
    val topTrackMinutes: Int,
    /** The genre that took the most minutes, with its share of the total. */
    val topGenre: String?,
    val topGenrePercent: Int,
    /** The three-hour window of the day with the most listening, as a label like "evening". */
    val favouriteTimeOfDay: String?,
    /** Consecutive days with at least one play, ending on the most recent listening day. */
    val longestStreakDays: Int,
    /** The day with the most minutes, formatted like "12 March". */
    val busiestDay: String?,
    val busiestDayMinutes: Int,
    /** Total distinct artists discovered in the window (first-ever listen falls inside it). */
    val newArtists: Int,
    /** True when there is not yet enough listening to infer trends. */
    val isEmpty: Boolean
) {
    companion object {
        /** Below this, the numbers are noise: a couple of preview plays is not a listening report. */
        const val MIN_PLAYS_FOR_INSIGHTS = 5

        private const val MINUTE_MS = 60_000L
        private const val DAY_MS = 86_400_000L

        /**
         * Builds the summary for [year], or for everything if [year] is null.
         *
         * [history] is expected in any order; it is sorted here. [allHistory] (if given) is used only
         * to tell which artists were genuinely *new* this year, by looking for listens before the
         * window.
         */
        fun build(
            history: List<ListeningHistoryEntity>,
            year: Int?,
            allHistory: List<ListeningHistoryEntity>? = null,
            nowMillis: Long = System.currentTimeMillis()
        ): ListeningInsights {
            val window = if (year == null) {
                history
            } else {
                history.filter { yearOf(it.playedAt) == year }
            }

            if (window.isEmpty()) {
                return empty(year ?: yearOf(nowMillis))
            }

            val plays = window.size
            val totalMs = window.sumOf { it.durationListenedMs }
            val totalMinutes = (totalMs / MINUTE_MS).toInt()

            val byArtist = window.groupBy { it.artistName.ifBlank { "Unknown Artist" } }
            val artistMinutes = byArtist.entries
                .sortedByDescending { e -> e.value.sumOf { it.durationListenedMs } }
            val topArtistEntry = artistMinutes.firstOrNull()

            // Group by title+artist: the same song can arrive as two rows if a file was re-imported.
            val byTrack = window.groupBy { it.trackTitle to it.artistName }
            val topTrackEntry = byTrack.entries
                .sortedByDescending { e -> e.value.sumOf { it.durationListenedMs } }
                .firstOrNull()

            val byGenre = window.groupBy { it.genre.ifBlank { "Other" } }
                .entries
                .sortedByDescending { e -> e.value.sumOf { it.durationListenedMs } }
            val topGenreEntry = byGenre.firstOrNull()
            val topGenrePercent = if (totalMs > 0 && topGenreEntry != null) {
                ((topGenreEntry.value.sumOf { it.durationListenedMs } * 100) / totalMs).toInt()
            } else 0

            val hours = IntArray(24)
            window.forEach { hours[hourOf(it.playedAt)] += 1 }
            // Four-hour buckets: night, morning, afternoon, evening, night again.
            val buckets = listOf(
                "late night" to (0..3),
                "early morning" to (4..7),
                "morning" to (8..11),
                "afternoon" to (12..15),
                "evening" to (16..19),
                "night" to (20..23)
            )
            val favouriteTime = buckets.maxByOrNull { (_, range) -> range.sumOf { hours[it] } }?.first

            val days = window.map { dayOf(it.playedAt) }.toSortedSet()
            val busiestDayEpoch = window.groupBy { dayOf(it.playedAt) }
                .maxByOrNull { e -> e.value.sumOf { it.durationListenedMs } }?.key
            val busiestMinutes = busiestDayEpoch?.let { day ->
                (window.filter { dayOf(it.playedAt) == day }.sumOf { it.durationListenedMs } / MINUTE_MS).toInt()
            } ?: 0

            val priorArtists = if (allHistory != null && year != null) {
                allHistory.filter { yearOf(it.playedAt) < year }.map { it.artistName }.toSet()
            } else {
                emptySet()
            }
            val newArtistCount = if (allHistory != null && year != null) {
                byArtist.keys.count { it !in priorArtists }
            } else {
                byArtist.size
            }

            return ListeningInsights(
                year = year ?: yearOf(nowMillis),
                plays = plays,
                totalMinutes = totalMinutes,
                uniqueTracks = byTrack.size,
                uniqueArtists = byArtist.size,
                topArtist = topArtistEntry?.key,
                topArtistMinutes = topArtistEntry?.let {
                    (it.value.sumOf { e -> e.durationListenedMs } / MINUTE_MS).toInt()
                } ?: 0,
                topTrackTitle = topTrackEntry?.key?.first,
                topTrackArtist = topTrackEntry?.key?.second,
                topTrackArtworkUri = topTrackEntry?.value?.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                topTrackMinutes = topTrackEntry?.let {
                    (it.value.sumOf { e -> e.durationListenedMs } / MINUTE_MS).toInt()
                } ?: 0,
                topGenre = topGenreEntry?.key,
                topGenrePercent = topGenrePercent,
                favouriteTimeOfDay = if (plays >= MIN_PLAYS_FOR_INSIGHTS) favouriteTime else null,
                longestStreakDays = longestStreak(days),
                busiestDay = busiestDayEpoch?.let { formatDay(it) },
                busiestDayMinutes = busiestMinutes,
                newArtists = newArtistCount,
                isEmpty = plays < MIN_PLAYS_FOR_INSIGHTS
            )
        }

        fun empty(year: Int) = ListeningInsights(
            year = year,
            plays = 0,
            totalMinutes = 0,
            uniqueTracks = 0,
            uniqueArtists = 0,
            topArtist = null,
            topArtistMinutes = 0,
            topTrackTitle = null,
            topTrackArtist = null,
            topTrackArtworkUri = null,
            topTrackMinutes = 0,
            topGenre = null,
            topGenrePercent = 0,
            favouriteTimeOfDay = null,
            longestStreakDays = 0,
            busiestDay = null,
            busiestDayMinutes = 0,
            newArtists = 0,
            isEmpty = true
        )

        /** The longest run of consecutive days in [days], which is a sorted set of day numbers. */
        fun longestStreak(days: java.util.SortedSet<Long>): Int {
            if (days.isEmpty()) return 0
            var best = 1
            var current = 1
            val iterator = days.iterator()
            var previous = iterator.next()
            while (iterator.hasNext()) {
                val next = iterator.next()
                current = if (next - previous == DAY_MS) current + 1 else 1
                if (current > best) best = current
                previous = next
            }
            return best
        }

        /** Midnight-aligned day number for an instant, in the device's time zone. */
        fun dayOf(millis: Long): Long {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = millis
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }

        fun hourOf(millis: Long): Int {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = millis
            return cal.get(java.util.Calendar.HOUR_OF_DAY).coerceIn(0, 23)
        }

        fun yearOf(millis: Long): Int {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = millis
            return cal.get(java.util.Calendar.YEAR)
        }

        fun formatDay(millis: Long): String {
            val fmt = java.text.SimpleDateFormat("d MMMM", java.util.Locale.getDefault())
            return fmt.format(java.util.Date(millis))
        }
    }
}
