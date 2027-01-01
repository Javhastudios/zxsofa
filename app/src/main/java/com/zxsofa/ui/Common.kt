package com.zxsofa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.io.File

/** Portada local del juego o, si no tiene, una "caja" generada con el título. */
@Composable
fun GameCover(title: String, path: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (path != null && File(path).exists()) {
            AsyncImage(
                model = File(path),
                contentDescription = title,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            PlaceholderCover(title)
        }
    }
}

@Composable
private fun PlaceholderCover(title: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF202028), Color(0xFF0A0A0C)))),
    ) {
        Text(
            title,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(12.dp),
        )
        RainbowStripes(Modifier.align(Alignment.BottomEnd).padding(8.dp), stripe = 5.dp)
    }
}

/** Imagen remota con espejos alternativos: si una URL falla prueba la siguiente. */
@Composable
fun RemoteImage(urls: List<String>, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    var index by remember(urls) { mutableIntStateOf(0) }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (index < urls.size) {
            AsyncImage(
                model = urls[index],
                contentDescription = null,
                contentScale = contentScale,
                onError = { index++ },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("Sin imagen", color = Color.Gray, fontSize = 12.sp)
        }
    }
}

/** Modificador que resalta el elemento con foco (mando de TV / D-pad). */
@Composable
fun Modifier.focusHighlight(interaction: MutableInteractionSource, shape: RoundedCornerShape = RoundedCornerShape(12.dp)): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    return this.then(
        if (focused) Modifier.border(BorderStroke(3.dp, ZxColors.Yellow), shape) else Modifier
    )
}

/** Fila "Etiqueta: [valor ▼]" con menú desplegable; funciona con táctil y con D-pad. */
@Composable
fun <T> SelectorRow(
    label: String,
    value: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Box {
            OutlinedButton(onClick = { open = true }) {
                Text(optionLabel(value))
                Icon(Icons.Default.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { opt ->
                    DropdownMenuItem(text = { Text(optionLabel(opt)) }, onClick = { open = false; onSelect(opt) })
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
fun InfoLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.Start) {
        Text("$label: ", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(value)
    }
}

@Composable
fun AppHeader(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RainbowStripes(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(2.dp)), stripe = 4.dp)
        }
        actions()
    }
}

/** Portadas animadas en revistas y recopilaciones (Ajustes). */
val animatedCoversPref = androidx.compose.runtime.mutableStateOf(true)

/**
 * Portada de un juego. En las cintas de revista y recopilaciones va pasando, con un
 * fundido, de la portada a las carátulas de los juegos que trae; las revistas llevan
 * además su distintivo («MicroHobby nº 45»).
 */
@Composable
fun GameArt(
    game: com.zxsofa.data.Game,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    showBadge: Boolean = true,
    small: Boolean = false,
) {
    // Imagen y, para las de los juegos de la cinta, su nombre
    val frames = remember(game.coverPath, game.contents) {
        listOfNotNull(game.coverPath?.let { it to null }) +
            game.contents.filter { it.cover != null }.map { it.cover!! to it.name }
    }.distinctBy { it.first }
    val animate = animatedCoversPref.value && frames.size > 1
    var index by remember(game.id, frames) { mutableIntStateOf(0) }
    if (animate) {
        androidx.compose.runtime.LaunchedEffect(game.id, frames) {
            // Cada portada a su ritmo, para que no cambien todas a la vez
            kotlinx.coroutines.delay(1200L + (game.id % 7) * 650L)
            while (true) {
                kotlinx.coroutines.delay(4500)
                index = (index + 1) % frames.size
            }
        }
    }
    val current = if (animate) index.coerceIn(frames.indices) else 0
    // El pack se queda siempre de fondo; la portada de cada juego aparece
    // encima, entera y con su forma, como una carta apoyada delante de la caja.
    val packCover = game.coverPath
    val cardFrame = frames.getOrNull(current)?.takeIf { it.first != packCover }
    val dim by androidx.compose.animation.core.animateFloatAsState(
        if (cardFrame != null) 0.55f else 0f,
        androidx.compose.animation.core.tween(700), label = "oscurecer",
    )
    Box(modifier.background(Color.Black)) {
        GameCover(game.title, packCover ?: frames.firstOrNull()?.first, Modifier.fillMaxSize(), contentScale)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        androidx.compose.animation.AnimatedContent(
            targetState = cardFrame,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(600)) +
                    androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(600), initialScale = 0.88f)) togetherWith
                    (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(450)) +
                        androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(450), targetScale = 1.06f))
            },
            contentAlignment = Alignment.Center,
            label = "carta",
        ) { frame ->
            if (frame != null) CoverCard(game.title, frame.first, frame.second, small)
            else Box(Modifier.fillMaxSize())
        }
        val badge = game.magazineBadge
        if (showBadge && badge != null) MagazineBadge(badge, small, Modifier.align(Alignment.TopStart))
    }
}

/** Proporción (ancho/alto) de una imagen sin cargarla entera. */
private val aspectCache = java.util.concurrent.ConcurrentHashMap<String, Float>()
private fun imageAspect(path: String): Float = aspectCache.getOrPut(path) {
    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { android.graphics.BitmapFactory.decodeFile(path, o) }
    if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() / o.outHeight else 0.72f
}

/** Portada de un juego de la cinta, entera, con sombra y su nombre debajo. */
@Composable
private fun CoverCard(title: String, path: String, caption: String?, small: Boolean) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val aspect = remember(path) { imageAspect(path) }
        val showCaption = caption != null && !small && maxHeight > 90.dp
        val captionSpace = if (showCaption) 22.dp else 0.dp
        val availH = (maxHeight - captionSpace) * 0.86f
        val availW = maxWidth * 0.86f
        val captionW = maxWidth * 0.9f
        var h = availH
        var w = h * aspect
        if (w > availW) { w = availW; h = w / aspect }
        val shape = RoundedCornerShape(if (small) 3.dp else 5.dp)
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameCover(
                caption ?: title, path,
                Modifier.width(w).height(h)
                    .shadow(if (small) 6.dp else 14.dp, shape)
                    .clip(shape)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), shape),
                ContentScale.Crop,
            )
            if (showCaption) {
                Text(
                    caption!!,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(captionW).height(captionSpace).padding(top = 5.dp),
                )
            }
        }
    }
}

/** Distintivo de cinta de revista: rayas del Spectrum y el nombre. */
@Composable
fun MagazineBadge(text: String, small: Boolean = false, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(if (small) 3.dp else 6.dp)
            .clip(RoundedCornerShape(if (small) 4.dp else 6.dp))
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(horizontal = if (small) 4.dp else 7.dp, vertical = if (small) 2.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RainbowStripes(stripe = if (small) 3.dp else 4.dp)
        Spacer(Modifier.width(if (small) 4.dp else 6.dp))
        Text(text, color = Color.White, fontSize = if (small) 9.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
