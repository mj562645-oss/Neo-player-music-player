package com.neoplayer.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stats.*
import com.neoplayer.app.ui.replaystory.RecapArtistFlipCard
import com.neoplayer.app.ui.replaystory.RecapFlexCarousel
import com.neoplayer.app.ui.theme.LocalNeoTheme
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@Composable internal fun NeoRecapDashboardShelves(report: ReplayReport,play: (List<TrackEntity>,Int)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(28.dp)) {
        Text("Top Artists",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            itemsIndexed(report.artists.take(20)) { index,artist ->
                RecapArtistFlipCard(artist.title,artist.artwork,listOf("Rank" to "#${index+1}",
                    "Listening time" to "${artist.minutes} minutes","Total plays" to "${artist.plays}"),
                    Modifier.width(240.dp).height(320.dp),LocalNeoTheme.current.reducedMotion,draggable=false)
            }
        }
        RecapRankedShelf("Top Songs",report.songs,play,singleTrack=true)
        Text("Top Albums",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold)
        RecapFlexCarousel(report.albums.take(20),paused=LocalNeoTheme.current.reducedMotion)
    }
}
@Composable private fun RecapRankedShelf(title: String,ranks: List<ReplayRank>,play: (List<TrackEntity>,Int)->Unit,singleTrack: Boolean=false) {
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text(title,color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold)
        if(ranks.isEmpty()) Text("Your listening will appear here.",color=Color.White.copy(alpha=.68f))
        LazyRow(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            itemsIndexed(ranks.take(20)) { n,rank ->
                Column(Modifier.width(164.dp).clickable(enabled=rank.tracks.isNotEmpty()) {
                    play(if(singleTrack) rank.tracks.take(1) else rank.tracks,0)
                },verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1C1C1E))) {
                        AsyncImage(rank.artwork,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.68f)))))
                        Text("${n+1}",Modifier.align(Alignment.BottomStart).padding(horizontal=10.dp),fontSize=64.sp,lineHeight=70.sp,
                            fontWeight=FontWeight.Black,letterSpacing=(-3).sp,color=Color.White)
                    }
                    Text(rank.title,color=Color.White,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text("${rank.minutes} minutes · ${rank.plays} plays",color=Color.White.copy(alpha=.68f),fontSize=12.sp)
                }
            }
        }
    }
}

@Composable internal fun NeoRecapMonthlyPicks(analytics: NeoReplayAnalytics?,library: List<TrackEntity>,play: (List<TrackEntity>,Int)->Unit) {
    val months=remember(analytics,library) {
        val byId=library.filter { !it.isExcluded && it.availability=="AVAILABLE" }.associateBy { it.id }
        analytics?.events.orEmpty().groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault())) }
            .toSortedMap().map { (month,events) ->
                val winner=events.groupBy { it.trackId }.maxByOrNull { it.value.sumOf { row -> row.durationPlayedMs } }
                Triple(month,byId[winner?.key],events.sumOf { it.durationPlayedMs }/60_000)
            }
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Monthly Breakdown",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold)
        if(months.isEmpty()) Text("Monthly top picks appear when retained listening receipts are available.",color=Color.White.copy(alpha=.68f))
        months.forEach { (month,track,minutes) ->
            Row(Modifier.fillMaxWidth().background(Color(0xFF1C1C1E),RoundedCornerShape(18.dp))
                .border(1.dp,Color.White.copy(alpha=.12f),RoundedCornerShape(18.dp))
                .clickable(enabled=track!=null) { track?.let { play(listOf(it),0) } }.padding(14.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(month.month.getDisplayName(TextStyle.SHORT,Locale.getDefault()),fontSize=22.sp,color=Color.White,fontWeight=FontWeight.Bold)
                AsyncImage(track?.artworkUri,null,Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),contentScale=ContentScale.Crop)
                Column(Modifier.weight(1f)) {
                    Text(track?.let { replayLabel(it.title) } ?: "Local track unavailable",color=Color.White,maxLines=2)
                    Text("${month.year} · $minutes minutes",fontSize=12.sp,color=Color.White.copy(alpha=.68f))
                }
            }
        }
    }
}
@Composable internal fun NeoRecapMilestones(report: ReplayReport,analytics: NeoReplayAnalytics?) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text("Milestones",fontSize=25.sp,fontWeight=FontWeight.Bold,color=Color.White)
        if(report.streak>0) Text("${report.streak} days · Your longest listening streak",color=Color.White)
        analytics?.busiestDay?.let { Text("Most active day · $it",color=Color.White.copy(alpha=.7f)) }
        report.peakMonth?.let { Text("Peak month · $it",color=Color.White.copy(alpha=.7f)) }
        if(report.plays==0) Text("Your milestones grow with your listening.",color=Color.White.copy(alpha=.68f))
    }
}
