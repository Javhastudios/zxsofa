package com.zxsofa.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zxsofa.data.Exporter
import com.zxsofa.data.Game
import com.zxsofa.data.Sides
import com.zxsofa.emu.TapePlayer
import com.zxsofa.emu.TapeTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Cintas del juego que entienden las herramientas (tap, tzx, pzx, csw). */
fun tapeFiles(game: Game) = game.allFiles.filter { TapeTools.isTape(it) && File(it).exists() }

private fun sideLabel(game: Game, path: String) =
    if (game.allFiles.size > 1) Sides.label(path, game.allFiles.indexOf(path)) else File(path).name

/** Botones para elegir cara/cinta, si el juego tiene varias. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SidePicker(game: Game, files: List<String>, selected: String, onSelect: (String) -> Unit) {
    if (files.size < 2) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        files.forEach { f -> FilterChip(selected = f == selected, onClick = { onSelect(f) }, label = { Text(sideLabel(game, f)) }) }
    }
}

@Composable
private fun TapeScaffold(vm: LibraryViewModel, title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        AppHeader(title) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
        ) { content() }
    }
}

// ---------------------------------------------------------------- Reproductor

@Composable
fun TapePlayerScreen(vm: LibraryViewModel, gameId: Long) {
    val all by vm.games.collectAsState()
    val game = all.firstOrNull { it.id == gameId } ?: return
    val files = remember(game.allFiles) { tapeFiles(game) }
    if (files.isEmpty()) { LaunchedEffect(Unit) { vm.back() }; return }
    var side by remember { mutableStateOf(files.first()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Pantalla siempre encendida mientras se está en el reproductor
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    var report by remember { mutableStateOf<TapeTools.Report?>(null) }
    var player by remember { mutableStateOf<TapePlayer?>(null) }
    var failed by remember { mutableStateOf(false) }
    val wav = remember(side) { File(context.cacheDir, "cinta_${game.id}_${files.indexOf(side)}.wav") }

    // Generar el audio de la cara elegida
    LaunchedEffect(side) {
        player?.release(); player = null; report = null; failed = false
        val r = withContext(Dispatchers.IO) { TapeTools.scan(side, wav) }
        if (r == null || r.totalSamples == 0L) { failed = true; return@LaunchedEffect }
        report = r
        player = TapePlayer(wav, r.rate, r.totalSamples, r.stops)
    }
    DisposableEffect(Unit) { onDispose { player?.release() } }

    // Estado que se refresca mientras suena
    var pos by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var stopped by remember { mutableStateOf(false) }
    var invert by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (true) {
            player?.let { pos = it.position; playing = it.playing; stopped = it.stoppedByTape }
            delay(100)
        }
    }

    TapeScaffold(vm, "Tocar la cinta") {
        Text(game.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SidePicker(game, files, side) { side = it }

        val r = report
        val p = player
        when {
            failed -> Text("No se ha podido leer esta cinta.", color = MaterialTheme.colorScheme.error)
            r == null || p == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text("Preparando el audio de la cinta…")
            }
            else -> {
                val seconds = pos.toDouble() / r.rate
                val current = r.blockAt(pos)
                // «Pantalla» del magnetófono
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.Black).padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${TapeTools.clock(seconds)} / ${TapeTools.clock(r.totalSamples.toDouble() / r.rate)}",
                            fontFamily = FontFamily.Monospace, fontSize = 28.sp, color = ZxColors.Yellow,
                        )
                        Spacer(Modifier.weight(1f))
                        RainbowStripes(stripe = 6.dp)
                    }
                    Text(
                        current?.let { blockTitle(it) } ?: "",
                        fontFamily = FontFamily.Monospace, color = ZxColors.Cyan, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (stopped) Text(
                        "La cinta se ha parado sola (multicarga). Pulsa Reproducir cuando el juego lo pida.",
                        color = ZxColors.Yellow, style = MaterialTheme.typography.bodySmall,
                    )
                }
                var dragging by remember { mutableStateOf<Float?>(null) }
                Slider(
                    value = dragging ?: (pos.toFloat() / r.totalSamples).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = { dragging?.let { p.seek((it * r.totalSamples).toLong()) }; dragging = null },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        // Al principio del bloque actual o, si ya se está ahí, al anterior
                        val starts = r.audible.map { it.startSample }
                        val prev = starts.lastOrNull { it < pos - r.rate / 2 } ?: 0L
                        p.seek(prev)
                    }) { Icon(Icons.Default.SkipPrevious, "Bloque anterior") }
                    Button(
                        onClick = { if (playing) p.pause() else p.play(); playing = !playing },
                        modifier = Modifier.testTag("tapePlay"),
                    ) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (playing) "Pausa" else "Reproducir", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = {
                        r.audible.firstOrNull { it.startSample > pos + r.rate / 10 }?.let { p.seek(it.startSample) }
                    }) { Icon(Icons.Default.SkipNext, "Bloque siguiente") }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Invertir la señal (prueba si no carga)", Modifier.weight(1f))
                    Switch(checked = invert, onCheckedChange = { invert = it; p.invert = it })
                }

                SectionTitle("Cómo cargarla en un Spectrum")
                Text(
                    "1. Une la salida de auriculares del móvil o tableta con la entrada EAR del Spectrum (cable jack de 3,5 mm).\n" +
                        "2. Sube el volumen al máximo o casi.\n" +
                        "3. En el Spectrum escribe LOAD \"\" y pulsa ENTER (en el 128, elige «Cargador de cinta»).\n" +
                        "4. Pulsa Reproducir. Si la cinta tiene paradas, el reproductor se detiene solo en ellas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SectionTitle("Bloques")
                r.audible.forEach { b ->
                    val active = b == current
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(if (active) ZxColors.SurfaceHigh else Color.Transparent)
                            .clickable { p.seek(b.startSample) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(TapeTools.clock(b.startSample.toDouble() / r.rate), fontFamily = FontFamily.Monospace, color = ZxColors.Yellow, modifier = Modifier.width(56.dp))
                        Text(blockTitle(b), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (b.turbo) Text("turbo", color = ZxColors.Yellow, style = MaterialTheme.typography.labelSmall)
                    }
                }

                SectionTitle("Guardar el audio")
                ExportButtons(context, scope, wav, safeFileName(game.title + if (files.size > 1) " - " + sideLabel(game, side) else "") + ".wav")
            }
        }
    }
}

private fun blockTitle(b: TapeTools.Block): String = when {
    b.headerKind >= 0 -> "${b.kindLabel}: ${b.name}"
    b.bytes > 0 -> "${b.description} · ${b.bytes} bytes"
    else -> b.description
}

fun safeFileName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), " ").replace(Regex("\\s+"), " ").trim().ifBlank { "cinta" }

/** «Guardar en Descargas» y «Compartir» para un fichero ya generado. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportButtons(context: Context, scope: kotlinx.coroutines.CoroutineScope, file: File, name: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = {
            scope.launch {
                val where = withContext(Dispatchers.IO) { Exporter.saveToDownloads(context, file, name) }
                Toast.makeText(context, where?.let { "Guardado en $it" } ?: "No se ha podido guardar", Toast.LENGTH_LONG).show()
            }
        }) { Text("Guardar en Descargas") }
        OutlinedButton(onClick = {
            scope.launch {
                val copy = withContext(Dispatchers.IO) { File(Exporter.workDir(context), name).also { file.copyTo(it, overwrite = true) } }
                runCatching { Exporter.share(context, copy) }
            }
        }) { Text("Compartir") }
    }
}

// ---------------------------------------------------------------- Inspector

@Composable
fun TapeInfoScreen(vm: LibraryViewModel, gameId: Long) {
    val all by vm.games.collectAsState()
    val game = all.firstOrNull { it.id == gameId } ?: return
    val files = remember(game.allFiles) { tapeFiles(game) }
    if (files.isEmpty()) { LaunchedEffect(Unit) { vm.back() }; return }
    var side by remember { mutableStateOf(files.first()) }
    var report by remember { mutableStateOf<TapeTools.Report?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(side) {
        loading = true
        report = withContext(Dispatchers.IO) { TapeTools.scan(side) }
        loading = false
    }

    TapeScaffold(vm, "Información de la cinta") {
        Text(game.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        SidePicker(game, files, side) { side = it }
        val r = report
        when {
            loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            r == null -> Text("No se ha podido leer esta cinta.", color = MaterialTheme.colorScheme.error)
            else -> TapeReport(side, r)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TapeReport(path: String, r: TapeTools.Report) {
    val file = File(path)
    val ext = file.extension.uppercase()
    val version = remember(path) { TapeTools.tzxVersion(path) }
    val programs = r.programs
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Stat("Formato", ext + (version?.let { " v$it" } ?: ""), ZxColors.Green)
        Stat("Tamaño", if (file.length() < 1024) "${file.length()} bytes" else "${file.length() / 1024} KB")
        Stat("Bloques", r.blocks.size.toString())
        Stat("Programas", if (programs.isEmpty()) "—" else programs.size.toString())
        Stat("Carga turbo", if (r.turbo) "Sí" else "No", if (r.turbo) ZxColors.Yellow else ZxColors.Green)
        Stat("Speedlock", if (r.speedlock) "Sí" else "No", if (r.speedlock) ZxColors.Red else ZxColors.Green)
        Stat("Paradas de cinta", if (r.stops.isEmpty()) "Ninguna" else r.stops.size.toString(), if (r.stops.isEmpty()) ZxColors.Green else ZxColors.Yellow)
        Stat("Duración real", TapeTools.clock(r.seconds))
    }
    if (programs.isNotEmpty()) {
        SectionTitle("Programas")
        Text(programs.joinToString(" · "), color = ZxColors.Cyan)
    }
    if (r.info.isNotEmpty()) {
        SectionTitle("Datos de la cinta")
        r.info.forEach { (k, v) -> InfoLine(TapeTools.infoLabel(k), v) }
    }
    if (r.stops.isNotEmpty()) {
        Text(
            "Multicarga: la cinta pide pararse ${r.stops.size} ${if (r.stops.size == 1) "vez" else "veces"}. En el emulador no hay que hacer nada; al tocarla en un Spectrum real, el reproductor se para solo.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    if (r.turbo && file.extension.lowercase() != "tap") {
        Text(
            "Lleva bloques con carga no estándar: conviene conservarla en TZX; al pasarla a TAP podría no cargar.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    SectionTitle("Bloques")
    r.blocks.forEach { b ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${b.index + 1}", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (b.headerKind >= 0) "${b.kindLabel}: ${b.name}" else b.description,
                    color = if (b.headerKind >= 0) ZxColors.Green else if (b.turbo) ZxColors.Yellow else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val details = listOfNotNull(
                    if (b.headerKind >= 0) b.description else null,
                    if (b.bytes > 0) "${b.bytes} bytes" else null,
                    if (b.tstates > 0) "%.1f s".format(b.seconds) else null,
                ).joinToString(" · ")
                if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (b.turbo) Text("turbo", color = ZxColors.Yellow, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(
        Modifier.widthIn(min = 140.dp).clip(RoundedCornerShape(10.dp)).background(ZxColors.Surface).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = FontFamily.Monospace, fontSize = 18.sp, color = color)
    }
}

// ---------------------------------------------------------------- Exportar

/** Opciones de exportación de las cintas del juego. */
@Composable
fun ExportDialog(game: Game, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files = remember(game.allFiles) { tapeFiles(game) }
    var result by remember { mutableStateOf<File?>(null) }
    var working by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val base = safeFileName(game.title)

    fun run(name: String, job: (File) -> Boolean, warn: (() -> String?)? = null) {
        working = true
        scope.launch {
            val out = File(Exporter.workDir(context), name)
            var w: String? = null
            val ok = withContext(Dispatchers.IO) { out.delete(); w = warn?.invoke(); job(out) && out.length() > 0 }
            working = false
            if (ok) { result = out; note = w } else Toast.makeText(context, "No se ha podido generar el archivo", Toast.LENGTH_LONG).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (result == null) "Exportar" else "Archivo listo") },
        text = {
            Column {
                val done = result
                when {
                    working -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text("Generando…")
                    }
                    done != null -> {
                        Text(done.name, fontWeight = FontWeight.Bold)
                        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ZxColors.Yellow, modifier = Modifier.padding(top = 4.dp)) }
                        Spacer(Modifier.height(12.dp))
                        ExportButtons(context, scope, done, done.name)
                    }
                    else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Para llevar el juego a un Spectrum Next, a un divMMC o a otro emulador.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        files.forEach { f ->
                            val label = if (files.size > 1) " (${sideLabel(game, f)})" else ""
                            val suffix = if (files.size > 1) " - " + safeFileName(sideLabel(game, f)) else ""
                            if (!f.lowercase().endsWith(".tap")) OutlinedButton(onClick = {
                                run("$base$suffix.tap", { TapeTools.convert(f, it, "tap") }, {
                                    val lost = TapeTools.lostInTap(f)
                                    if (lost > 0) "Aviso: $lost bloques con carga especial no caben en un TAP; puede que no cargue. Mejor usa el TZX." else null
                                })
                            }, Modifier.fillMaxWidth()) { Text("Guardar como TAP$label") }
                            if (!f.lowercase().endsWith(".tzx")) OutlinedButton(onClick = {
                                run("$base$suffix.tzx", { TapeTools.convert(f, it, "tzx") })
                            }, Modifier.fillMaxWidth()) { Text("Guardar como TZX$label") }
                        }
                        if (files.size > 1) {
                            OutlinedButton(onClick = { run("$base.tzx", { TapeTools.merge(files, it, "tzx") }) }, Modifier.fillMaxWidth()) {
                                Text("Unir las ${files.size} caras en un TZX")
                            }
                            OutlinedButton(onClick = {
                                run("$base.tap", { TapeTools.merge(files, it, "tap") }, {
                                    val lost = files.sumOf { TapeTools.lostInTap(it).coerceAtLeast(0) }
                                    if (lost > 0) "Aviso: $lost bloques con carga especial no caben en un TAP; puede que no cargue. Mejor usa el TZX." else null
                                })
                            }, Modifier.fillMaxWidth()) { Text("Unir las ${files.size} caras en un TAP") }
                        }
                        files.forEach { f ->
                            val label = if (files.size > 1) " (${sideLabel(game, f)})" else ""
                            val suffix = if (files.size > 1) " - " + safeFileName(sideLabel(game, f)) else ""
                            OutlinedButton(onClick = { run("$base$suffix.wav", { TapeTools.scan(f, it) != null }) }, Modifier.fillMaxWidth()) {
                                Text("Audio WAV$label")
                            }
                        }
                        OutlinedButton(onClick = {
                            run(File(files.first()).name.let { n -> if (files.size > 1) "$base.zip" else n }, { out ->
                                if (files.size > 1) {
                                    java.util.zip.ZipOutputStream(out.outputStream()).use { z ->
                                        files.forEach { f -> z.putNextEntry(java.util.zip.ZipEntry(File(f).name)); File(f).inputStream().use { it.copyTo(z) }; z.closeEntry() }
                                    }
                                } else File(files.first()).copyTo(out, overwrite = true)
                                true
                            })
                        }, Modifier.fillMaxWidth()) { Text(if (files.size > 1) "Archivos originales (.zip)" else "Archivo original") }
                    }
                }
            }
        },
        confirmButton = {
            if (result != null) TextButton(onClick = { result = null; note = null }) { Text("Otra opción") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}
