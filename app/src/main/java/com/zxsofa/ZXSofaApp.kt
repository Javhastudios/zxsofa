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
        // El proceso «:cintas» solo ejecuta las herramientas nativas de cinta
        if (processName().endsWith(":cintas")) return
        repository = GameRepository(this)
        settings = Settings(this)

        // Si la app se cierra por un error, se guarda el motivo para poder verlo y enviarlo
        val crashFile = java.io.File(filesDir, "last_crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                crashFile.writeText("ZX Sofá — error en el hilo «${t.name}»\n\n" + android.util.Log.getStackTraceString(e))
            } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
        lastCrash = if (crashFile.exists()) crashFile.readText().also { crashFile.delete() } else null
        java.io.File(filesDir, "tape_scan.lock").delete()   // de la versión anterior
        com.zxsofa.emu.TapeTools.init(this)

        // Cargamos el índice de ZXDB en segundo plano para que identificar sea inmediato
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            try { com.zxsofa.net.LocalZxdb.preload(this@ZXSofaApp) } catch (_: Exception) {}
        }
    }

    private fun processName(): String =
        if (android.os.Build.VERSION.SDK_INT >= 28) Application.getProcessName()
        else try { java.io.File("/proc/self/cmdline").readText().trimEnd('\u0000') } catch (e: Exception) { "" }
}
