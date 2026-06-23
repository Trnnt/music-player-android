package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.utils.LyricLine
import kotlinx.coroutines.launch

@Composable
fun LyricsView(
    lyrics: List<LyricLine>,
    currentTimeSecs: Int,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    
    // Find active lyric index
    val currentTimeMs = currentTimeSecs * 1000L
    val activeIndex = remember(currentTimeMs, lyrics) {
        val idx = lyrics.indexOfLast { it.timeMs <= currentTimeMs }
        if (idx == -1) 0 else idx
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex in lyrics.indices) {
            // Smoothly scroll to center the active lyric
            coroutineScope.launch {
                listState.animateScrollToItem(
                    index = maxOf(0, activeIndex - 2) // keep it somewhat centered
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(28.dp))
            .padding(16.dp)
    ) {
        if (lyrics.isEmpty()) {
            Text(
                text = "No lyrics available.",
                color = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.align(Alignment.Center),
                fontSize = 18.sp
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 100.dp)
            ) {
                itemsIndexed(lyrics) { index, line ->
                    val isActive = index == activeIndex
                    val isPast = index < activeIndex
                    
                    val textSize by animateDpAsState(
                        targetValue = if (isActive) 24.dp else 18.dp,
                        animationSpec = tween(300)
                    )
                    
                    val alpha = if (isActive) 1f else if (isPast) 0.4f else 0.6f

                    Text(
                        text = line.text,
                        color = if (isActive) Color.White else Color.LightGray,
                        fontSize = textSize.value.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .alpha(alpha)
                            .clickable {
                                onSeek((line.timeMs / 1000).toInt())
                            }
                    )
                }
            }
        }
    }
}
