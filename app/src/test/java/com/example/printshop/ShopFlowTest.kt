package com.example.printshop

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-420dpi")
class ShopFlowTest {
    @get:Rule
    val ui = createEmptyComposeRule()
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = app.getSharedPreferences("printshop_data", 0)

    /** A detailed closed ball, as binary STL. */
    private fun ball(n: Int): File {
        fun p(i: Int, j: Int): FloatArray {
            val a = PI * i / n; val b = 2 * PI * j / n
            return floatArrayOf((sin(a) * cos(b)).toFloat(), (sin(a) * sin(b)).toFloat(), cos(a).toFloat())
        }
        val buf = ByteBuffer.allocate(84 + 50 * n * n * 2).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(80, n * n * 2).position(84)
        for (i in 0 until n) for (j in 0 until n) {
            listOf(listOf(p(i, j), p(i + 1, j), p(i + 1, j + 1)), listOf(p(i, j), p(i + 1, j + 1), p(i, j + 1))).forEach { tri ->
                repeat(3) { buf.putFloat(0f) }
                tri.forEach { v -> v.forEach { buf.putFloat(it) } }
                buf.putShort(0)
            }
        }
        return File(app.cacheDir, "ball.stl").apply { writeBytes(buf.array()) }
    }

    private fun seed(model: String = "", stock: Int = 3) {
        prefs.edit().putString("email", "shop@example.com").putString(
            "products",
            """[{"id":1,"name":"Dragon","price":"$12.00","description":"Articulated","image":"","model":"$model","category":"Fidget Toys","colors":"Red, Blue","stock":$stock}]"""
        ).commit()
    }

    @Test
    fun zeroStockCannotBeOrdered() {
        seed(stock = 0)
        ActivityScenario.launch(MainActivity::class.java)
        ui.onNodeWithText("Unavailable").assertIsNotEnabled()
    }

    @Test
    fun detailedModelIsSimplifiedAndShown() {
        val saved = importFile(app, Uri.fromFile(ball(300)), MODEL_DIR, "stl")
        assertTrue(loadStl(app, saved).size in 1000..12_000)
        seed(saved)
        ActivityScenario.launch(MainActivity::class.java)
        ui.onNodeWithText("3D View").performClick()
        ui.waitUntil(20_000) { ui.onAllNodesWithText("Loading model…").fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText("Couldn’t read this STL").assertDoesNotExist()
    }

    @Test
    fun startupKeepsFilesInUseAndRemovesOthers() {
        val used = importFile(app, Uri.fromFile(ball(5)), MODEL_DIR, "stl")
        val unused = importFile(app, Uri.fromFile(ball(5)), MODEL_DIR, "stl")
        seed(used)
        ActivityScenario.launch(MainActivity::class.java)
        assertTrue(File(Uri.parse(used).path!!).exists())
        assertFalse(File(Uri.parse(unused).path!!).exists())
    }
}
