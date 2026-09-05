package com.femexfut.android.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas as ComposeCanvas
import java.io.ByteArrayOutputStream

/**
 * Estado expuesto del SignaturePad para que el caller pueda
 * limpiar, capturar a base64 PNG y saber si hay contenido.
 */
class SignaturePadState {
    internal val paths = mutableStateListOf<Path>()
    internal var currentPath by mutableStateOf<Path?>(null)
    internal var canvasSize by mutableStateOf(IntSize.Zero)

    val hasContent: Boolean get() = paths.isNotEmpty() || currentPath != null

    fun clear() {
        paths.clear()
        currentPath = null
    }

    /** Devuelve base64 PNG (con prefijo `data:image/png;base64,`) o null si está vacío. */
    fun capture(): String? {
        if (!hasContent || canvasSize.width <= 0 || canvasSize.height <= 0) return null
        return pathsToBase64Png(paths.toList(), canvasSize.width, canvasSize.height)
    }
}

@Composable
fun rememberSignaturePadState(): SignaturePadState = remember { SignaturePadState() }

@Composable
fun SignaturePad(
    state: SignaturePadState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isEmpty by remember { derivedStateOf { !state.hasContent } }
    Box(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(8.dp))
            .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp))
            .onSizeChanged { state.canvasSize = it }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset: Offset ->
                        state.currentPath = Path().apply { moveTo(offset.x, offset.y) }
                    },
                    onDrag = { change, _ ->
                        val p = state.currentPath ?: return@detectDragGestures
                        p.lineTo(change.position.x, change.position.y)
                        // force recomposition by reassigning a new Path snapshot
                        val replay = Path().apply { addPath(p) }
                        state.currentPath = replay
                    },
                    onDragEnd = {
                        state.currentPath?.let { state.paths.add(it) }
                        state.currentPath = null
                    }
                )
            }
    ) {
        ComposeCanvas(modifier = Modifier.fillMaxSize()) {
            state.paths.forEach { drawPath(it, Color.Black, style = Stroke(width = 3f)) }
            state.currentPath?.let { drawPath(it, Color.Black, style = Stroke(width = 3f)) }
        }
        // Suppress unused warning
        if (isEmpty) Unit
    }
}

private fun pathsToBase64Png(paths: List<Path>, width: Int, height: Int): String {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    val paint = Paint().apply {
        color = android.graphics.Color.BLACK
        strokeWidth = 3f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    paths.forEach { path -> canvas.drawPath(path.asAndroidPath(), paint) }
    val stream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
    bitmap.recycle()
    return "data:image/png;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
}

/** Decodifica una firma base64 (con o sin prefijo data:...) a Bitmap; null si inválida. */
fun decodeSignatureBitmap(b64: String?): Bitmap? {
    if (b64.isNullOrBlank()) return null
    val payload = if (b64.startsWith("data:")) {
        val comma = b64.indexOf(',')
        if (comma < 0) return null
        b64.substring(comma + 1)
    } else b64
    return try {
        val bytes = Base64.decode(payload, Base64.DEFAULT)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}
