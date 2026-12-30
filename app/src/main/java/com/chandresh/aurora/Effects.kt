package com.chandresh.aurora

import android.content.*
import android.hardware.*
import android.hardware.camera2.*
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Original layered wallpaper: nearer orbs move further as the phone tilts. */
@Composable
fun SpatialWallpaper() {
    val context = LocalContext.current
    var tx by remember { mutableFloatStateOf(0f) }
    var ty by remember { mutableFloatStateOf(0f) }
    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                tx += (e.values[0] / 9.8f - tx) * 0.08f
                ty += (e.values[1] / 9.8f - ty) * 0.08f
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
            manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF071233), Color(0xFF243B86), Color(0xFF8A5FA8))))
        fun orb(x: Float, y: Float, r: Float, depth: Float, color: Color) {
            val c = Offset(size.width * x + tx * depth, size.height * y - ty * depth)
            val radius = size.width * r
            drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0.15f)),
                center = c - Offset(radius * 0.35f, radius * 0.35f), radius = radius * 1.6f), radius, c)
        }
        orb(0.85f, 0.22f, 0.22f, 30f, Color(0xFF7FE3F0))
        orb(0.10f, 0.55f, 0.38f, 70f, Color(0xFF6C7BFF))
        orb(0.80f, 0.88f, 0.55f, 130f, Color(0xFFFFA9C2))
    }
}

@Composable
fun LiquidBar(label: String, value: Float, onChange: (Float) -> Unit) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val level by animateFloatAsState(value, spring(0.55f, 300f), label = "level")
    Box(Modifier.size(120.dp, 220.dp).glass(40.dp).pointerInput(Unit) {
        var v = 0f
        detectVerticalDragGestures(onDragStart = { v = current }) { _, dy ->
            v = (v - dy / size.height).coerceIn(0f, 1f); change(v)
        }
    }, contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(level.coerceIn(0f, 1f)).background(Color.White.copy(alpha = 0.75f)))
        Text(label, Modifier.padding(bottom = 16.dp), color = Color(0xFF243B86))
    }
}

@Composable
fun Tile(label: String, on: Boolean = false, onClick: () -> Unit) {
    val color by androidx.compose.animation.animateColorAsState(
        if (on) Color(0xFF3D7BFF) else Color.White.copy(alpha = 0.18f), label = "tile")
    Box(Modifier.size(120.dp, 64.dp).glass(24.dp).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Text(label, color = Color.White) }
}

@Composable
fun ControlCenter(onClose: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max) }
    var bright by remember { mutableFloatStateOf(
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f) }
    var torch by remember { mutableStateOf(false) }
    fun open(action: String) { runCatching { context.startActivity(Intent(action)) } }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f))
        .pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.width(256.dp).glass(32.dp).padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                fun media(code: Int) {
                    audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code))
                    audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code))
                }
                TextButton({ media(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS) }) { Text("Prev", color = Color.White) }
                TextButton({ media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }) { Text("Play / pause", color = Color.White) }
                TextButton({ media(android.view.KeyEvent.KEYCODE_MEDIA_NEXT) }) { Text("Next", color = Color.White) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Tile("Internet") { open(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }
                Tile("Bluetooth") { open(Settings.ACTION_BLUETOOTH_SETTINGS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Tile("Torch", torch) {
                    runCatching {
                        val cm = context.getSystemService(CameraManager::class.java)
                        val id = cm.cameraIdList.first {
                            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                        }
                        cm.setTorchMode(id, !torch); torch = !torch
                    }
                }
                Tile("Settings") { open(Settings.ACTION_SETTINGS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LiquidBar("Brightness", bright) {
                    if (Settings.System.canWrite(context)) {
                        bright = it
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS,
                            (it * 255).toInt().coerceAtLeast(5))
                    } else context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + context.packageName)))
                }
                LiquidBar("Volume", volume) {
                    volume = it
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).toInt(), 0)
                }
            }
        }
    }
}
