package com.eggfine.hypergo.ui.screens.modules

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private enum class Show { FLIGHT, COIN }

@Composable
internal fun FlymeTributeCard() {
    var show by remember { mutableStateOf<Show?>(null) }
    val dark = LocalIsDarkTheme.current
    val ink = if (dark) Color.White else Color(0xFF103A71)
    val tint = if (dark) Color(0xFF92DFFF) else Color(0xFF0877E6)
    val lift = stringResource(R.string.fly_lift)
    val coin = stringResource(R.string.fly_coin)
    val launch = { show = Show.FLIGHT }
    val backdrop = if (dark) listOf(Color(0xFF101D40), Color(0xFF18457F), Color(0xFF0B78BE))
        else listOf(Color(0xFFF0FAFF), Color(0xFFCDEEFF), Color(0xFF79C4FF))
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp).padding(bottom = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(backdrop))
    ) {
        // The upper area is a single large target, separate from the two buttons.
        Column(Modifier.fillMaxWidth().clickable(onClickLabel = lift, onClick = launch)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.fly_tribute), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = ink)
                    Wordmark(tint, Modifier.widthIn(max = 114.dp).fillMaxWidth())
                }
                Box(Modifier.weight(1f).height(92.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val r = 45.dp.toPx()
                        drawCircle(Brush.radialGradient(listOf(Color.White.copy(.72f), Color.Transparent),
                            center, r * 1.95f), r * 1.95f)
                        for (i in 0..2) drawCircle(Color.White.copy(.46f - i * .12f),
                            r * (1.04f + .42f * i), style = Stroke(.8.dp.toPx()))
                        glint(center + Offset(-r * .94f, -r * .44f), r * .11f, .94f)
                        glint(center + Offset(r * .92f, r * .45f), r * .15f, .90f)
                    }
                    Image(painterResource(R.drawable.flyme_balloon), null, Modifier.height(74.dp).aspectRatio(.85f))
                }
            }
            Spacer(Modifier.height(59.dp))
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TributeAction(lift, ink, dark, launch) { Icon(painterResource(R.drawable.flyme_ic_play), null, Modifier.size(19.dp), tint) }
            TributeAction(coin, ink, dark, { show = Show.COIN }) {
                Image(painterResource(R.drawable.flyme_coin_icon), null, Modifier.size(18.dp).clip(CircleShape))
            }
        }
    }
    val scene = show ?: return
    var closing by remember(scene) { mutableStateOf(false) }
    val close: () -> Unit = { if (scene == Show.COIN) closing = true else show = null }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val coinPage = scene == Show.COIN
        val black = remember { Animatable(if (coinPage) 0f else 1f) }
        val reveal = remember { Animatable(if (coinPage) 0f else 1f) }
        var mounted by remember { mutableStateOf(!coinPage) }
        if (coinPage) {
            // A SurfaceView has its own compositor layer. Never attach or detach it over a
            // translucent window. A black foreground veil also covers the very first buffer.
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(window) {
                window?.setWindowAnimations(0)
                window?.setDimAmount(0f)
                onDispose { }
            }
            LaunchedEffect(closing) {
                if (!closing) {
                    black.animateTo(1f, tween(160))
                    mounted = true
                    withFrameNanos { }
                    reveal.animateTo(1f, tween(410))
                } else {
                    if (mounted) {
                        reveal.animateTo(0f, tween(185))
                        mounted = false
                        withFrameNanos { }
                    }
                    black.animateTo(0f, tween(165))
                    show = null
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.matchParentSize()) { drawRect(Color.Black, alpha = black.value) }
            if (!mounted) return@Box
            if (coinPage) FlymeCoin(closing) else TributeFlight()
            Box(
                Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp).size(48.dp).clip(CircleShape)
                    .background(Color.Black.copy(.26f)).clickable(role = Role.Button, onClick = close),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.flyme_ic_cancel), stringResource(R.string.close), Modifier.size(22.dp), Color.White)
            }
            if (coinPage) Canvas(Modifier.matchParentSize()) {
                if (reveal.value < 1f) drawRect(Color.Black, alpha = 1f - reveal.value)
            }
        }
    }
}

@Composable
private fun TributeAction(label: String, ink: Color, dark: Boolean, action: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = action),
        contentAlignment = Alignment.Center) {
        Row(
            Modifier.background(Color.White.copy(if (dark) .14f else .72f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            icon()
            Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Wordmark(tint: Color, modifier: Modifier) {
    Icon(painterResource(R.drawable.flyme_wordmark), "Flyme", modifier.aspectRatio(136f / 51), tint)
}

private fun DrawScope.glint(point: Offset, radius: Float, opacity: Float) {
    val light = Color.White.copy(opacity)
    drawLine(light, point - Offset(radius, 0f), point + Offset(radius, 0f), radius * .17f)
    drawLine(light, point - Offset(0f, radius), point + Offset(0f, radius), radius * .17f)
    drawCircle(light, radius * .24f, point)
}

private class Ray(random: Random) {
    private val a = random.nextFloat() * 2f * PI.toFloat()
    val direction = Offset(cos(a), sin(a))
    val start = random.nextFloat() * .13f
    val length = .04f + random.nextFloat() * .19f
    val speed = .5f + random.nextFloat() * 1.2f
    val width = .5f + random.nextFloat() * 1.5f
}

@Composable
private fun TributeFlight() {
    var sequence by remember { mutableIntStateOf(0) }
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }
    val time = remember(sequence) { Animatable(if (animate) 0f else 1f) }
    val replay by remember(time) { derivedStateOf { animate && time.value >= 1f } }
    val sky = rememberFlymeSky()
    val rays = remember {
        val random = Random(1217)
        List(112) { Ray(random) }
    }
    val day = remember { Brush.verticalGradient(listOf(Color(0xFF2682EC), Color(0xFF8BD9FF), Color(0xFF41A3FE))) }
    val night = remember { Brush.verticalGradient(listOf(Color(0xFF030723), Color(0xFF12367C), Color(0xFF006AC5))) }
    LaunchedEffect(time) {
        if (animate) time.animateTo(1f, tween(5600, easing = LinearEasing))
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val focus = Offset(center.x, size.height * if (size.height < 520.dp.toPx()) .23f else .38f)
        val radius = min(size.width, size.height)
        val dawn = ramp(t, .44f, .84f)
        drawRect(day)
        drawRect(night, alpha = ramp(t, .20f, .46f) * (1f - dawn))
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(.9f), Color(0x446CDFFF), Color.Transparent), focus, radius),
            radius, focus, alpha = .36f + .64f * dawn
        )
        sky.draw(this, t / .58f, 1f - ramp(t, .38f, .57f))
        for ((i, ray) in rays.withIndex()) {
            val u = ramp(t - ray.start, .36f, .72f)
            if (u > 0f && u < 1f) {
                val pos = focus + ray.direction * (radius * (.08f + ray.speed * u * u))
                val glow = sin(PI.toFloat() * u).coerceIn(0f, 1f)
                val trail = ray.direction * (radius * u * ray.length * glow)
                drawLine(Color.White.copy(.7f * glow), pos - trail, pos, ray.width.dp.toPx())
                if (i % 5 == 0) glint(pos, ray.width.dp.toPx() * 3f, glow)
            }
        }
        for (i in 0..2) {
            val ripple = ramp(t - i * .045f, .44f, .88f)
            if (ripple > 0 && ripple < 1) drawCircle(Color.White.copy(.64f * (1 - ripple)),
                radius * (ripple + .10f), focus, style = Stroke((1.8f - ripple).dp.toPx()))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = minOf(maxWidth, maxHeight)
        val compact = maxHeight < 520.dp
        val focus = maxHeight * if (compact) .23f else .38f
        val logoHeight = minOf(side * .4f, maxHeight * if (compact) .24f else .3f, 195.dp)
        Image(
            painterResource(R.drawable.flyme_balloon), null,
            Modifier.align(Alignment.TopCenter).offset(y = focus - logoHeight / 2)
                .height(logoHeight).aspectRatio(.85f).graphicsLayer {
                    val t = time.value
                    val arrive = ramp(t, .43f, .60f)
                    alpha = arrive
                    val scale = .35f + .73f * arrive - .08f * ramp(t, .60f, .69f)
                    scaleX = scale
                    scaleY = scale
                }
        )
        Column(Modifier.align(Alignment.TopCenter).offset(y = focus + logoHeight / 2 + if (compact) 5.dp else 14.dp)
            .graphicsLayer {
                val reveal = ramp(time.value, .62f, .84f)
                alpha = reveal
                translationY = (1f - reveal) * 36.dp.toPx()
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 8.dp)) {
            Text(stringResource(R.string.fly_tribute), color = Color(0xFF123567),
                fontSize = if (compact) 15.sp else 18.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Medium)
            Wordmark(Color(0xFF095BBB), Modifier.width(minOf(side * .48f, if (compact) 112.dp else 210.dp)))
            Text(
                stringResource(R.string.fly_tribute_message).replace("，", "，\n"),
                modifier = Modifier.padding(horizontal = 24.dp).padding(top = if (compact) 2.dp else 12.dp)
                    .graphicsLayer {
                        val entrance = ramp(time.value, .83f, 1f)
                        alpha = entrance
                        translationY = (1f - entrance) * 12.dp.toPx()
                    },
                textAlign = TextAlign.Center, color = Color(0xFF103D73),
                fontSize = if (compact) 13.sp else 15.sp, lineHeight = if (compact) 18.sp else 24.sp,
                letterSpacing = .7.sp
            )
        }
        if (replay) {
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)) {
                TributeAction(stringResource(R.string.fly_replay), Color(0xFF123567), false, { sequence++ }) {
                    Icon(painterResource(R.drawable.flyme_ic_refresh), null, Modifier.size(18.dp), Color(0xFF123567))
                }
            }
        }
    }
}
