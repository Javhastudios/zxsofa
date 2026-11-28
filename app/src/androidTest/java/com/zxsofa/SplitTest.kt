package com.zxsofa

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zxsofa.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** Separar una recopilación desde la ficha del juego. */
@RunWith(AndroidJUnit4::class)
class SplitTest {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()

    private fun shot(name: String) {
        val bmp = inst.uiAutomation.takeScreenshot()
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 85, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(3000).forEachIndexed { i, c -> Log.i("ZXSofaShot", "$name|$i|$c") }
    }

    @Test
    fun separarRecopilacion() {
        val app = inst.targetContext.applicationContext as ZXSofaApp
        val bytes = inst.context.assets.open("Recopilacion de prueba.tap").readBytes()
        runBlocking { app.repository.importBytes("Recopilacion de prueba.tap", bytes); app.repository.refresh() }
        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(2500)
            compose.onNodeWithText("Recopilacion de prueba", substring = true).performClick()
            Thread.sleep(1500)
            compose.onNodeWithText("Separar programas (3)").performScrollTo().performClick()
            compose.waitUntil(5000) { compose.onAllNodes(hasText("Separar 3")).fetchSemanticsNodes().isNotEmpty() }
            Thread.sleep(2500)
            shot("DIALOG")
            compose.onNodeWithText("Separar 3").performClick()
            Thread.sleep(3000)
            val titles = app.repository.games.value.map { it.title }
            Log.i("ZXSofaTest", "Juegos tras separar: $titles")
            assertTrue(titles.containsAll(listOf("Juego Uno", "Juego Dos", "Tres")))
            assertTrue(titles.any { it.startsWith("Recopilacion") })
            compose.waitForIdle()
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            Thread.sleep(2500)
            shot("AFTER")
            Log.i("ZXSofaTest", "Separar recopilación: OK")
        }
    }
}
