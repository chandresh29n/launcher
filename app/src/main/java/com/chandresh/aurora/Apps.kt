@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.chandresh.aurora

import android.app.ActivityOptions
import android.content.*
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

data class AppInfo(val label: String, val component: ComponentName, val icon: ImageBitmap) {
    val key get() = component.flattenToString()
}

fun loadApps(context: Context): List<AppInfo> {
    val pm = context.packageManager
    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(query, 0)
        .filter { it.activityInfo.packageName != context.packageName }
        .map {
            AppInfo(it.loadLabel(pm).toString(),
                ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                render(it.loadIcon(pm)))
        }
        .sortedBy { it.label.lowercase() }
}

/** Draws icons at 216px; adaptive layers are enlarged to fill the squircle edge to edge. */
private fun render(d: Drawable): ImageBitmap {
    val size = 216
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    if (d is AdaptiveIconDrawable) {
        val pad = size / 4
        listOfNotNull(d.background, d.foreground).forEach {
            it.setBounds(-pad, -pad, size + pad, size + pad)
            it.draw(canvas)
        }
    } else {
        d.setBounds(0, 0, size, size)
        d.draw(canvas)
    }
    return bmp.asImageBitmap()
}

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("aurora", Context.MODE_PRIVATE)
    var columns by mutableIntStateOf(p.getInt("columns", 4))
    var iconSize by mutableFloatStateOf(p.getFloat("size", 60f))
    var corner by mutableFloatStateOf(p.getFloat("corner", 28f))
    var labels by mutableStateOf(p.getBoolean("labels", true))
    var dock by mutableStateOf(p.getStringSet("dock", emptySet())!!.toSet())
    var hidden by mutableStateOf(p.getStringSet("hidden", emptySet())!!.toSet())
    var folder by mutableStateOf(p.getStringSet("folder", emptySet())!!.toSet())
    fun save() = p.edit().putInt("columns", columns).putFloat("size", iconSize)
        .putFloat("corner", corner).putBoolean("labels", labels)
        .putStringSet("dock", dock).putStringSet("hidden", hidden).putStringSet("folder", folder).apply()
}

fun Modifier.glass(radius: Dp) = clip(RoundedCornerShape(radius))
    .background(Color.White.copy(alpha = 0.18f))
    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(radius))

@Composable
fun AppIcon(app: AppInfo, prefs: Prefs, showLabel: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    var menu by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, spring(0.45f, 500f), label = "press")

    Box {
        Column(
            Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                .combinedClickable(source, null, onLongClick = { menu = true }) {
                    val options = ActivityOptions.makeClipRevealAnimation(view,
                        bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
                    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(app.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent, options.toBundle()) }
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(app.icon, app.label, Modifier.size(prefs.iconSize.dp)
                .onGloballyPositioned { bounds = it.boundsInWindow() }
                .shadow(8.dp, RoundedCornerShape(prefs.corner.toInt()))
                .clip(RoundedCornerShape(prefs.corner.toInt())),
                filterQuality = FilterQuality.High)
            if (showLabel) Text(app.label, color = Color.White, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        DropdownMenu(menu, { menu = false }) {
            val inDock = app.key in prefs.dock
            DropdownMenuItem({ Text(if (inDock) "Remove from dock" else "Pin to dock") }, {
                if (inDock) prefs.dock -= app.key
                else if (prefs.dock.size < 4) prefs.dock += app.key
                prefs.save(); menu = false
            })
            val inFolder = app.key in prefs.folder
            DropdownMenuItem({ Text(if (inFolder) "Remove from folder" else "Add to large folder") }, {
                if (inFolder) prefs.folder -= app.key else prefs.folder += app.key
                prefs.save(); menu = false
            })
            DropdownMenuItem({ Text("Hide app") }, { prefs.hidden += app.key; prefs.save(); menu = false })
            DropdownMenuItem({ Text("App info") }, {
                menu = false
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + app.component.packageName)))
            })
        }
    }
}

@Composable
fun Drawer(apps: List<AppInfo>, prefs: Prefs, modifier: Modifier, onClose: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().background(Color(0xE6101A33))
            .pointerInput(Unit) { detectTapGestures { } }
            .systemBarsPadding().imePadding().padding(horizontal = 16.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(32.dp).pointerInput(Unit) {
            detectVerticalDragGestures { _, dy -> if (dy > 8f) onClose() }
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(48.dp, 5.dp).glass(3.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(search, { search = it }, Modifier.weight(1f).clip(RoundedCornerShape(24.dp)),
                placeholder = { Text("Search apps") }, singleLine = true)
            TextButton({ editing = !editing }) { Text(if (editing) "Done" else "Customise") }
        }
        if (editing) Column(Modifier.padding(top = 8.dp).glass(24.dp).padding(16.dp)) {
            Text("Columns: ${prefs.columns}", color = Color.White)
            Slider(prefs.columns.toFloat(), { prefs.columns = it.toInt(); prefs.save() }, valueRange = 3f..6f, steps = 2)
            Text("Icon size", color = Color.White)
            Slider(prefs.iconSize, { prefs.iconSize = it; prefs.save() }, valueRange = 44f..72f)
            Text("Corner roundness", color = Color.White)
            Slider(prefs.corner, { prefs.corner = it; prefs.save() }, valueRange = 0f..50f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("App names  ", color = Color.White)
                Switch(prefs.labels, { prefs.labels = it; prefs.save() })
                TextButton({ prefs.hidden = emptySet(); prefs.save() }) { Text("Unhide all") }
            }
        }
        LazyVerticalGrid(
            GridCells.Fixed(prefs.columns), Modifier.weight(1f).padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            items(apps.filter { it.key !in prefs.hidden && it.label.contains(search, true) }, key = { it.key }) {
                Box(Modifier.animateItem(), contentAlignment = Alignment.Center) { AppIcon(it, prefs, prefs.labels) }
            }
        }
    }
}
