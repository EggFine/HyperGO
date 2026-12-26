package com.eggfine.hypergo.ui.screens.modules

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The Alive wallpapers: one moving preview at the top and every design below it. */
@Composable
internal fun FlymeAlivePage(contentPadding: PaddingValues, modifier: Modifier) {
    val context = LocalContext.current
    val settings = remember { AliveSettings.of(context) }
    val toast = flymeToast()
    var chosen by rememberSaveable { mutableStateOf(settings.wallpaper.id) }
    val wallpaper = AliveCatalog.find(chosen)
    var scene by rememberSaveable { mutableStateOf(AliveScene.KEYGUARD) }
    var version by remember { mutableIntStateOf(settings.version) }
    var active by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) {
        active = settings.wallpaper.id.takeIf { inUse(context) }
        onPauseOrDispose { }
    }
    val pick: (AliveWallpaper) -> Unit = {
        chosen = it.id
        // Shows the change that the wallpaper is about.
        if (scene == AliveScene.AOD) scene = AliveScene.KEYGUARD
    }
    val originals = rememberOriginals { version = settings.version }
    // A setting of the photo or the words shows its effect at once.
    fun changed(series: AliveSeries, on: AliveScene?) {
        version = settings.version
        chosen = AliveCatalog.of(series).first().id
        if (on != null) scene = on
    }
    HyperGoPageList(contentPadding, modifier) {
        item("alive_preview") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                PhonePreview(wallpaper, scene, version)
                SceneTabs(scene) { scene = it }
                Text(stringResource(wallpaper.series.hint()), Modifier.padding(top = 4.dp, bottom = 16.dp).widthIn(max = 420.dp),
                    color = LocalHyperGoColors.current.secondaryText, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                val ready = !wallpaper.needsOriginal || remember(version, chosen) { OriginalFiles.hasFlower(context, wallpaper.variant) }
                val used = active == wallpaper.id
                FlymeFootButton(
                    stringResource(if (!ready) R.string.alive_import_first else if (used) R.string.alive_in_use else R.string.alive_apply),
                    if (ready) !used else !originals.busy, Modifier.padding(horizontal = 36.dp).padding(bottom = 16.dp)
                ) { if (ready) apply(context, settings, wallpaper, toast) { active = wallpaper.id } else originals.open() }
            }
        }
        AliveSeries.entries.forEach { series ->
            item(series.name) {
                FlymeSection(stringResource(series.title))
                when (series) {
                    AliveSeries.PHOTO -> AlivePhotoSettings(settings, version) { changed(series, it) }
                    AliveSeries.WORD -> AliveWordSettings(settings, version) { changed(series, it) }
                    else -> Designs(AliveCatalog.of(series), chosen, version, pick)
                }
            }
        }
        item("originals") {
            if (!originals.complete(version)) {
                FlymeSection(stringResource(R.string.alive_originals))
                FlymeGroup {
                    FlymeCommand(stringResource(R.string.alive_import),
                        stringResource(if (originals.busy) R.string.alive_importing else R.string.alive_import_hint),
                        enabled = !originals.busy, click = originals::open)
                }
            }
        }
    }
}

private fun AliveSeries.hint() = when (this) {
    AliveSeries.FLOWER -> R.string.alive_flower_hint
    AliveSeries.PHOENIX -> R.string.alive_phoenix_hint
    AliveSeries.COSMIC -> R.string.alive_cosmic_hint
    AliveSeries.BUBBLE -> R.string.alive_bubble_hint
    AliveSeries.MUSIC -> R.string.alive_music_hint
    AliveSeries.PHOTO -> R.string.alive_photo_hint
    AliveSeries.WORD -> R.string.alive_word_hint
}

private fun inUse(context: Context): Boolean = runCatching {
    WallpaperManager.getInstance(context).wallpaperInfo?.component == ComponentName(context, AliveWallpaperService::class.java)
}.getOrDefault(false)

/** An active Alive wallpaper changes on the spot. Otherwise the system asks once. */
private fun apply(context: Context, settings: AliveSettings, wallpaper: AliveWallpaper, toast: (Int, Boolean) -> Unit, changed: () -> Unit) {
    val active = inUse(context)
    settings.wallpaper = wallpaper
    if (active) {
        changed()
        toast(R.string.alive_applied, true)
        return
    }
    val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, AliveWallpaperService::class.java))
    runCatching { context.startActivity(intent) }.recoverCatching {
        context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
    }.onFailure { toast(R.string.alive_no_picker, false) }
}

@Composable
private fun PhonePreview(wallpaper: AliveWallpaper, scene: AliveScene, version: Int) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val window = LocalWindowInfo.current.containerSize
    val shape = RoundedCornerShape(26.dp)
    val stage = remember { AliveStage(context, endless = true) }
    DisposableEffect(stage) { onDispose { stage.release() } }
    LifecycleResumeEffect(stage) {
        stage.visible(true)
        onPauseOrDispose { stage.visible(false) }
    }
    val leaning = wallpaper.series == AliveSeries.BUBBLE || wallpaper.series == AliveSeries.WORD
    LifecycleResumeEffect(stage, leaning) {
        val tilt = AliveTilt(context, stage)
        if (leaning) tilt.start()
        onPauseOrDispose { tilt.stop() }
    }
    LaunchedEffect(stage, wallpaper) { stage.select(wallpaper) }
    LaunchedEffect(stage, scene) { stage.show(scene) }
    LaunchedEffect(stage, dark) { stage.dark(dark) }
    var seen by remember { mutableIntStateOf(version) }
    LaunchedEffect(stage, version) {
        if (seen != version) stage.refresh()
        seen = version
    }
    val ratio = window.width.toFloat() / window.height.coerceAtLeast(1)
    Box(
        Modifier.height(384.dp).aspectRatio(ratio.coerceIn(.42f, .62f), matchHeightConstraintsFirst = true)
            .clip(shape).background(Color.Black).border(.5.dp, LocalHyperGoColors.current.primaryText.copy(.12f), shape),
        contentAlignment = Alignment.TopCenter
    ) {
        AndroidEmbeddedExternalSurface(Modifier.fillMaxSize(), isOpaque = true) {
            onSurface { surface, width, height ->
                stage.attach(surface, width, height)
                surface.onChanged { w, h -> stage.resize(w, h) }
                surface.onDestroyed { stage.detach() }
            }
        }
        val clock by animateFloatAsState(if (scene == AliveScene.KEYGUARD) 1f else 0f, label = "clock")
        PreviewClock(Modifier.padding(top = 44.dp).alpha(clock))
    }
}

@Composable
private fun PreviewClock(modifier: Modifier) {
    val now by produceState(LocalTime.now()) {
        while (true) {
            value = LocalTime.now()
            delay(1000L * (60 - value.second))
        }
    }
    Text(remember(now) { DateTimeFormatter.ofPattern("HH:mm").format(now) }, modifier,
        color = Color.White.copy(.92f), fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun SceneTabs(scene: AliveScene, select: (AliveScene) -> Unit) = FlymeTabs(
    listOf(R.string.alive_scene_aod, R.string.alive_scene_lock, R.string.alive_scene_home).map { stringResource(it) },
    scene.ordinal, Modifier.padding(top = 12.dp)) { select(AliveScene.entries[it]) }

@Composable
private fun Designs(designs: List<AliveWallpaper>, chosen: String, version: Int, pick: (AliveWallpaper) -> Unit) {
    val first = remember(designs) { designs.indexOfFirst { it.id == chosen }.coerceAtLeast(0) }
    LazyRow(
        state = rememberLazyListState(first), contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).selectableGroup()
    ) {
        items(designs, key = { it.id }) { design -> Design(design, design.id == chosen, version) { pick(design) } }
    }
}

@Composable
private fun Design(design: AliveWallpaper, selected: Boolean, version: Int, click: () -> Unit) {
    val c = LocalHyperGoColors.current
    val ring by animateColorAsState(if (selected) c.accent else Color.Transparent, label = "design")
    Column(Modifier.width(THUMB_WIDTH + 8.dp).selectable(selected, role = Role.RadioButton, onClick = click),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.border(2.dp, ring, RoundedCornerShape(15.dp)).padding(4.dp)) { AliveStill(design, THUMB_WIDTH, version) }
        Text(stringResource(design.name), Modifier.padding(top = 6.dp, bottom = 4.dp),
            color = if (selected) c.accent else c.primaryText, fontSize = 13.sp, lineHeight = 17.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A still of the lock screen, drawn by the wallpaper itself. */
@Composable
internal fun AliveStill(design: AliveWallpaper, width: Dp, version: Int = 0) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val pixels = with(LocalDensity.current) { width.roundToPx() }
    val picture by produceState<Bitmap?>(null, design, dark, version, pixels) {
        value = AliveSnapshots.take(context, design, AliveScene.KEYGUARD, dark, pixels, (pixels / THUMB_RATIO).toInt())
    }
    Box(Modifier.size(width, width / THUMB_RATIO).clip(RoundedCornerShape(width * .16f))
        .background(LocalHyperGoColors.current.primaryText.copy(.06f))) {
        Crossfade(picture, label = "still") { still ->
            if (still != null) Image(remember(still) { still.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** Takes films and strokes out of the original packages. */
private class Originals(private val context: Context, private val choose: () -> Unit) {
    var busy by mutableStateOf(false)

    fun open() = choose()

    @Composable
    fun complete(version: Int): Boolean = remember(version) {
        OriginalFiles.hasFlowers(context) && OriginalFiles.hasClips(context) && OriginalFiles.hasStrokes(context)
    }
}

@Composable
private fun rememberOriginals(imported: () -> Unit): Originals {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val holder = remember { arrayOfNulls<Originals>(1) }
    val toast = flymeToast()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        holder[0]?.busy = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { OriginalFiles.import(context, uri) }.getOrDefault(false) }
            holder[0]?.busy = false
            toast(if (found) R.string.alive_import_done else R.string.alive_import_none, found)
            imported()
        }
    }
    return remember { Originals(context) { picker.launch(arrayOf("*/*")) }.also { holder[0] = it } }
}

private val THUMB_WIDTH = 76.dp
private const val THUMB_RATIO = 1220f / 2656f
