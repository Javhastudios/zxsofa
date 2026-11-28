package com.zxsofa.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Saca ficheros de la app: a la carpeta Descargas o compartiéndolos con otra app. */
object Exporter {

    /** Carpeta temporal desde la que se exporta (la que publica el FileProvider). */
    fun workDir(context: Context) = File(context.cacheDir, "export").apply { mkdirs() }

    /** Copia [file] a Descargas/ZX Sofa con el nombre [name]. Devuelve dónde ha quedado, o null. */
    fun saveToDownloads(context: Context, file: File, name: String): String? = try {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime(name))
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ZX Sofa")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("sin uri")
            context.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            "Descargas/ZX Sofa/$name"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "ZX Sofa").apply { mkdirs() }
            file.copyTo(File(dir, name), overwrite = true)
            "${dir.absolutePath}/$name"
        }
    } catch (e: Exception) {
        null
    }

    /** Abre el menú de compartir de Android con [file] (debe estar en [workDir]). */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime(file.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun mime(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "wav" -> "audio/wav"
        else -> "application/octet-stream"
    }
}
