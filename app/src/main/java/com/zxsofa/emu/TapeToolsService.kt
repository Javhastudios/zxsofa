package com.zxsofa.emu

import android.app.Service
import android.content.Intent
import android.os.IBinder

/** Servicio en el proceso «:cintas» que ejecuta las herramientas nativas de cinta. */
class TapeToolsService : Service() {
    private val binder = object : ITapeTools.Stub() {
        override fun scan(path: String, wavPath: String?, rate: Int, invert: Boolean): String? =
            NativeCore.nativeToolScan(path, wavPath, rate, invert)?.let { String(it, Charsets.ISO_8859_1) }

        override fun lostInTap(path: String): Int = NativeCore.nativeToolLostInTap(path)

        override fun convert(input: String, output: String, format: String): Boolean =
            NativeCore.nativeToolConvert(input, output, format)

        override fun merge(inputs: Array<String>, output: String, format: String): Boolean =
            NativeCore.nativeToolMerge(inputs, output, format)
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
