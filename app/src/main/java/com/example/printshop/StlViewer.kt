package com.example.printshop

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

// Each triangle is 9 floats: x,y,z for three corners.
internal fun loadStl(context: Context, uri: String): List<FloatArray> {
    val bytes = context.contentResolver.openInputStream(Uri.parse(uri))!!.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(65536)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            out.write(chunk, 0, n)
            require(out.size() <= 30_000_000) { "File too large" }
        }
        out.toByteArray()
    }
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val count = if (bytes.size >= 84) buf.getInt(80) else -1
    val tris = if (count > 0 && bytes.size.toLong() >= 84L + 50L * count) {
        (0 until count).map { i ->
            val start = 84 + 50 * i + 12
            FloatArray(9) { buf.getFloat(start + 4 * it) }
        }
    } else {
        val v = String(bytes).lineSequence().map { it.trim() }.filter { it.startsWith("vertex", ignoreCase = true) }
            .flatMap { it.split(Regex("\\s+")).drop(1).map(String::toFloat) }.toList()
        v.chunked(9).filter { it.size == 9 }.map { it.toFloatArray() }
    }
    require(tris.isNotEmpty()) { "No triangles" }
    // Center the model and scale it to -1..1
    val lo = FloatArray(3) { a -> tris.minOf { t -> minOf(t[a], t[a + 3], t[a + 6]) } }
    val hi = FloatArray(3) { a -> tris.maxOf { t -> maxOf(t[a], t[a + 3], t[a + 6]) } }
    val half = max(1e-6f, (0..2).maxOf { hi[it] - lo[it] } / 2)
    val centered = tris.map { t -> FloatArray(9) { (t[it] - (lo[it % 3] + hi[it % 3]) / 2) / half } }
    var cells = 96
    var result = centered
    while (result.size > MAX_TRIANGLES && cells >= 12) {
        result = simplify(centered, cells)
        cells = cells * 3 / 4
    }
    return result
}

private const val MAX_TRIANGLES = 12_000

/**
 * Merges nearby corners so a detailed model draws smoothly without holes. (Skipping triangles
 * instead would leave gaps all over the surface.)
 */
private fun simplify(tris: List<FloatArray>, cells: Int): List<FloatArray> {
    fun cell(v: Float) = ((v + 1f) / 2f * cells).toInt().coerceIn(0, cells - 1)
    fun key(t: FloatArray, i: Int) = (cell(t[i]) * cells + cell(t[i + 1])) * cells + cell(t[i + 2])
    val sums = FloatArray(cells * cells * cells * 3)
    val counts = IntArray(cells * cells * cells)
    for (t in tris) for (i in 0..6 step 3) {
        val k = key(t, i)
        for (a in 0..2) sums[k * 3 + a] += t[i + a]
        counts[k]++
    }
    val seen = HashSet<Triple<Int, Int, Int>>()
    return tris.mapNotNull { t ->
        val a = key(t, 0); val b = key(t, 3); val c = key(t, 6)
        val sorted = intArrayOf(a, b, c).apply { sort() }
        if (a == b || b == c || a == c || !seen.add(Triple(sorted[0], sorted[1], sorted[2]))) null
        else intArrayOf(a, b, c).let { k -> FloatArray(9) { sums[k[it / 3] * 3 + it % 3] / counts[k[it / 3]] } }
    }
}

@Composable
fun StlViewer(uri: String, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val result by produceState<Result<List<FloatArray>>?>(null, uri) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { loadStl(context, uri) } }
    }
    var yaw by remember { mutableFloatStateOf(0.6f) }
    var pitch by remember { mutableFloatStateOf(-1.1f) }
    val tris = result?.getOrNull()
    if (tris == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(if (result == null) "Loading model…" else "Couldn’t read this STL")
        }
        return
    }
    Canvas(modifier.pointerInput(uri) {
        detectDragGestures { change, drag ->
            change.consume()
            yaw += drag.x / 150f
            pitch += drag.y / 150f
        }
    }) {
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
        val scale = size.minDimension * 0.33f
        // STL is Z-up: turn around Z, then tilt around the screen's X axis
        val turned = tris.map { t ->
            val r = FloatArray(9)
            for (i in 0..6 step 3) {
                val x = t[i] * cy - t[i + 1] * sy
                val y = t[i] * sy + t[i + 1] * cy
                r[i] = x
                r[i + 1] = y * cp - t[i + 2] * sp
                r[i + 2] = y * sp + t[i + 2] * cp
            }
            r
        }.sortedBy { it[2] + it[5] + it[8] }
        val path = Path()
        clipRect {
            for (r in turned) {
                val ax = r[3] - r[0]; val ay = r[4] - r[1]; val az = r[5] - r[2]
                val bx = r[6] - r[0]; val by = r[7] - r[1]; val bz = r[8] - r[2]
                val nx = ay * bz - az * by; val ny = az * bx - ax * bz; val nz = ax * by - ay * bx
                val light = 0.3f + 0.7f * abs(nz) / max(1e-9f, sqrt(nx * nx + ny * ny + nz * nz))
                fun point(i: Int) = Offset(center.x + r[i] * scale, center.y - r[i + 1] * scale)
                path.reset()
                point(0).let { path.moveTo(it.x, it.y) }
                point(3).let { path.lineTo(it.x, it.y) }
                point(6).let { path.lineTo(it.x, it.y) }
                path.close()
                drawPath(path, Color(0.36f * light, 0.42f * light, light))
            }
        }
    }
}
