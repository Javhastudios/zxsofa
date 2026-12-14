package com.zxsofa

import android.app.Application
import kotlinx.coroutines.launch
import com.zxsofa.data.GameRepository
import com.zxsofa.data.Settings

class ZXSofaApp : Application() {
    lateinit var repository: GameRepository
        private set
    lateinit var settings: Settings
        private set

    /** Lo que hizo cerrarse la app la última vez (se enseña al abrirla). */
    var lastCrash: String? = null

    override fun onCreate() {
        super.onCreate()
        // Si la app se cierra por un error, se guarda el motivo para poder verlo y enviarlo
        val crashFile = java.io.File(filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                crashFile.writeText("ZX Sofá — error en el hilo «${t.name}»\n\n" + android.util.Log.getStackTraceString(e))
            } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
        val badTape = com.zxsofa.emu.TapeTools.init(this)
        lastCrash = when {
            crashFile.exists() -> crashFile.readText().also { crashFile.delete() }
            badTape != null -> "La app se cerró al leer esta cinta, que a partir de ahora se deja de analizar:\n\n" +
                badTape.substringAfterLast('/')
            else -> null
        }
        repository = GameRepository(this)
        settings = Settings(this)
        // Cargamos el índice de ZXDB en segundo plano para que identificar sea inmediato
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            try { com.zxsofa.net.LocalZxdb.preload(this@ZXSofaApp) } catch (_: Exception) {}
        }
    }
}
