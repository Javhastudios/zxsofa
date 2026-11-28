package com.zxsofa.data

import java.io.File

/**
 * Separa los programas de una cinta recopilatoria (.tap/.tzx). Cada programa BASIC con
 * cabecera abre un trozo nuevo que llega hasta el siguiente; así cada juego se lleva su
 * cargador y todos sus bloques de código (también los turbo, en los TZX).
 */
object TapeSplitter {

    data class Program(
        val name: String,       // nombre de la cabecera ("MANIC MINE")
        val sourcePath: String,
        val start: Int,         // trozo de bytes del fichero original
        val end: Int,
        val isTzx: Boolean,
        val blocks: Int,
        val turbo: Boolean,
    ) {
        val size get() = end - start
    }

    fun supported(path: String) = path.lowercase().let { it.endsWith(".tap") || it.endsWith(".tzx") }

    /** Programas de todas las cintas del juego, en orden. */
    fun programs(paths: List<String>): List<Program> = paths.filter(::supported).flatMap { p ->
        try {
            val data = File(p).readBytes()
            if (p.lowercase().endsWith(".tzx")) tzxPrograms(p, data) else tapPrograms(p, data)
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Fichero independiente con el programa. */
    fun extract(p: Program): ByteArray {
        val data = File(p.sourcePath).readBytes()
        val body = data.copyOfRange(p.start, p.end)
        return if (p.isTzx) data.copyOfRange(0, 10) + body else body
    }

    /** "MANIC MINE" -> "Manic Mine" */
    fun prettyName(raw: String): String =
        raw.trim().lowercase().split(Regex("\\s+")).joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    // --- TAP ---

    private fun tapPrograms(path: String, d: ByteArray): List<Program> {
        data class Blk(val off: Int, val end: Int, val header: String?)
        val blocks = mutableListOf<Blk>()
        var pos = 0
        while (pos + 2 <= d.size) {
            val len = u16(d, pos)
            val dataPos = pos + 2
            if (len == 0 || dataPos + len > d.size) break
            blocks += Blk(pos, dataPos + len, programHeaderName(d, dataPos, len))
            pos = dataPos + len
        }
        return split(path, blocks.map { Triple(it.off, it.end, it.header) }, d.size, false, emptySet())
    }

    // --- TZX ---

    private val TURBO_IDS = setOf(0x11, 0x12, 0x13, 0x14, 0x15, 0x18, 0x19)

    private fun tzxPrograms(path: String, d: ByteArray): List<Program> {
        if (d.size < 10 || String(d, 0, 7, Charsets.ISO_8859_1) != "ZXTape!") return emptyList()
        val blocks = mutableListOf<Triple<Int, Int, String?>>()
        val turboAt = mutableSetOf<Int>()
        var pos = 10
        while (pos < d.size) {
            val id = d[pos].toInt() and 0xFF
            val b = pos + 1
            val len = tzxBlockLength(id, d, b) ?: break
            val end = b + len
            if (end > d.size) break
            val header = when (id) {
                0x10 -> programHeaderName(d, b + 4, u16(d, b + 2))
                0x11 -> programHeaderName(d, b + 18, u24(d, b + 15))
                else -> null
            }
            if (id in TURBO_IDS) turboAt += pos
            blocks += Triple(pos, end, header)
            pos = end
        }
        return split(path, blocks, d.size, true, turboAt)
    }

    /** Longitud del cuerpo de un bloque TZX (sin el byte de id), según la especificación 1.20. */
    private fun tzxBlockLength(id: Int, d: ByteArray, b: Int): Int? {
        fun need(n: Int) = b + n <= d.size
        return when (id) {
            0x10 -> if (need(4)) 4 + u16(d, b + 2) else null
            0x11 -> if (need(18)) 18 + u24(d, b + 15) else null
            0x12 -> 4
            0x13 -> if (need(1)) 1 + (d[b].toInt() and 0xFF) * 2 else null
            0x14 -> if (need(10)) 10 + u24(d, b + 7) else null
            0x15 -> if (need(8)) 8 + u24(d, b + 5) else null
            0x18, 0x19, 0x16, 0x17 -> if (need(4)) 4 + u32(d, b) else null
            0x20, 0x23, 0x24 -> 2
            0x21, 0x30 -> if (need(1)) 1 + (d[b].toInt() and 0xFF) else null
            0x22, 0x25, 0x27 -> 0
            0x26 -> if (need(2)) 2 + u16(d, b) * 2 else null
            0x28, 0x32 -> if (need(2)) 2 + u16(d, b) else null
            0x2A -> 4
            0x2B -> 5
            0x31 -> if (need(2)) 2 + (d[b + 1].toInt() and 0xFF) else null
            0x33 -> if (need(1)) 1 + (d[b].toInt() and 0xFF) * 3 else null
            0x34 -> 8
            0x35 -> if (need(20)) 20 + u32(d, b + 16) else null
            0x40 -> if (need(4)) 4 + u24(d, b + 1) else null
            0x5A -> 9
            // Bloques desconocidos: desde la versión 1.10 empiezan por su longitud (4 bytes)
            else -> if (need(4)) 4 + u32(d, b) else null
        }
    }

    // --- Común ---

    /** Nombre si el bloque es la cabecera de un programa BASIC (flag 0, tipo 0, 19 bytes). */
    private fun programHeaderName(d: ByteArray, p: Int, len: Int): String? {
        if (len != 19 || p + 19 > d.size) return null
        if (d[p].toInt() != 0 || d[p + 1].toInt() != 0) return null
        return String(d, p + 2, 10, Charsets.ISO_8859_1).map { c -> if (c.code in 32..126) c else ' ' }.joinToString("").trim()
    }

    /** Corta en cada cabecera de programa; lo anterior a la primera va con ella. */
    private fun split(path: String, blocks: List<Triple<Int, Int, String?>>, size: Int, tzx: Boolean, turboAt: Set<Int>): List<Program> {
        val starts = blocks.withIndex().filter { it.value.third != null }.map { it.index }
        if (starts.isEmpty()) return emptyList()
        return starts.mapIndexed { n, bi ->
            val first = if (n == 0) 0 else bi
            val last = if (n + 1 < starts.size) starts[n + 1] - 1 else blocks.lastIndex
            val start = if (n == 0) (if (tzx) 10 else 0) else blocks[bi].first
            val end = if (n + 1 < starts.size) blocks[starts[n + 1]].first else blocks.last().second
            val part = blocks.subList(first, last + 1)
            Program(
                name = blocks[bi].third!!.ifBlank { "Programa ${n + 1}" },
                sourcePath = path,
                start = start,
                end = minOf(end, size),
                isTzx = tzx,
                blocks = part.size,
                turbo = part.any { it.first in turboAt },
            )
        }
    }

    private fun u16(d: ByteArray, p: Int) = (d[p].toInt() and 0xFF) or ((d[p + 1].toInt() and 0xFF) shl 8)
    private fun u24(d: ByteArray, p: Int) = u16(d, p) or ((d[p + 2].toInt() and 0xFF) shl 16)
    private fun u32(d: ByteArray, p: Int) = u24(d, p) or ((d[p + 3].toInt() and 0xFF) shl 24)
}
