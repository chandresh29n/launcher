@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.chandresh.aurora

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.absoluteValue

/** Paged home screen: page one has a clock card and a large folder. */
@Composable
fun Home(apps: List<AppInfo>, folder: List<AppInfo>, prefs: Prefs, modifier: Modifier, openFolder: () -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cell = prefs.iconSize.dp + 44.dp
        val perPage = ((maxHeight - 24.dp) / cell).toInt().coerceAtLeast(1) * prefs.columns
        val first = ((maxHeight - 208.dp) / cell).toInt().coerceAtLeast(0) * prefs.columns
        val pages = listOf(apps.take(first)) + apps.drop(first).chunked(perPage)
        val pager = rememberPagerState { pages.size }
        Column {
            HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
                Column(Modifier.fillMaxSize().graphicsLayer {
                    val off = (pager.currentPage - page + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                    alpha = 1f - off * 0.6f
                    scaleX = 1f - off * 0.1f
                    scaleY = scaleX
                }) {
                    if (page == 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp).height(172.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ClockCard(Modifier.weight(1f).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight().glass(36.dp)
                            .clickable(onClick = openFolder).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (folder.isEmpty()) Text("Long-press an app to add it here", color = Color.White)
                            folder.take(9).chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach {
                                        Image(it.icon, it.label, Modifier.weight(1f, false).size(42.dp)
                                            .glass(12.dp), filterQuality = FilterQuality.High)
                                    }
                                }
                            }
                        }
                    }
                    pages[page].chunked(prefs.columns).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(cell)) {
                            row.forEach {
                                key(it.key) {
                                    Box(Modifier.weight(1f), Alignment.TopCenter) { AppIcon(it, prefs, prefs.labels) }
                                }
                            }
                            repeat(prefs.columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size) {
                    Box(Modifier.size(if (it == pager.currentPage) 18.dp else 6.dp, 6.dp)
                        .background(Color.White.copy(alpha = if (it == pager.currentPage) 1f else 0.5f),
                            androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
    }
}

@Composable
fun ClockCard(modifier: Modifier) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
    fun format(p: String) = SimpleDateFormat(p, Locale.getDefault()).format(now)
    Column(modifier.glass(36.dp).padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(format("EEEE\nd MMMM"), color = Color.White, fontSize = 15.sp)
        Text(format("HH:mm"), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Light, maxLines = 1)
    }
}

@Composable
fun FolderView(apps: List<AppInfo>, prefs: Prefs, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f))
        .pointerInput(Unit) { detectTapGestures { onClose() } }, Alignment.Center) {
        Column(Modifier.padding(28.dp).fillMaxWidth().heightIn(max = 480.dp).glass(44.dp)
            .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (apps.isEmpty()) Text("This folder is empty", color = Color.White)
            apps.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { Box(Modifier.weight(1f), Alignment.Center) { AppIcon(it, prefs, true) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
