package com.kant.omantide

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.location.Location
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.material.Text
import androidx.wear.tiles.TileService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.*

private val AMBER = Color(0xFFFFC857); private val CYAN = Color(0xFF3DFFF0); private val GREEN = Color(0xFF35E08A)
private val DIM = Color(0xFFC5D0DE); private val BG = Color(0xFF050A12); private val CORAL = Color(0xFFFF5A5A)
private val HM = DateTimeFormatter.ofPattern("HH:mm")
private fun hm(ms: Long) = HM.format(Instant.ofEpochMilli(ms).atZone(Tide.st.zone))

class MainActivity : ComponentActivity() {
    val loc = mutableStateOf<Location?>(null)
    val azimuth = mutableStateOf(0f)
    private lateinit var gps: Gps
    private lateinit var compass: Compass
    private val perm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (hasLoc()) gps.start() }

    private fun hasLoc() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        compass = Compass(this) { a ->
            val cur = azimuth.value; var d = a - cur; if (d > 180) d -= 360; if (d < -180) d += 360
            azimuth.value = (cur + d * 0.25f + 360f) % 360f
        }
        gps = Gps(this) { l -> loc.value = l; compass.setLocation(l) }
        try { TileService.getUpdater(this).requestUpdate(TideTileService::class.java) } catch (_: Exception) {}
        setContent { App(this) }
    }
    override fun onResume() {
        super.onResume(); compass.start()
        if (hasLoc()) gps.start() else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    override fun onPause() { super.onPause(); compass.stop(); gps.stop() }
}

@Composable
fun App(act: MainActivity) {
    val pager = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    var acc by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().background(Color.Black)
        .onRotaryScrollEvent {
            acc += it.verticalScrollPixels
            if (abs(acc) > 60f) {
                val target = (pager.currentPage + if (acc > 0) 1 else -1).coerceIn(0, 2)
                acc = 0f; scope.launch { pager.animateScrollToPage(target) }
            }
            true
        }.focusRequester(fr).focusable()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { p ->
            when (p) {
                0 -> MapPage()
                1 -> PinsPage(act)
                else -> NavPage(act)
            }
        }
        // page dots
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
            repeat(3) { i -> Box(Modifier.padding(2.dp).size(if (i == pager.currentPage) 6.dp else 4.dp).background(if (i == pager.currentPage) Color.White else Color.Gray, CircleShape)) }
        }
    }
    LaunchedEffect(Unit) { fr.requestFocus() }
}

/** frame clock that only ticks while the activity is resumed (battery) */
@Composable
fun rememberTicker(fps: Int = 20): State<Long> {
    val t = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val owner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, _ -> resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(resumed) { while (resumed) { t.longValue = System.currentTimeMillis(); delay(1000L / fps) } }
    return t
}

@Composable
fun MapPage(fixedTime: Long? = null) {
    val ctx = LocalContext.current
    val maps = remember {
        (0 until Art.STEPS).map { i ->
            val id = ctx.resources.getIdentifier("app_map_%02d".format(i), "drawable", ctx.packageName)
            BitmapFactory.decodeResource(ctx.resources, id).asImageBitmap()
        }
    }
    fun spr(n: String) = BitmapFactory.decodeResource(ctx.resources, ctx.resources.getIdentifier(n, "drawable", ctx.packageName)).asImageBitmap()
    val sp = remember { mapOf("turtle" to spr("sp_turtle"), "fish" to spr("sp_fish"), "fish_y" to spr("sp_fish_y"), "crab" to spr("sp_crab"), "crab2" to spr("sp_crab2")) }
    val tm = rememberTextMeasurer()
    val tick by rememberTicker(20)
    Canvas(Modifier.fillMaxSize()) {
        val now = fixedTime ?: tick
        val s = size.width / 480f
        val h = Tide.heightAt(now)
        if (h == null) { drawText(tm, "潮汐表已过期", Offset(150 * s, 230 * s), TextStyle(color = AMBER, fontSize = 16.sp)); return@Canvas }
        // ---- crossfaded aerial map (water line moves smoothly between the 11 pre-rendered steps)
        val fx = (h / Art.STEP_M).coerceIn(0.0, (Art.STEPS - 1).toDouble())
        val lo = fx.toInt().coerceAtMost(Art.STEPS - 2); val fr = (fx - lo).toFloat()
        val dst = IntSize(size.width.toInt(), size.height.toInt())
        drawImage(maps[lo], dstSize = dst, filterQuality = FilterQuality.Medium)
        drawImage(maps[lo + 1], dstSize = dst, alpha = fr, filterQuality = FilterQuality.Medium)
        val sec = now / 1000.0
        val f = h / Art.FULL_M
        // ---- animals
        fun sprite(img: ImageBitmap, cx: Float, cy: Float, w: Float, rot: Float, alpha: Float = 1f, shadow: Boolean = true) {
            val hgt = w * img.height / img.width
            withTransform({ translate(cx * s, cy * s); rotate(rot, Offset.Zero) }) {
                if (shadow) {
                    val sh = ColorFilter.tint(Color(0xFF001018))
                    drawImage(img, dstOffset = IntOffset((-w / 2 * s + 2 * s).toInt(), (-hgt / 2 * s + 3 * s).toInt()),
                        dstSize = IntSize((w * s).toInt(), (hgt * s).toInt()), alpha = 0.12f * alpha, colorFilter = sh)
                }
                drawImage(img, dstOffset = IntOffset((-w / 2 * s).toInt(), (-hgt / 2 * s).toInt()), dstSize = IntSize((w * s).toInt(), (hgt * s).toInt()), alpha = alpha)
            }
        }
        // turtle: slow, tight loop in open water, clear of the top chip and the ring
        val ta = sec * 0.04
        sprite(sp["turtle"]!!, (138 + 6 * cos(ta)).toFloat(), (168 + 3 * sin(ta * 2)).toFloat(), 48f, (-16 + 10 * sin(ta)).toFloat())
        // one small fish pair
        for (k in 0 until 2) {
            val fa = sec * 0.28 + k * 0.5
            val x = (188 + 6 * cos(fa) + k * 16).toFloat(); val y = (176 + 3 * sin(fa * 1.3) + k * 10).toFloat()
            sprite(if (k == 0) sp["fish"]!! else sp["fish_y"]!!, x, y, 14f, (Math.toDegrees(atan2(4 * 1.3 * cos(fa * 1.3), -8 * sin(fa))) - 90).toFloat(), 0.9f)
        }
        // two crabs, sitting next to their hotspot badges
        for (i in 0 until 2) {
            val p = Art.HOT[i]; val st = Art.hotState(i, h)
            if (st < 2) {
                val a = if (st == 0) 1f else 0.65f
                val wig = (sin(sec * 1.2 + i * 2) * 2.5).toFloat()
                sprite(if (i == 0) sp["crab"]!! else sp["crab2"]!!, p[0] + (if (i == 0) 26 else 24) + wig, p[1] + (if (i == 0) 22 else -24), 28f, (if (i == 0) 10f else -16f) + wig, a)
            }
        }
        // ---- hotspot badges
        for (i in 0 until 2) {
            val p = Art.HOT[i]; val st = Art.hotState(i, h)
            val col = when { st == 0 && h <= Tide.CRAB_MAX_H -> GREEN; st < 2 -> AMBER; else -> Color(0xFF6B7480) }
            val pulse = ((sec * 0.8 + i * 0.5) % 1.0).toFloat()
            if (st < 2) drawCircle(col.copy(alpha = 0.6f * (1 - pulse)), (20 + 18 * pulse) * s, Offset(p[0] * s, p[1] * s), style = Stroke(2.5f * s))
            drawCircle(col, 18 * s, Offset(p[0] * s, p[1] * s)); drawCircle(Color.White, 18 * s, Offset(p[0] * s, p[1] * s), style = Stroke(2.4f * s))
            drawImage(sp["crab"]!!, dstOffset = IntOffset(((p[0] - 11) * s).toInt(), ((p[1] - 11) * s).toInt()), dstSize = IntSize((22 * s).toInt(), (22 * s).toInt()),
                colorFilter = ColorFilter.tint(Color.White))
            val lab = when { st == 0 && h <= Tide.CRAB_MAX_H -> "好时段"; st == 0 -> "露出"; st == 1 -> "快没入"; else -> "水下" }
            chip(tm, lab, p[0], p[1] + 38, col, s, 14f)
        }
        // ---- receded measure on transect
        val wl = Art.waterlineY(h); val hl = Art.HIGH_LINE_Y; val x = Art.TRANSECT_X
        val rm = Art.recededMeters(h)
        if (hl - wl > 12) {
            drawLine(CYAN, Offset(x * s, (wl + 3) * s), Offset(x * s, (hl - 3) * s), 3 * s)
            for ((yy, d) in listOf(wl + 3 to 1, hl - 3 to -1)) {
                drawLine(CYAN, Offset(x * s, yy * s), Offset((x - 7) * s, (yy + 10 * d) * s), 3 * s, StrokeCap.Round)
                drawLine(CYAN, Offset(x * s, yy * s), Offset((x + 7) * s, (yy + 10 * d) * s), 3 * s, StrokeCap.Round)
            }
        }
        val ly = if (hl - wl > 70) (wl + hl) / 2 else wl - 26
        chip(tm, if (rm > 4) "已退 ~${(rm + 2) / 5 * 5} m" else "接近满潮线", x, ly, CYAN, s, 18f)
        // ---- vignette + fades for legibility
        drawRect(Brush.radialGradient(0.72f to Color.Transparent, 1f to BG.copy(alpha = 0.6f), center = center, radius = size.width / 2), size = size)
        drawRect(Brush.verticalGradient(listOf(BG.copy(alpha = 0.5f), Color.Transparent), 0f, 100 * s), size = Size(size.width, 100 * s))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, BG.copy(alpha = 0.88f)), 360 * s, 450 * s), topLeft = Offset(0f, 360 * s), size = Size(size.width, 120 * s))
        // ---- compass band + 24 h ring
        drawCircle(BG.copy(alpha = 0.6f), 228 * s, center, style = Stroke(24 * s))
        for (d in 0 until 360 step 10) if (d % 90 != 0) rotate(d.toFloat()) {
            drawLine(Color.White.copy(alpha = if (d % 30 == 0) 0.75f else 0.38f), Offset(center.x, 0f), Offset(center.x, (if (d % 30 == 0) 9 else 5) * s), (if (d % 30 == 0) 2f else 1.4f) * s)
        }
        for ((lab, d) in listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)) {
            val r = 226 * s; val a = Math.toRadians(d.toDouble())
            val lay = tm.measure(lab, TextStyle(color = if (lab == "N") CORAL else Color.White, fontSize = (20 * s / density * 1.0).sp, fontWeight = FontWeight.ExtraBold))
            drawText(lay, topLeft = Offset((center.x + r * sin(a)).toFloat() - lay.size.width / 2, (center.y - r * cos(a)).toFloat() - lay.size.height / 2))
        }
        val zone = Tide.st.zone
        val day0 = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val nowFrac = (now - day0) / 86_400_000f
        val rr = 206 * s
        for (i in 0 until 96) {
            val tmid = day0 + ((i + 0.5) * 900_000L).toLong()
            val hh = Tide.heightAt(tmid) ?: h
            val c = lerp(AMBER, CYAN, ((hh - 0.1) / 2.85).toFloat().coerceIn(0f, 1f))
            val past = (i + 0.5f) / 96f <= nowFrac
            drawArc(if (past) c else c.copy(alpha = 0.45f), -90f + i * 3.75f, 3.9f, false, Offset(center.x - rr, center.y - rr), Size(2 * rr, 2 * rr), style = Stroke(6 * s))
        }
        val na = nowFrac * 2 * PI
        val np = Offset((center.x + rr * sin(na)).toFloat(), (center.y - rr * cos(na)).toFloat())
        drawCircle(Color.White.copy(alpha = 0.3f), 11 * s, np); drawCircle(Color.White, 6.5f * s, np); drawCircle(BG, 6.5f * s, np, style = Stroke(2 * s))
        // ---- top state chip (solid, black text: readable in sun)
        val stt = Tide.state(now)
        if (stt != null) {
            val bgc = when (stt.kind) { 0 -> Color(0xFFFFA726); 1 -> Color(0xFF22D3EE); else -> Color.White }
            val lay = tm.measure(stt.chip + "  " + "%.2f m".format(h), TextStyle(color = Color.Black, fontSize = (25 * s / density).sp, fontWeight = FontWeight.Black))
            val w = lay.size.width + 30 * s; val hh = lay.size.height + 6 * s
            drawRoundRect(bgc, Offset(240 * s - w / 2, 62 * s - hh / 2), Size(w, hh), CornerRadius(hh / 2))
            drawText(lay, topLeft = Offset(240 * s - lay.size.width / 2, 62 * s - lay.size.height / 2))
            val l2 = tm.measure(stt.sub + " · 预测值", TextStyle(color = Color.White, fontSize = (16 * s / density).sp, fontWeight = FontWeight.Bold))
            val w2 = l2.size.width + 18 * s; val h2 = l2.size.height + 4 * s
            drawRoundRect(BG.copy(alpha = 0.88f), Offset(240 * s - w2 / 2, 99 * s - h2 / 2), Size(w2, h2), CornerRadius(h2 / 2))
            drawText(l2, topLeft = Offset(240 * s - l2.size.width / 2, 99 * s - l2.size.height / 2))
        }
        // ---- bottom: next low / high + crab window
        val nl = Tide.next(now, false); val nh = Tide.next(now, true)
        fun col(t: String, sub: String, cx: Float, c: Color) {
            drawText(tm, t, topLeft = Offset((cx - 90) * s, 372 * s), size = Size(180 * s, 30 * s), style = TextStyle(color = c, fontSize = (21 * s / density).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center))
            drawText(tm, sub, topLeft = Offset((cx - 90) * s, 398 * s), size = Size(180 * s, 22 * s), style = TextStyle(color = DIM, fontSize = (14 * s / density).sp, textAlign = TextAlign.Center))
        }
        col("低 " + (nl?.let { hm(it.epochMs) } ?: "--"), nl?.let { "%.2f m".format(it.h) } ?: "", 188f, AMBER)
        col("高 " + (nh?.let { hm(it.epochMs) } ?: "--"), nh?.let { "%.2f m".format(it.h) } ?: "", 292f, CYAN)
        drawLine(Color.White.copy(alpha = 0.25f), Offset(240 * s, 378 * s), Offset(240 * s, 416 * s), 1.5f * s)
        val w = Tide.crabWindow(now)
        val hint = when { w == null -> "24h 内无低潮好时段"; w.first <= now -> "抓蟹好时段 至 ${hm(w.second)}"; else -> "抓蟹好时段 ${hm(w.first)}–${hm(w.second)}" }
        drawText(tm, hint, topLeft = Offset(0f, 420 * s), size = Size(size.width, 22 * s),
            style = TextStyle(color = if (w != null && w.first <= now) GREEN else DIM, fontSize = (14 * s / density).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
    }
}

private fun DrawScope.chip(tm: androidx.compose.ui.text.TextMeasurer, text: String, cx: Float, cy: Float, c: Color, s: Float, fs: Float) {
    val lay = tm.measure(text, TextStyle(color = c, fontSize = (fs * s / density).sp, fontWeight = FontWeight.ExtraBold))
    val w = lay.size.width + 22 * s; val hh = lay.size.height + 8 * s
    drawRoundRect(BG.copy(alpha = 0.82f), Offset(cx * s - w / 2, cy * s - hh / 2), Size(w, hh), CornerRadius(hh / 2))
    drawRoundRect(c, Offset(cx * s - w / 2, cy * s - hh / 2), Size(w, hh), CornerRadius(hh / 2), style = Stroke(1.6f * s))
    drawText(lay, topLeft = Offset(cx * s - lay.size.width / 2, cy * s - lay.size.height / 2))
}

@Composable
fun BigButton(label: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.width(150.dp).height(44.dp).background(color, RoundedCornerShape(22.dp)).border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PinsPage(act: MainActivity) {
    val ctx = LocalContext.current
    val store = remember { PinStore(ctx) }
    var ver by remember { mutableIntStateOf(0) }
    val l = act.loc.value
    val park = remember(ver) { store.get("park") }; val mark = remember(ver) { store.get("mark") }
    Column(Modifier.fillMaxSize().background(BG).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("标记 & 停车", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(if (l == null) "GPS 定位中…（到空旷处）" else "GPS ±%.0f m".format(l.accuracy), color = if (l == null) AMBER else GREEN, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        BigButton("📍 标记这里", Color(0xFF0F9D8A)) {
            if (l == null) Toast.makeText(ctx, "还没有 GPS 定位", Toast.LENGTH_SHORT).show() else { store.put("mark", l); ver++; Toast.makeText(ctx, "已标记", Toast.LENGTH_SHORT).show() }
        }
        Spacer(Modifier.height(8.dp))
        BigButton("🅿 存停车位", Color(0xFF2563EB)) {
            if (l == null) Toast.makeText(ctx, "还没有 GPS 定位", Toast.LENGTH_SHORT).show() else { store.put("park", l); ver++; Toast.makeText(ctx, "停车位已保存", Toast.LENGTH_SHORT).show() }
        }
        Spacer(Modifier.height(8.dp))
        Text("停车 " + (park?.let { hm(it.t) + if (l != null) " · %.0f m".format(distanceM(l, it)) else "" } ?: "未保存"), color = DIM, fontSize = 12.sp)
        Text("标记 " + (mark?.let { hm(it.t) + if (l != null) " · %.0f m".format(distanceM(l, it)) else "" } ?: "未保存"), color = DIM, fontSize = 12.sp)
        Text("右滑 → 导航回去", color = Color.Gray, fontSize = 11.sp)
    }
}

@Composable
fun NavPage(act: MainActivity) {
    val ctx = LocalContext.current
    val store = remember { PinStore(ctx) }
    var target by remember { mutableStateOf("park") }
    val tm = rememberTextMeasurer()
    val l = act.loc.value; val az = act.azimuth.value
    val pin = store.get(target)
    Box(Modifier.fillMaxSize().background(BG).clickable { target = if (target == "park") "mark" else "park" }) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 480f
            // rotating compass rose (N points to true north)
            rotate(-az) {
                drawCircle(Color(0xFF122033), 200 * s, center, style = Stroke(26 * s))
                for (d in 0 until 360 step 15) rotate(d.toFloat()) {
                    drawLine(Color.White.copy(alpha = if (d % 45 == 0) 0.8f else 0.35f), Offset(center.x, 28 * s), Offset(center.x, (if (d % 45 == 0) 50 else 40) * s), 2 * s)
                }
            }
            for ((lab, d) in listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)) {
                val a = Math.toRadians((d - az).toDouble()); val r = 200 * s
                val lay = tm.measure(lab, TextStyle(color = if (lab == "N") CORAL else Color.White, fontSize = (22 * s / density).sp, fontWeight = FontWeight.ExtraBold))
                drawText(lay, topLeft = Offset((center.x + r * sin(a)).toFloat() - lay.size.width / 2, (center.y - r * cos(a)).toFloat() - lay.size.height / 2))
            }
            if (l != null && pin != null) {
                val rel = bearingDeg(l, pin) - az
                rotate(rel) {
                    val p = Path().apply {
                        moveTo(center.x, center.y - 120 * s); lineTo(center.x + 46 * s, center.y + 10 * s)
                        lineTo(center.x, center.y - 18 * s); lineTo(center.x - 46 * s, center.y + 10 * s); close()
                    }
                    drawPath(p, if (target == "park") Color(0xFF3B82F6) else Color(0xFF0FB5A8)); drawPath(p, Color.White, style = Stroke(3 * s))
                }
            }
        }
        Column(Modifier.align(Alignment.Center).padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (target == "park") "🅿 回车" else "📍 回标记点", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            when {
                pin == null -> Text("还没保存 · 左滑去保存", color = AMBER, fontSize = 13.sp)
                l == null -> Text("GPS 定位中…", color = AMBER, fontSize = 14.sp)
                else -> {
                    val d = distanceM(l, pin)
                    Text(if (d >= 1000) "%.1f km".format(d / 1000) else "%.0f m".format(d), color = CYAN, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${cardinalZh(bearingDeg(l, pin))} · GPS ±%.0f m".format(l.accuracy), color = DIM, fontSize = 12.sp)
                }
            }
            Text("点屏幕切换 车/标记", color = Color.Gray, fontSize = 10.sp)
        }
    }
}
