package com.zxsofa.ui

import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.zxsofa.data.Game
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        animatedCoversPref.value = vm.settings.animatedCovers
        setContent {
            ZXSofaTheme {
                MainContent(vm, onPlay = { game, resume -> play(game, resume) }, onPlayItem = { g, item -> playItem(g, item) })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Al volver de una partida: "jugado por última vez", partida guardada, etc.
        lifecycleScope.launch { vm.repo.refresh() }
    }

    private fun play(game: Game, resume: Boolean) {
        startActivity(EmulatorActivity.intent(this, game.id, resume))
    }

    /** Arranca la cinta directamente en uno de sus juegos (revistas y recopilaciones). */
    fun playItem(game: Game, item: com.zxsofa.data.TapeItem) {
        startActivity(EmulatorActivity.intent(this, game.id, false).putExtra("tapeFile", item.file).putExtra("tapeBlock", item.block))
    }
}

@Composable
private fun MainContent(vm: LibraryViewModel, onPlay: (Game, Boolean) -> Unit, onPlayItem: (Game, com.zxsofa.data.TapeItem) -> Unit) {
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    // Si la última vez la app se cerró por un error, se cuenta y se puede enviar
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.zxsofa.ZXSofaApp
    var crash by remember { mutableStateOf(app.lastCrash) }
    crash?.let { text ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { crash = null; app.lastCrash = null },
            title = { androidx.compose.material3.Text("La app se cerró la última vez") },
            text = {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.heightIn(max = 360.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())
                ) {
                    androidx.compose.material3.Text(
                        "Pulsa «Compartir» y envíame este texto para que pueda arreglarlo.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    )
                    androidx.compose.material3.Text(
                        text, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 11.sp,
                        modifier = androidx.compose.ui.Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_TEXT, text)
                    runCatching { context.startActivity(android.content.Intent.createChooser(send, "Enviar el error")) }
                }) { androidx.compose.material3.Text("Compartir") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { crash = null; app.lastCrash = null }) { androidx.compose.material3.Text("Cerrar") }
            },
        )
    }

    val pickGames = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importUris(uris)
    }
    val openPicker: () -> Unit = {
        try {
            pickGames.launch(arrayOf("*/*"))
        } catch (e: ActivityNotFoundException) {
            // Muchas Android TV no tienen selector de archivos: ofrecemos la vía Wi-Fi
            vm.message("Este dispositivo no tiene selector de archivos. Usa «Desde otro dispositivo».")
            vm.navigate(Screen.WifiImport)
        }
    }

    BackHandler(enabled = vm.backStack.size > 1) { vm.back() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val s = vm.current) {
                Screen.Catalog -> CatalogScreen(
                    vm,
                    onAddFile = openPicker,
                    onOpen = { vm.navigate(Screen.Detail(it.id)) },
                    onPlay = { onPlay(it, vm.repo.autoStateFile(it.id).exists()) },
                )
                is Screen.Detail -> DetailScreen(vm, s.gameId, onPlay = onPlay, onPlayItem = onPlayItem)
                is Screen.Edit -> EditScreen(vm, s.gameId)
                is Screen.CoverSearch -> CoverSearchScreen(vm, s.gameId, s.item)
                is Screen.TapePlayer -> TapePlayerScreen(vm, s.gameId)
                is Screen.TapeInfo -> TapeInfoScreen(vm, s.gameId)
                Screen.Settings -> SettingsScreen(vm)
                Screen.WifiImport -> WifiImportScreen(vm)
            }
        }
    }
}
