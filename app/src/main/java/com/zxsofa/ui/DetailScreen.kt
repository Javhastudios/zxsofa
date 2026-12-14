package com.zxsofa.ui

import com.zxsofa.data.TapeSplitter
import com.zxsofa.data.Sides
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import java.io.File
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zxsofa.data.Game
import com.zxsofa.data.JoyMode
import com.zxsofa.emu.ZxKeyboard
import java.text.DateFormat
import java.util.Date

@Composable
fun DetailScreen(
    vm: LibraryViewModel,
    gameId: Long,
    onPlay: (Game, Boolean) -> Unit,
    onPlayItem: (Game, com.zxsofa.data.TapeItem) -> Unit = { _, _ -> },
) {
    val all by vm.games.collectAsState()
    val game = all.firstOrNull { it.id == gameId }
    if (game == null) {
        LaunchedEffect(Unit) { vm.back() }
        return
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val hasSave = vm.repo.autoStateFile(game.id).exists()
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(game.id) { runCatching { playFocus.requestFocus() } }

    Column(Modifier.fillMaxSize()) {
        AppHeader(game.title) {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > 640.dp
            val cover = @Composable { m: Modifier ->
                GameArt(game, m.clip(RoundedCornerShape(12.dp)))
            }
            val info = @Composable {
                Column {
                    if (game.subtitle.isNotBlank()) Text(game.subtitle, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    PlayButtons(game, hasSave, playFocus, onPlay)
                    Spacer(Modifier.height(12.dp))
                    ActionButtons(vm, game, onDelete = { confirmDelete = true })
                    TapeContents(vm, game, onPlayItem)

                    SectionTitle("Ficha")
                    InfoLine("Género", game.genre)
                    InfoLine("Modelo", game.machine.label)
                    InfoLine("Controles", controlsSummary(game))
                    InfoLine("Fichero", game.fileName)
                    InfoLine("Cintas", if (game.extraFiles.isNotEmpty()) "${game.allFiles.size} (cámbialas en el menú de pausa)" else null)
                    InfoLine("Partidas", if (game.playCount > 0) "${game.playCount}" else null)
                    InfoLine("Última vez", if (game.lastPlayed > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(game.lastPlayed)) else null)
                    InfoLine("ZXDB", game.zxdbId)
                    DocsAndPokes(vm, game)
                    if (!game.notes.isNullOrBlank()) {
                        SectionTitle("Notas")
                        Text(game.notes)
                    }
                    if (game.screenPath != null) {
                        SectionTitle("Pantalla de carga")
                        GameCover(game.title, game.screenPath, Modifier.width(320.dp).aspectRatio(4f / 3f).clip(RoundedCornerShape(8.dp)))
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    cover(Modifier.width(300.dp).aspectRatio(0.78f))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { info() }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    cover(Modifier.fillMaxWidth().aspectRatio(1f))
                    Spacer(Modifier.height(16.dp))
                    info()
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar «${game.title}»?") },
            text = { Text("Se borrarán el juego, su portada y las partidas guardadas.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.back(); vm.delete(game) }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun PlayButtons(game: Game, hasSave: Boolean, playFocus: FocusRequester, onPlay: (Game, Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (hasSave) {
            Button(onClick = { onPlay(game, true) }, modifier = Modifier.focusRequester(playFocus)) {
                Icon(Icons.Default.Restore, null); Spacer(Modifier.width(8.dp)); Text("Continuar")
            }
            FilledTonalButton(onClick = { onPlay(game, false) }) {
                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Empezar de nuevo")
            }
        } else {
            Button(onClick = { onPlay(game, false) }, modifier = Modifier.focusRequester(playFocus)) {
                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Jugar", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionButtons(vm: LibraryViewModel, game: Game, onDelete: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.navigate(Screen.CoverSearch(game.id)) }) {
            Icon(Icons.Default.ImageSearch, null); Spacer(Modifier.width(6.dp)); Text("Buscar portada")
        }
        OutlinedButton(onClick = { vm.identify(game) }, enabled = game.id !in vm.identifying) {
            Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Identificar")
        }
        OutlinedButton(onClick = { vm.navigate(Screen.Edit(game.id)) }) {
            Icon(Icons.Default.Edit, null); Spacer(Modifier.width(6.dp)); Text("Editar")
        }
        OutlinedButton(onClick = { vm.toggleFavorite(game) }) {
            Icon(if (game.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null)
            Spacer(Modifier.width(6.dp)); Text(if (game.favorite) "Favorito" else "Marcar favorito")
        }
        // Herramientas de cinta
        val hasTape = remember(game.allFiles) { tapeFiles(game).isNotEmpty() }
        var exporting by remember { mutableStateOf(false) }
        if (hasTape) {
            OutlinedButton(onClick = { vm.navigate(Screen.TapePlayer(game.id)) }) {
                Icon(Icons.Default.Speaker, null); Spacer(Modifier.width(6.dp)); Text("Tocar en un Spectrum real")
            }
            OutlinedButton(onClick = { vm.navigate(Screen.TapeInfo(game.id)) }) {
                Icon(Icons.Default.Info, null); Spacer(Modifier.width(6.dp)); Text("Información de la cinta")
            }
            OutlinedButton(onClick = { exporting = true }) {
                Icon(Icons.Default.IosShare, null); Spacer(Modifier.width(6.dp)); Text("Exportar")
            }
        }
        if (exporting) ExportDialog(game) { exporting = false }
        // Recopilaciones: separar los programas solo si el usuario lo pide
        val programs by produceState(emptyList<TapeSplitter.Program>(), game.allFiles) {
            value = withContext(Dispatchers.IO) { TapeSplitter.programs(game.allFiles) }
        }
        var splitting by remember { mutableStateOf(false) }
        if (programs.size >= 2) {
            OutlinedButton(onClick = { splitting = true }) {
                Icon(Icons.Default.CallSplit, null); Spacer(Modifier.width(6.dp)); Text("Separar programas (${programs.size})")
            }
        }
        if (splitting) SplitDialog(game, programs, onDismiss = { splitting = false }) { chosen, deleteOriginal ->
            splitting = false
            vm.splitCompilation(game, chosen, deleteOriginal)
        }
        OutlinedButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, null); Spacer(Modifier.width(6.dp)); Text("Eliminar")
        }
    }
}

/** Elegir qué programas de una recopilación pasan a ser juegos aparte. */
@Composable
private fun SplitDialog(
    game: Game,
    programs: List<TapeSplitter.Program>,
    onDismiss: () -> Unit,
    onSplit: (List<TapeSplitter.Program>, Boolean) -> Unit,
) {
    val chosen = remember { mutableStateListOf<Int>().apply { addAll(programs.indices) } }
    var deleteOriginal by remember { mutableStateOf(false) }
    val multiFile = game.allFiles.size > 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Separar programas") },
        text = {
            Column {
                Text(
                    "Cada programa marcado se añade a la colección como un juego aparte, con su cargador y sus bloques.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { chosen.clear(); chosen.addAll(programs.indices) }) { Text("Todos") }
                    TextButton(onClick = { chosen.clear() }) { Text("Ninguno") }
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(programs.size) { i ->
                        val p = programs[i]
                        val on = i in chosen
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(value = on, onValueChange = { if (it) chosen.add(i) else chosen.remove(i) })
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(TapeSplitter.prettyName(p.name), style = MaterialTheme.typography.bodyLarge)
                                val side = if (multiFile) Sides.label(p.sourcePath, game.allFiles.indexOf(p.sourcePath)) + " · " else ""
                                Text(
                                    side + "${p.blocks} bloques · " + (if (p.size < 1024) "${p.size} bytes" else "${p.size / 1024} KB") + if (p.turbo) " · turbo" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(value = deleteOriginal, onValueChange = { deleteOriginal = it }).padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = deleteOriginal, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Borrar después la cinta completa", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSplit(chosen.sorted().map { programs[it] }, deleteOriginal) }, enabled = chosen.isNotEmpty()) {
                Text("Separar ${chosen.size}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun controlsSummary(g: Game): String {
    val c = g.controls
    return if (c.mode == JoyMode.KEYS) {
        val k = listOf(c.up, c.down, c.left, c.right).joinToString("") { ZxKeyboard.coreKeyLabel(it).take(1) }
        "Teclas $k + ${ZxKeyboard.coreKeyLabel(c.fire)}"
    } else c.mode.label
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocsAndPokes(vm: LibraryViewModel, game: Game) {
    val context = LocalContext.current
    var choosePok by remember { mutableStateOf(false) }
    val pickDocs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addDocs(game, it) }
    val pickPok = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.setPokFromUri(game, uri) }

    val savedInlay = remember(game.docs) { vm.repo.fullInlay(game) }
    // Se puede recortar si hay inlay guardado o si la portada actual es apaisada
    val wideCover = remember(game.coverPath) { (com.zxsofa.net.CoverCrop.aspect(game.coverPath) ?: 0f) > 1.1f }
    val fullInlay = savedInlay ?: if (wideCover) game.coverPath?.let { File(it) } else null
    var cropping by remember { mutableStateOf(false) }
    if (fullInlay != null) {
        OutlinedButton(onClick = { cropping = true }, modifier = Modifier.padding(top = 8.dp)) { Text("Ajustar o quitar el recorte de la carátula") }
    }
    if (cropping && fullInlay != null) {
        CropDialog(
            fullInlay,
            onDismiss = { cropping = false },
            onSave = { pos -> cropping = false; vm.recropCover(game, pos) },
            onUseFull = { cropping = false; vm.useFullInlay(game) },
        )
    }

    SectionTitle("Instrucciones y documentos")
    if (game.docs.isEmpty()) {
        Text("Sin documentos. Búscalos en ZXDB o añade los tuyos (PDF, TXT o imágenes).", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    game.docs.forEach { path ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { context.startActivity(MagazineActivity.docIntent(context, path, File(path).name)) },
                modifier = Modifier.weight(1f),
            ) { Text("📄 " + File(path).name, maxLines = 1) }
            TextButton(onClick = { vm.removeDoc(game, path) }) { Text("Quitar") }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        OutlinedButton(onClick = { vm.fetchInstructions(game) }) { Text("Buscar en ZXDB") }
        OutlinedButton(onClick = { runCatching { pickDocs.launch(arrayOf("*/*")) } }) { Text("Añadir documento") }
    }

    SectionTitle("POKEs (trucos)")
    val count = remember(game.pokPath) { vm.repo.pokCount(game.pokPath) }
    if (game.pokPath != null) {
        Text("$count trucos disponibles. Actívalos durante la partida desde el menú de pausa.")
    } else {
        Text("Sin POKEs. Búscalos en The Tipshop o añade un fichero .pok.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        OutlinedButton(onClick = { choosePok = true }) { Text("Buscar POKEs") }
        OutlinedButton(onClick = { runCatching { pickPok.launch(arrayOf("*/*")) } }) { Text("Añadir .pok") }
        if (game.pokPath != null) TextButton(onClick = { vm.removePok(game) }) { Text("Quitar POKEs") }
    }

    if (choosePok) {
        val candidates = remember(game.title) { vm.repo.finder.pokCandidates(game.title, game.year) }
        AlertDialog(
            onDismissRequest = { choosePok = false },
            title = { Text("POKEs de The Tipshop") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (candidates.isEmpty()) Text("No hay POKEs para «${game.title}». Prueba a corregir el título en Editar.")
                    candidates.forEach { c ->
                        TextButton(onClick = { choosePok = false; vm.setPokFromTipshop(game, c) }) {
                            Text(c.substringAfterLast('/').removeSuffix(".pok"))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosePok = false }) { Text("Cerrar") } },
        )
    }
}

/** Elegir qué parte del inlay desplegado es la portada. */
@Composable
private fun CropDialog(full: File, onDismiss: () -> Unit, onSave: (Float) -> Unit, onUseFull: () -> Unit) {
    val bmp = remember(full) {
        val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
        android.graphics.BitmapFactory.decodeFile(full.absolutePath, o)
    }
    val initial = remember(full) { com.zxsofa.net.CoverCrop.guess(full) }
    var pos by remember(full) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajustar recorte") },
        text = {
            Column {
                if (bmp != null) {
                    val ratio = bmp.width.toFloat() / bmp.height
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(ratio)) {
                        androidx.compose.foundation.Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                        val winW = maxHeight * com.zxsofa.net.CoverCrop.RATIO
                        val x = (maxWidth - winW) * pos
                        // Oscurecemos lo que queda fuera del recorte
                        Box(Modifier.width(x).fillMaxHeight().background(Color(0x99000000)))
                        Box(Modifier.padding(start = x + winW).fillMaxSize().background(Color(0x99000000)))
                        Box(
                            Modifier.padding(start = x).width(winW).fillMaxHeight()
                                .border(3.dp, ZxColors.Yellow)
                        )
                    }
                }
                Text("Mueve el recuadro hasta la portada:", Modifier.padding(top = 10.dp))
                Slider(value = pos, onValueChange = { pos = it })
                TextButton(onClick = onUseFull) { Text("No recortar: usar la carátula completa (packs, cajas…)") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(pos) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** «Contenido de la cinta»: los juegos de una revista o recopilación, cada uno con su botón Jugar. */
@Composable
private fun TapeContents(vm: LibraryViewModel, game: Game, onPlayItem: (Game, com.zxsofa.data.TapeItem) -> Unit) {
    val wants = remember(game.title, game.genre, game.magazine) { vm.repo.wantsContents(game) }
    if (!wants && game.contents.isEmpty()) return
    if (tapeFiles(game).isEmpty()) return
    val busy = game.id in vm.contentsBusy
    LaunchedEffect(game.id) { if (game.contents.isEmpty()) vm.buildContents(game) }
    var editing by remember { mutableStateOf<Int?>(null) }

    SectionTitle("Contenido de la cinta")
    if (busy) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text("Buscando los juegos de la cinta…", style = MaterialTheme.typography.bodySmall)
    }
    if (game.contents.isEmpty() && !busy) {
        Text("No se han encontrado programas en la cinta.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val multi = game.allFiles.size > 1
    game.contents.forEachIndexed { i, item ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Tocar la carátula: buscar otra o poner una imagen propia
            GameCover(
                item.name, item.cover,
                Modifier.width(46.dp).height(58.dp).clip(RoundedCornerShape(6.dp))
                    .clickable { vm.navigate(Screen.CoverSearch(game.id, i)) },
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    item.year, item.publisher,
                    if (multi) Sides.label(game.allFiles.getOrElse(item.file) { "" }, item.file) else null,
                ).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { editing = i }) { Icon(Icons.Default.Edit, "Corregir") }
            FilledTonalButton(onClick = { onPlayItem(game, item) }) {
                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Jugar")
            }
        }
    }
    if (game.contents.isNotEmpty() && !busy) {
        TextButton(onClick = { vm.buildContents(game) }) { Text("Volver a leer la cinta") }
    }

    editing?.let { i ->
        val item = game.contents.getOrNull(i) ?: return@let
        var name by remember(i) { mutableStateOf(item.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Corregir juego") },
            text = {
                Column {
                    Text("En la cinta se llama «${item.tapeName}». Escribe el nombre del juego para buscarlo en ZXDB.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth().tvEscape())
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { editing = null; vm.navigate(Screen.CoverSearch(game.id, i)) }) {
                        Icon(Icons.Default.ImageSearch, null); Spacer(Modifier.width(6.dp)); Text("Cambiar carátula")
                    }
                }
            },
            confirmButton = {
                Button(onClick = { vm.editContentItem(game, i, name, remove = false); editing = null }, enabled = name.isNotBlank()) { Text("Buscar y guardar") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.editContentItem(game, i, null, remove = true); editing = null }) { Text("Quitar de la lista") }
                    TextButton(onClick = { editing = null }) { Text("Cancelar") }
                }
            },
        )
    }
}
