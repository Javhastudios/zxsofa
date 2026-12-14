package com.zxsofa

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zxsofa.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** Cintas de revista: contenido, portada animada y jugar un juego concreto. */
@RunWith(AndroidJUnit4::class)
class MagazineTest {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(300)
        Thread.sleep(400)
        val bmp = inst.uiAutomation.takeScreenshot()
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 85, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(3000).forEachIndexed { i, c -> Log.i("ZXSofaShot", "$name|$i|$c") }
    }

    @Test
    fun cintaDeRevista() {
        val app = inst.targetContext.applicationContext as ZXSofaApp
        val bytes = inst.context.assets.open("MicroHobby 99.tap").readBytes()
        // Una cinta vacía (antes tumbaba la app al leer su contenido)
        runBlocking {
            val empty = inst.context.assets.open("MicroHobby 98.tzx").readBytes()
            app.repository.importBytes("MicroHobby 98.tzx", empty); app.repository.refresh()
            app.repository.games.value.firstOrNull { it.title.startsWith("MicroHobby 98") }?.let {
                val g = app.repository.buildContents(it)
                Log.i("ZXSofaTest", "Cinta vacía: contenido=${g.contents.size} (sin cerrarse)")
            }
        }
        val game = runBlocking {
            app.repository.importBytes("MicroHobby 99.tap", bytes); app.repository.refresh()
            val g = app.repository.games.value.first { it.title.startsWith("MicroHobby 99") }
            app.repository.buildContents(g)
        }
        Log.i("ZXSofaTest", "Distintivo=${game.magazineBadge} contenido=${game.contents.map { "${it.name} (${it.year}) bloque ${it.block} portada=${it.cover?.let { File(it).exists() }}" }}")
        assertEquals("MicroHobby nº 99", game.magazineBadge)
        assertEquals(3, game.contents.size)
        assertTrue(game.contents.count { it.cover != null } >= 2)

        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(3000)
            shot("GRID1")
            compose.mainClock.advanceTimeBy(6000); Thread.sleep(1500)
            shot("GRID2")
            compose.mainClock.advanceTimeBy(5000); Thread.sleep(1500)
            shot("GRID3")
            compose.onNodeWithText("MicroHobby 99", substring = true).performClick()
            Thread.sleep(1500)
            compose.onNodeWithText("Contenido de la cinta").performScrollTo()
            Thread.sleep(800)
            shot("DETAIL")
            // [0] es el Jugar de la ficha; [2] es JETPAC, el segundo de la cinta (borde verde)
            compose.onAllNodesWithText("Jugar")[2].performScrollTo().performClick()
            Thread.sleep(15000)
            shot("PLAYING")
            Log.i("ZXSofaTest", "Revista: OK")
        }
    }
}
