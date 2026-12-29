package com.okumayazma.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

private val teal = Color(0xFF006D65)
private val amber = Color(0xFFFFB529)

private fun DrawScope.ink(points: List<Offset>, color: Color, width: Float, end: Int = points.lastIndex) {
    if (end == 0) return
    val path = Path()
    path.moveTo(points.first().x, points.first().y)
    for (i in 1..end) path.lineTo(points[i].x, points[i].y)
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
internal fun LetterModel(letter: String, modifier: Modifier) {
    val lines = remember(letter) { strokes(letter) }
    Canvas(modifier.semantics { contentDescription = letter }) {
        val unit = minOf(size.width / 100, size.height / 120)
        translate(center.x, center.y) {
            scale(unit, unit, Offset.Zero) {
                translate(-50f, -60f) { lines.forEach { ink(it, teal, 6f) } }
            }
        }
    }
}

@Composable
internal fun Writing(letter: String, practice: Boolean, saved: Progress?,
    save: (Int, Int) -> Unit, success: () -> Unit, next: () -> Unit) {
    val lines = remember(letter) { strokes(letter) }
    var part by remember { mutableIntStateOf(saved?.part?.takeIf { it in 0..lines.size } ?: 0) }
    var point by remember {
        mutableIntStateOf(saved?.point?.takeIf { it in lines.getOrNull(part).orEmpty().indices } ?: 0)
    }
    var replay by remember { mutableIntStateOf(0) }
    var showing by remember { mutableStateOf(!practice && part == 0 && point == 0) }
    var demo by remember { mutableIntStateOf(0) }
    val fraction = remember { Animatable(0f) }
    var hint by remember { mutableStateOf(false) }
    val finished = part == lines.size
    LaunchedEffect(replay) {
        if (!showing) return@LaunchedEffect
        for ((i, line) in lines.withIndex()) {
            demo = i
            fraction.snapTo(0f)
            delay(500)
            fraction.animateTo(1f, tween(maxOf(400, line.size * 32), easing = LinearEasing))
            delay(270)
        }
        showing = false
    }
    Text(when {
        showing -> "Önce izle"
        finished -> "✓  Tamamladın!"
        hint -> "Sarı noktadan devam et"
        else -> "Sarı noktayı takip et"
    }, color = teal, fontSize = 20.sp)
    Canvas(Modifier.fillMaxWidth().height(266.dp)
        .background(Color.White, RoundedCornerShape(24.dp))
        .semantics { contentDescription = "$letter yazma alanı" }
        .pointerInput(showing, replay, letter) {
            val unit = minOf(size.width / 100f, size.height / 120f)
            fun follow(position: Offset): Boolean {
                if (showing || part >= lines.size) return true
                val line = lines[part]
                val p = (position - Offset(size.width / 2f, size.height / 2f)) / unit + Offset(50f,60f)
                val distance = (p - line[point]).getDistance()
                hint = distance > 13f
                if (hint) return false
                // Only advance locally in stroke order. A loop cannot jump to its end.
                while (point < line.lastIndex &&
                    (p - line[point + 1]).getDistance() <= (p - line[point]).getDistance()) point++
                if (line.size <= 2 || point >= line.lastIndex - 3) {
                    point = 0
                    part++
                    save(part, point)
                    if (part == lines.size) success()
                    return true
                }
                return false
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var stop = follow(down.position)
                var last = down.position
                do {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val delta = change.position - last
                    val n = (delta.getDistance() / (unit * 2)).toInt() + 1
                    for (i in 1..n) {
                        if (stop) break
                        stop = follow(last + delta * (i.toFloat() / n))
                    }
                    last = change.position
                    change.consume()
                } while (change.pressed)
                save(part, point)
            }
        }) {
        val unit = minOf(size.width / 100, size.height / 120)
        translate(center.x, center.y) {
            scale(unit, unit, Offset.Zero) {
                translate(-50f, -60f) {
                    for (y in listOf(20f,45f,90f)) {
                        drawLine(Color(0xFFDDE5F0),Offset(1f,y),Offset(99f,y),if(y==90f) 1f else .5f)
                    }
                    val active = if (showing) demo else part
                    lines.forEachIndexed { i, line ->
                        ink(line, if (practice && !showing) Color(0xFFDAE4ED) else Color(0xFFB4CCDD), 6f)
                        if (i < active) ink(line, teal, 5f)
                    }
                    if (active < lines.size) {
                        val line = lines[active]
                        val end = if (showing) (fraction.value * line.lastIndex).toInt() else point
                        ink(line, teal, 5f, end)
                        val tip = line[end]
                        drawCircle(amber.copy(alpha=.25f), 10f, tip)
                        drawCircle(Color.White, 6f, tip)
                        drawCircle(amber, 5f, tip)
                        if (showing) {
                            drawLine(Color(0xFF263860), tip, tip+Offset(10f,-minOf(14f, tip.y - 3f)), 4f, StrokeCap.Round)
                            drawLine(amber, tip+Offset(3f,-.3f * minOf(14f, tip.y - 3f)), tip+Offset(10f,-minOf(14f, tip.y - 3f)), 4f, StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(onClick = { demo = 0; showing = true; replay++ }, enabled = !showing) {
            Text("▶  İzle", fontSize = 18.sp)
        }
        FilledTonalButton(onClick = {
            part = 0; point = 0; save(0, 0); hint = false; showing = false; replay++
        }) { Text("↻  Yeniden", fontSize = 18.sp) }
    }
    Button(onClick = next, enabled = finished && !showing, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
        Text("→   Devam", fontSize = 20.sp)
    }
}
