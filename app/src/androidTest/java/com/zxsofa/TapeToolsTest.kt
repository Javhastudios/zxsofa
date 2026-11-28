package com.zxsofa

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zxsofa.emu.TapeTools
import com.zxsofa.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** Reproductor, inspector y exportación de cintas. */
@RunWith(AndroidJUnit4::class)
class TapeToolsTest {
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

    private fun waitText(t: String, ms: Long = 15000) =
        compose.waitUntil(ms) { compose.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun herramientasDeCinta() {
        val ctx = inst.targetContext
        val app = ctx.applicationContext as ZXSofaApp
        val bytes = inst.context.assets.open("Cinta de prueba.tzx").readBytes()
        val src = File(ctx.cacheDir, "prueba.tzx").apply { writeBytes(bytes) }

        // Núcleo: análisis, WAV, conversión y unión
        val r = TapeTools.scan(src.absolutePath, File(ctx.cacheDir, "prueba.wav"))!!
        Log.i("ZXSofaTest", "Bloques=${r.blocks.size} programas=${r.programs} turbo=${r.turbo} duración=${TapeTools.clock(r.seconds)} muestras=${r.totalSamples}")
        assertEquals(listOf("JUEGO UNO", "JUEGO DOS", "TRES"), r.programs)
        assertTrue(r.turbo)
        val tap = File(ctx.cacheDir, "prueba.tap")
        assertTrue(TapeTools.convert(src.absolutePath, tap, "tap"))
        val merged = File(ctx.cacheDir, "unida.tzx")
        assertTrue(TapeTools.merge(listOf(src.absolutePath, tap.absolutePath), merged, "tzx"))
        Log.i("ZXSofaTest", "TAP ${tap.length()} bytes, unida ${merged.length()} bytes, bloques unida=${TapeTools.scan(merged.absolutePath)!!.blocks.size}")

        runBlocking { app.repository.importBytes("Cinta de prueba.tzx", bytes); app.repository.refresh() }
        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(2500)
            compose.onNodeWithText("Cinta de prueba", substring = true).performClick()
            Thread.sleep(1500)

            compose.onNodeWithText("Información de la cinta").performScrollTo().performClick()
            waitText("DURACIÓN REAL"); Thread.sleep(1000)
            shot("INFO")
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); Thread.sleep(1200)

            compose.onNodeWithText("Tocar en un Spectrum real").performScrollTo().performClick()
            waitText("Reproducir", 30000); Thread.sleep(500)
            compose.onNodeWithTag("tapePlay").performClick()
            Thread.sleep(3500)
            // El reloj de Compose en las pruebas solo avanza cuando la prueba lo pide
            compose.mainClock.advanceTimeBy(300)
            Thread.sleep(300)
            shot("PLAYER")
            compose.onNodeWithTag("tapePlay").performClick()
            inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK); Thread.sleep(1200)

            compose.onNodeWithText("Exportar").performScrollTo().performClick()
            waitText("Guardar como TAP"); Thread.sleep(1000)
            shot("EXPORT")
            compose.onNodeWithText("Guardar como TAP").performClick()
            waitText("Archivo listo"); Thread.sleep(800)
            shot("EXPORTED")
            Log.i("ZXSofaTest", "Herramientas de cinta: OK")
        }
    }
}
