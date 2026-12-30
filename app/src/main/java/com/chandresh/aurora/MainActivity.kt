package com.chandresh.aurora

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    private var homePresses by mutableIntStateOf(0)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(darkColorScheme()) { Launcher(homePresses) } }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses++
    }
}

@Composable
fun Launcher(homePresses: Int) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
    var control by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf(false) }
    val drawer = remember { Animatable(0f) }
    val spec = spring<Float>(dampingRatio = 0.82f, stiffness = 320f)
    fun settle(open: Boolean) = scope.launch { drawer.animateTo(if (open) 1f else 0f, spec) }

    LifecycleResumeEffect(Unit) {
        val job = scope.launch { apps = withContext(Dispatchers.IO) { loadApps(context) } }
        onPauseOrDispose { job.cancel() }
    }
    LaunchedEffect(homePresses) { control = false; folder = false; settle(false) }
    BackHandler { if (control) control = false else if (folder) folder = false else settle(false) }

    val blur by animateDpAsState(if (control || folder) 36.dp else 0.dp, label = "blur")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight.toFloat()
        Box(Modifier.fillMaxSize().blur(blur)) {
            SpatialWallpaper()
            Column(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - drawer.value * 1.5f).coerceIn(0f, 1f)
                        scaleX = 1f - drawer.value * 0.08f
                        scaleY = scaleX
                    }
                    .pointerInput(height) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragCancel = { settle(false) },
                            onDragEnd = {
                                if (total > 100f) control = true
                                settle(drawer.value > 0.18f)
                            }
                        ) { _, dy ->
                            total += dy
                            scope.launch { drawer.snapTo((-total / (height * 0.6f)).coerceIn(0f, 1f)) }
                        }
                    }
                    .systemBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val visible = apps.filter { it.key !in prefs.hidden }
                Home(visible.filter { it.key !in prefs.folder }, visible.filter { it.key in prefs.folder },
                    prefs, Modifier.weight(1f)) { folder = true }
                val dock = if (prefs.dock.isEmpty()) visible.take(4) else visible.filter { it.key in prefs.dock }
                Row(
                    Modifier.fillMaxWidth().glass(36.dp).padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) { dock.forEach { AppIcon(it, prefs, showLabel = false) } }
            }
        }
        Drawer(
            apps, prefs,
            Modifier.graphicsLayer {
                translationY = (1f - drawer.value) * size.height
                alpha = drawer.value.coerceIn(0f, 1f)
            },
            onClose = { settle(false) }
        )
        AnimatedVisibility(folder, enter = fadeIn() + scaleIn(spring(0.7f, 350f), 0.5f),
            exit = fadeOut() + scaleOut(targetScale = 0.6f)) {
            FolderView(apps.filter { it.key in prefs.folder && it.key !in prefs.hidden }, prefs) { folder = false }
        }
        AnimatedVisibility(
            control,
            enter = fadeIn() + scaleIn(spring(0.7f, 350f), 0.6f, TransformOrigin(1f, 0f)),
            exit = fadeOut() + scaleOut(targetScale = 0.7f, transformOrigin = TransformOrigin(1f, 0f))
        ) { ControlCenter { control = false } }
    }
}

