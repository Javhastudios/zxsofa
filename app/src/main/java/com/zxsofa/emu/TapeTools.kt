package com.zxsofa.emu

import java.io.File

/**
 * Herramientas de cinta (libspectrum, en C): audio WAV con la señal exacta, información
 * de los bloques, conversión a TAP/TZX y unión de caras. No necesitan el emulador en marcha.
 */
object TapeTools {

    /** Formatos de cinta que entienden estas herramientas. */
    val TAPE_EXT = setOf("tap", "tzx", "pzx", "csw")

    fun isTape(path: String) = path.substringAfterLast('.', "").lowercase() in TAPE_EXT

    data class Block(
        val index: Int,
        val type: Int,
        val description: String,
        val bytes: Int,
        val name: String,      // nombre de la cabecera, si lo es
        val headerKind: Int,   // 0 programa, 1/2 matrices, 3 código; -1 no es cabecera
        val turbo: Boolean,
        val tstates: Long,
        val startSample: Long, // -1 si no suena (bloques de información)
    ) {
        val seconds get() = tstates / 3_500_000.0
        val kindLabel get() = when (headerKind) {
            0 -> "Programa"; 1 -> "Matriz numérica"; 2 -> "Matriz de caracteres"; 3 -> "Código"; else -> ""
        }
    }

    data class Report(
        val info: List<Pair<String, String>>,
        val groups: List<String>,
        val blocks: List<Block>,
        val stops: List<Long>,
        val totalTstates: Long,
        val totalSamples: Long,
        val rate: Int,
    ) {
        val seconds get() = totalTstates / 3_500_000.0
        val programs get() = blocks.filter { it.headerKind == 0 }.map { it.name }
        val turbo get() = blocks.any { it.turbo }
        val speedlock get() = (groups + info.map { it.second }).any { it.contains("speedlock", ignoreCase = true) }
        val audible get() = blocks.filter { it.startSample >= 0 && it.tstates > 0 }

        /** Bloque que suena en la muestra [sample]. */
        fun blockAt(sample: Long): Block? = audible.lastOrNull { it.startSample <= sample }
    }

    private val lock = Any()

    /** Analiza la cinta y, si se pide, escribe su audio en [wav]. */
    fun scan(path: String, wav: File? = null, rate: Int = 44100, invert: Boolean = false): Report? = synchronized(lock) {
        val text = NativeCore.nativeToolScan(path, wav?.absolutePath, rate, invert) ?: return null
        parse(text)
    }

    fun lostInTap(path: String): Int = synchronized(lock) { NativeCore.nativeToolLostInTap(path) }

    fun convert(input: String, output: File, format: String): Boolean = synchronized(lock) {
        NativeCore.nativeToolConvert(input, output.absolutePath, format)
    }

    fun merge(inputs: List<String>, output: File, format: String): Boolean = synchronized(lock) {
        NativeCore.nativeToolMerge(inputs.toTypedArray(), output.absolutePath, format)
    }

    /** Versión del formato TZX ("1.20"), o null. */
    fun tzxVersion(path: String): String? = try {
        val h = File(path).inputStream().use { s -> ByteArray(10).also { s.read(it) } }
        if (String(h, 0, 7, Charsets.ISO_8859_1) == "ZXTape!") "${h[8]}.${"%02d".format(h[9])}" else null
    } catch (e: Exception) {
        null
    }

    private fun parse(text: String): Report {
        val info = mutableListOf<Pair<String, String>>()
        val groups = mutableListOf<String>()
        val blocks = mutableListOf<Block>()
        val stops = mutableListOf<Long>()
        var total = 0L
        var samples = 0L
        var rate = 44100
        for (line in text.lineSequence()) {
            val f = line.split('\t')
            when (f.firstOrNull()) {
                "I" -> if (f.size >= 3) { if (f[1] == "group") groups += f[2] else info += f[1] to f[2] }
                "S" -> f.getOrNull(1)?.toLongOrNull()?.let { stops += it }
                "B" -> if (f.size >= 10) blocks += Block(
                    index = f[1].toInt(), type = f[2].toInt(), description = f[3], bytes = f[4].toInt(),
                    name = f[5], headerKind = f[6].toInt(), turbo = f[7] == "1",
                    tstates = f[8].toLong(), startSample = f[9].toLong(),
                )
                "T" -> if (f.size >= 4) { total = f[1].toLong(); samples = f[2].toLong(); rate = f[3].toInt() }
            }
        }
        return Report(info, groups, blocks, stops, total, samples, rate)
    }

    /** "2:05" */
    fun clock(seconds: Double): String {
        val s = seconds.toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }

    /** Nombre legible de los campos de información de un TZX. */
    fun infoLabel(key: String) = when (key) {
        "title" -> "Título"; "publisher" -> "Editor"; "author" -> "Autor"; "year" -> "Año"
        "language" -> "Idioma"; "type" -> "Tipo"; "price" -> "Precio"; "loader" -> "Cargador"
        "origin" -> "Origen"; "comment" -> "Comentario"; else -> "Otros"
    }
}
