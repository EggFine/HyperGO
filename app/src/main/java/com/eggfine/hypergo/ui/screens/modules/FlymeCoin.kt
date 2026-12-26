package com.eggfine.hypergo.ui.screens.modules

import android.animation.ValueAnimator
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.R
import kotlin.random.Random

/** ToolBox associates clip A with the Flyme wordmark and clip B with the balloon. */
private enum class Face(val still: Int, val video: Int, val nameRes: Int) {
    FRONT(R.drawable.flyme_coin_a, R.raw.flyme_coin_a, R.string.fly_coin_heads),
    BACK(R.drawable.flyme_coin_b, R.raw.flyme_coin_b, R.string.fly_coin_tails)
}

private fun randomFace() = if (Random.nextBoolean()) Face.FRONT else Face.BACK

@Composable
internal fun FlymeCoin(closing: Boolean) {
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }
    var landed by remember { mutableStateOf<Face?>(null) }
    var tossing by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<CoinPlayer?>(null) }
    val lift = remember { Animatable(0f) }
    val host = LocalView.current
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose {
            resumed = false
            tossing = false
            playing = false
        }
    }
    LaunchedEffect(tossing, closing) {
        if (closing) {
            player?.silence()
        } else if (tossing) {
            lift.snapTo(0f)
            lift.animateTo(1f, tween(75, easing = FastOutLinearInEasing))
            player?.toss()
        } else lift.snapTo(0f)
    }
    val toss: () -> Unit = {
        if (!animate) {
            landed = randomFace()
            host.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else if (!tossing && player != null) tossing = true
    }
    val hint = stringResource(R.string.fly_coin_tap)
    BoxWithConstraints(
        Modifier.fillMaxSize().safeDrawingPadding().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            enabled = !tossing && !closing, role = Role.Button, onClickLabel = hint, onClick = toss
        )
    ) {
        Text(stringResource(R.string.fly_coin), Modifier.align(Alignment.TopCenter).padding(top = 22.dp),
            color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        val side = minOf(maxWidth, maxHeight - 96.dp, 520.dp).coerceAtLeast(1.dp)
        Box(Modifier.align(Alignment.Center).size(side), contentAlignment = Alignment.Center) {
            if (animate && resumed) {
                AndroidView(
                    factory = { ctx ->
                        CoinPlayer(ctx, { playing = true }) { result ->
                            landed = result
                            playing = false
                            tossing = false
                        }.also { player = it }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.close(); if (it === player) player = null }
                )
            }
            if (!playing) CoinAtRest(landed ?: Face.BACK, lift, tossing)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = minOf(72.dp, maxHeight * .065f))
            .semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!tossing) landed?.let { Text(stringResource(it.nameRes), color = Color.White, fontSize = 24.sp) }
            Text(if (tossing) stringResource(R.string.fly_coin_tossing) else hint,
                color = Color(0xFFB9C3CE), fontSize = 15.sp)
        }
    }
}

@Composable
private fun CoinAtRest(face: Face, lift: Animatable<Float, *>, tossing: Boolean) {
    val frame = painterResource(face.still)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(frame, null, Modifier.fillMaxSize())
        if (tossing) {
            val disk = Modifier.fillMaxWidth(440f / 1176f).aspectRatio(1f)
            Spacer(Modifier.fillMaxWidth(444f / 1176f).aspectRatio(1f).background(Color(0xFF070707), CircleShape))
            Box(disk.graphicsLayer {
                scaleX = 1f + lift.value * (574f / 440f - 1f)
                scaleY = scaleX
                rotationX = 72f * lift.value
                cameraDistance = 24f * density
            }.clip(CircleShape)) {
                Image(frame, null, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1176f / 440f
                    scaleY = scaleX
                })
            }
        }
    }
}

/** One persistent surface and a worker-owned player. Prime the next toss behind the last frame. */
private class CoinPlayer(
    context: Context,
    private val onStart: () -> Unit,
    private val onLand: (Face) -> Unit
) : SurfaceView(context), SurfaceHolder.Callback {
    private val thread = HandlerThread("FlymeCoin").apply { start() }
    private val worker = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private val haptics = Any()
    // On HyperOS, starting an embedded AAC track stalls NuPlayer's video clock. Both
    // outcomes use the same short sound. Decode it once, outside the video pipeline.
    private val sound = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val sample = sound.load(context, R.raw.flyme_coin_sound, 1)
    private var audioStream = 0
    private var closed = false
    @Volatile private var exiting = false
    private var output: Surface? = null
    private var media: MediaPlayer? = null
    private var next = randomFace()
    private var prepared = false
    private var requested = false
    private var failed = false

    init { holder.addCallback(this) }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (closed) return
        val surface = holder.surface
        worker.post {
            output = surface
            prepare()
        }
    }

    private fun prepare() {
        val surface = output?.takeIf { it.isValid } ?: return
        prepared = false
        failed = false
        next = randomFace()
        runCatching {
            val p = MediaPlayer()
            media = p
            p.setSurface(surface)
            resources.openRawResourceFd(next.video).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setOnCompletionListener { if (media === it) land() }
            p.setOnErrorListener { source, _, _ ->
                if (media === source) fail()
                true
            }
            p.setOnPreparedListener { source ->
                if (media === source) {
                    runCatching { source.seekTo(0L, MediaPlayer.SEEK_CLOSEST_SYNC) }.onFailure { ready() }
                    worker.postDelayed({ if (media === source && !prepared) ready() }, 320)
                }
            }
            p.setOnSeekCompleteListener { if (media === it && !prepared) ready() }
            p.prepareAsync()
            worker.postDelayed({ if (media === p && !prepared) fail() }, 3000)
        }.onFailure { fail() }
    }

    private fun ready() {
        prepared = true
        if (requested) startClip()
    }

    fun toss() {
        if (!closed) worker.post {
            if (!requested) {
                requested = true
                if (failed) land() else if (prepared) startClip()
            }
        }
    }

    private fun startClip() {
        if (exiting) return
        runCatching { checkNotNull(media).start() }.onSuccess {
            val start = SystemClock.uptimeMillis()
            audioStream = sound.play(sample, 1f, 1f, 1, 0, 1f)
            main.post {
                if (!closed && !exiting) {
                    onStart()
                    // ToolBox uses a 2000 ms countdown. Map the three vendor effects to system haptics.
                    cue(start + 35, HapticFeedbackConstants.GESTURE_START)
                    cue(start + 230, HapticFeedbackConstants.CLOCK_TICK)
                    cue(start + 1650, HapticFeedbackConstants.CONFIRM)
                }
            }
        }.onFailure { fail() }
    }

    private fun cue(time: Long, effect: Int) {
        main.postAtTime({
            if (!exiting && !closed && isAttachedToWindow && isShown && hasWindowFocus()) performHapticFeedback(effect)
        }, haptics, time)
    }

    private fun fail() {
        failed = true
        releaseDecoder()
        if (requested) land()
    }

    private fun land() {
        if (!requested) return
        requested = false
        prepared = false
        val result = next
        main.post {
            main.removeCallbacksAndMessages(haptics)
            if (!closed) onLand(result)
        }
        releaseDecoder()
        worker.post { if (media == null) prepare() }
    }

    private fun releaseDecoder() {
        val p = media
        media = null
        p?.release()
    }

    private fun detach() {
        main.removeCallbacksAndMessages(haptics)
        worker.post {
            prepared = false
            if (audioStream != 0) sound.stop(audioStream)
            audioStream = 0
            releaseDecoder()
            output = null
        }
    }

    fun silence() {
        if (exiting || closed) return
        exiting = true
        main.removeCallbacksAndMessages(haptics)
        worker.post { if (audioStream != 0) sound.stop(audioStream) }
    }

    fun close() {
        if (closed) return
        silence()
        closed = true
        holder.removeCallback(this)
        detach()
        worker.post { sound.release() }
        thread.quitSafely()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        if (!closed) detach()
    }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
}
