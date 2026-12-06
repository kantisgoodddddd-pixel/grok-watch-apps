package com.kant.tide.ui

import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Text
import com.kant.tide.data.CyclePeriod
import com.kant.tide.data.DayForecast
import com.kant.tide.data.EmbeddedTides
import com.kant.tide.data.Extreme
import com.kant.tide.data.ExtremeType
import com.kant.tide.data.GST
import com.kant.tide.data.SavedPoint
import com.kant.tide.data.TideCatalog
import com.kant.tide.data.TideCycle
import com.kant.tide.data.bestNightLow
import com.kant.tide.data.cardinalZh
import com.kant.tide.data.classifyCycle
import com.kant.tide.data.dayRange
import com.kant.tide.data.formatClock
import com.kant.tide.data.formatCountdown
import com.kant.tide.data.formatDateZh
import com.kant.tide.data.formatDistance
import com.kant.tide.data.formatHeading
import com.kant.tide.data.formatHeight
import com.kant.tide.data.formatHeightShort
import com.kant.tide.data.haversineMeters
import com.kant.tide.data.initialBearingDeg
import com.kant.tide.data.interpolateHeight
import com.kant.tide.data.isGoodCrabWindow
import com.kant.tide.data.isNightTime
import com.kant.tide.data.isRising
import com.kant.tide.data.moonPhase
import com.kant.tide.data.nextOfType
import com.kant.tide.data.sampleCurve
import com.kant.tide.data.upcomingPeriods
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class CompassUiState(
    val headingDeg: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
    val myLat: Double? = null,
    val myLon: Double? = null,
    val parking: SavedPoint? = null,
    val start: SavedPoint? = null,
    val locating: Boolean = false,
    val locationError: String? = null,
)

@Composable
fun TideApp(
    catalog: TideCatalog = EmbeddedTides.catalog,
    now: ZonedDateTime = ZonedDateTime.now(GST),
    compass: CompassUiState = CompassUiState(),
    onSavePoint: (String) -> Unit = {},
    onClearPoint: (String) -> Unit = {},
    initialPage: Int = 0,
) {
    val today = now.toLocalDate()
    var dayIndex by remember { mutableIntStateOf(catalog.indexOf(today)) }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 5 })
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    var rotaryAcc by remember { mutableFloatStateOf(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.bg)
            .onRotaryScrollEvent { ev ->
                if (pagerState.currentPage != 0) return@onRotaryScrollEvent false
                rotaryAcc += ev.verticalScrollPixels
                val step = 72f
                var changed = false
                while (rotaryAcc >= step) {
                    if (dayIndex < catalog.days.lastIndex) {
                        dayIndex++
                        changed = true
                    }
                    rotaryAcc -= step
                }
                while (rotaryAcc <= -step) {
                    if (dayIndex > 0) {
                        dayIndex--
                        changed = true
                    }
                    rotaryAcc += step
                }
                if (changed) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> NowScreen(
                    catalog = catalog,
                    day = catalog.days[dayIndex],
                    now = now,
                    canPrev = dayIndex > 0,
                    canNext = dayIndex < catalog.days.lastIndex,
                )
                1 -> TableScreen(catalog, today)
                2 -> SpringScreen(catalog, now)
                3 -> CompassScreen(compass, onSavePoint, onClearPoint)
                else -> AboutScreen(catalog)
            }
        }
        PageDots(
            page = pagerState.currentPage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
        )
    }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage == 0) focusRequester.requestFocus()
    }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

@Composable
private fun PageDots(page: Int, modifier: Modifier = Modifier) {
    val labels = listOf("潮汐", "时刻", "大潮", "指南", "关于")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(5) { i ->
                Box(
                    Modifier
                        .size(if (i == page) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(if (i == page) Palette.cyan else Color.White.copy(alpha = 0.28f)),
                )
            }
        }
        Text(labels[page], color = Palette.dim, fontSize = 9.sp)
    }
}

@Composable
fun NowScreen(
    catalog: TideCatalog,
    day: DayForecast,
    now: ZonedDateTime,
    canPrev: Boolean,
    canNext: Boolean,
) {
    val extras = catalog.allExtremes
    val viewingToday = now.toLocalDate() == day.date
    val at = if (viewingToday) now else day.date.atTime(now.toLocalTime()).atZone(GST)
    val height = interpolateHeight(extras, at)
    val rising = isRising(extras, at)
    val nextLow = nextOfType(extras, at, ExtremeType.LOW)
    val nextHigh = nextOfType(extras, at, ExtremeType.HIGH)
    val samples = remember(day.date) { sampleCurve(extras, day.date) }
    val cycle = classifyCycle(day.date)
    val nightLow = bestNightLow(day)
    val good = nightLow != null && isGoodCrabWindow(day, nightLow)
    val prettyGood = nightLow != null && isNightTime(day, nightLow.time.toLocalTime()) && nightLow.heightM <= 0.65
    val trendColor = when (rising) {
        true -> Palette.cyan
        false -> Palette.amber
        null -> Palette.dim
    }
    val trendText = when (rising) {
        true -> "涨潮 Rising"
        false -> "退潮 Falling"
        null -> "—"
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            formatDateZh(day.date) + if (viewingToday) " · 今天" else "",
            color = Palette.gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "${if (viewingToday) "此刻" else "此时"} · ${catalog.station.nameZh} · ${cycle.labelZh}",
            color = Palette.dim,
            fontSize = 10.sp,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                height?.let { formatHeightShort(it) } ?: "—",
                color = Palette.text,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
            )
            if (height != null) {
                Text(" m", color = Palette.dim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
        Text(trendText, color = trendColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            NextTideCell("下低潮 Low", nextLow, at, Palette.amber)
            NextTideCell("下高潮 High", nextHigh, at, Palette.cyan)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "日出 ${formatClock(day.sunrise)}  日落 ${formatClock(day.sunset)}",
            color = Palette.gold,
            fontSize = 10.sp,
        )
        val hint = when {
            good && nightLow != null ->
                "夜低潮 ${formatClock(nightLow.time)}  ${formatHeight(nightLow.heightM)} · 较适合抓蟹"
            prettyGood && nightLow != null ->
                "夜低潮 ${formatClock(nightLow.time)}  ${formatHeight(nightLow.heightM)}（参考）"
            else -> "转表圈看前后天 · 左右滑换页"
        }
        Text(
            hint,
            color = if (good) Palette.good else Palette.dim,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(3.dp))
        TideCurve(
            samples = samples,
            day = day,
            markerAt = at,
            markerNow = viewingToday,
            extremes = extras,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0A1420)),
        )
    }
}

@Composable
private fun NextTideCell(label: String, extreme: Extreme?, at: ZonedDateTime, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Palette.dim, fontSize = 9.sp)
        if (extreme == null) {
            Text("—", color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        } else {
            val clock = (if (extreme.time.toLocalDate() != at.toLocalDate()) "次日 " else "") + formatClock(extreme.time)
            Text(clock, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                "${formatHeight(extreme.heightM)} · ${formatCountdown(at, extreme.time)}",
                color = Palette.dim,
                fontSize = 9.sp,
            )
        }
    }
}

@Composable
fun TideCurve(
    samples: List<Pair<ZonedDateTime, Double>>,
    day: DayForecast,
    markerAt: ZonedDateTime,
    markerNow: Boolean,
    extremes: List<Extreme>,
    modifier: Modifier = Modifier,
) {
    val yMin = 0.15
    val yMax = 2.45
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val start = day.date.atStartOfDay(GST)
        val end = start.plusDays(1)
        val span = java.time.Duration.between(start, end).toMillis().toFloat().coerceAtLeast(1f)
        fun xOf(t: ZonedDateTime): Float {
            val ms = java.time.Duration.between(start, t).toMillis().toFloat()
            return (ms / span * w).coerceIn(0f, w)
        }
        fun yOf(hm: Double): Float {
            val u = ((hm - yMin) / (yMax - yMin)).toFloat()
            return (h - u * h).coerceIn(0f, h)
        }

        val sunrise = day.date.atTime(day.sunrise).atZone(GST)
        val sunset = day.date.atTime(day.sunset).atZone(GST)
        drawRect(Color(0xFF070B12), Offset(0f, 0f), Size(xOf(sunrise), h))
        drawRect(Color(0xFF070B12), Offset(xOf(sunset), 0f), Size(w - xOf(sunset), h))

        for (g in listOf(0.5, 1.0, 1.5, 2.0)) {
            drawLine(Color(0x22FFFFFF), Offset(0f, yOf(g)), Offset(w, yOf(g)), strokeWidth = 1f)
        }

        if (samples.size >= 2) {
            val path = Path()
            samples.forEachIndexed { i, (t, hm) ->
                if (i == 0) path.moveTo(xOf(t), yOf(hm)) else path.lineTo(xOf(t), yOf(hm))
            }
            val fill = Path().apply {
                addPath(path)
                lineTo(xOf(samples.last().first), h)
                lineTo(xOf(samples.first().first), h)
                close()
            }
            drawPath(
                fill,
                Brush.verticalGradient(listOf(Color(0x993DFFF0), Color(0x22008A96))),
            )
            drawPath(
                path,
                Palette.cyan,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        for (e in day.extremes) {
            val color = if (e.type == ExtremeType.HIGH) Color(0xFF9BEBFF) else Palette.amber
            drawCircle(color, 3.6.dp.toPx(), Offset(xOf(e.time), yOf(e.heightM)))
        }

        if (!markerAt.isBefore(start) && markerAt.isBefore(end)) {
            val nx = xOf(markerAt)
            val color = if (markerNow) Color(0xFFFFF176) else Color(0x88FFF176)
            drawLine(color, Offset(nx, 0f), Offset(nx, h), strokeWidth = 2.4f)
            interpolateHeight(extremes, markerAt)?.let { hm ->
                drawCircle(color, 5.dp.toPx(), Offset(nx, yOf(hm)))
                drawCircle(Color(0xFF050A12), 2.2.dp.toPx(), Offset(nx, yOf(hm)))
            }
        }
    }
}

@Composable
fun TableScreen(catalog: TideCatalog, today: java.time.LocalDate) {
    val listState = rememberScalingLazyListState()
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text("潮汐时刻表", color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        item {
            Text("Mina Zayed · 左右滑换页", color = Palette.dim, fontSize = 10.sp)
        }
        items(catalog.days.size) { i ->
            DayCard(catalog.days[i], catalog.days[i].date == today)
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun DayCard(day: DayForecast, isToday: Boolean) {
    val cycle = classifyCycle(day.date)
    val nightLow = bestNightLow(day)
    val good = nightLow != null && isGoodCrabWindow(day, nightLow)
    val border = when {
        isToday -> Palette.cyan
        good -> Palette.gold
        else -> Color(0x33FFFFFF)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.bgCard)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                formatDateZh(day.date) + (if (isToday) " · 今" else "") + (if (good) " ★" else ""),
                color = Palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(cycle.labelZh, color = if (cycle.cycle == TideCycle.SPRING) Palette.gold else Palette.dim, fontSize = 10.sp)
        }
        day.extremes.forEach { e ->
            val night = e.type == ExtremeType.LOW && isNightTime(day, e.time.toLocalTime())
            val color = if (e.type == ExtremeType.HIGH) Palette.cyan else Palette.amber
            val tag = if (e.type == ExtremeType.HIGH) "高潮" else if (night) "夜低" else "低潮"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${formatClock(e.time)}  $tag", color = color, fontSize = 11.sp)
                Text(formatHeight(e.heightM), color = color, fontSize = 11.sp)
            }
        }
        Text(
            "日出 ${formatClock(day.sunrise)}   日落 ${formatClock(day.sunset)}",
            color = if (good) Palette.good else Palette.dim,
            fontSize = 9.sp,
        )
    }
}

@Composable
fun SpringScreen(catalog: TideCatalog, now: ZonedDateTime) {
    val today = now.toLocalDate()
    val day = catalog.day(today) ?: catalog.days[catalog.indexOf(today)]
    val cycle = classifyCycle(today)
    val phase = moonPhase(today.atTime(12, 0).atZone(GST).toInstant())
    val range = dayRange(day)
    val periods = upcomingPeriods(catalog.days, today)
    val upcomingLows = catalog.days
        .asSequence()
        .filter { !it.date.isBefore(today) }
        .flatMap { d -> d.extremes.filter { isGoodCrabWindow(d, it) }.map { d to it } }
        .take(8)
        .toList()

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text("大潮 / 小潮", color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Palette.bgCard)
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("今天 ${cycle.labelZh}", color = Palette.cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${cycle.labelEn} · 日期为推算", color = Palette.dim, fontSize = 10.sp)
                Text(
                    "${phase.nameZh} ${phase.nameEn} · ${(phase.illumination * 100).roundToInt()}%",
                    color = Palette.gold,
                    fontSize = 12.sp,
                )
                if (range != null) {
                    Text(
                        "今日潮差 ${formatHeightShort(range.second - range.first)} m  (${formatHeightShort(range.first)}–${formatHeightShort(range.second)})",
                        color = Palette.dim,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        item {
            Text("接下来", color = Palette.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        items(periods.size) { i ->
            PeriodRow(periods[i], catalog)
        }
        item {
            Text("夜间低潮窗口（参考）", color = Palette.gold, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        }
        items(upcomingLows.size) { i ->
            val (d, e) = upcomingLows[i]
            Text(
                "${d.date.monthValue}/${d.date.dayOfMonth}  ${formatClock(e.time)}  ${formatHeight(e.heightM)}",
                color = Palette.good,
                fontSize = 12.sp,
            )
        }
        item {
            Text(
                "抓蟹常见做法：赶退潮，尤其黄昏或夜里的低潮；夜里请带手电筒。这只是一般建议，不是保证。",
                color = Palette.dim,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item {
            Text("地点（2024 博客，仅供参考）", color = Palette.gold, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        item { Text("沙滩街 / 萨德尔  Al Shati / Al Sader", color = Palette.text, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp)) }
        item { Text("海滨别墅清真寺（拉布丹 Rabdan）", color = Palette.text, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp)) }
        item { Text("巴希亚海边  Bahya Sea", color = Palette.text, fontSize = 11.sp, textAlign = TextAlign.Center) }
        item { Text("米尔法  Al Mirfa（路程较远）", color = Palette.text, fontSize = 11.sp, textAlign = TextAlign.Center) }
        item {
            Text(
                "河口、水道和米尔法的水位可能和扎耶德港不一样。请自行确认当地规定。大潮/小潮日期为推算。",
                color = Palette.dim,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PeriodRow(period: CyclePeriod, catalog: TideCatalog) {
    val color = if (period.cycle == TideCycle.SPRING) Palette.gold else Palette.cyan
    val hasGood = catalog.days.any { d ->
        !d.date.isBefore(period.start) && !d.date.isAfter(period.end) &&
            bestNightLow(d)?.let { isGoodCrabWindow(d, it) } == true
    }
    Text(
        "${period.start.monthValue}/${period.start.dayOfMonth}–${period.end.monthValue}/${period.end.dayOfMonth}  ${period.labelZh}" +
            if (hasGood) "  ★" else "",
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
fun CompassScreen(
    state: CompassUiState,
    onSavePoint: (String) -> Unit,
    onClearPoint: (String) -> Unit,
) {
    val needsCal = state.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
    val parkingInfo = remember(state.myLat, state.myLon, state.parking, state.headingDeg) {
        val p = state.parking
        val lat = state.myLat
        val lon = state.myLon
        if (p == null || lat == null || lon == null) null
        else Triple(
            haversineMeters(lat, lon, p.lat, p.lon),
            initialBearingDeg(lat, lon, p.lat, p.lon),
            p,
        )
    }
    val startInfo = remember(state.myLat, state.myLon, state.start, state.headingDeg) {
        val p = state.start
        val lat = state.myLat
        val lon = state.myLon
        if (p == null || lat == null || lon == null) null
        else Triple(
            haversineMeters(lat, lon, p.lat, p.lon),
            initialBearingDeg(lat, lon, p.lat, p.lon),
            p,
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = 6.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("指南针", color = Palette.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(formatHeading(state.headingDeg), color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            CompassDial(
                heading = state.headingDeg,
                parkingBearing = parkingInfo?.second?.toFloat(),
                startBearing = startInfo?.second?.toFloat(),
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (needsCal) {
            Text("请缓慢画 8 字校准", color = Palette.amber, fontSize = 10.sp)
        }
        parkingInfo?.let { (dist, brg, _) ->
            Text(
                "停车点 ${formatDistance(dist)} · 方位 ${brg.roundToInt()}° ${cardinalZh(brg.toFloat())}",
                color = Palette.gold,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        startInfo?.let { (dist, brg, _) ->
            Text(
                "起点 ${formatDistance(dist)} · 方位 ${brg.roundToInt()}° ${cardinalZh(brg.toFloat())}",
                color = Palette.cyan,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        if (state.locating) Text("定位中…", color = Palette.dim, fontSize = 10.sp)
        state.locationError?.let { Text(it, color = Palette.coral, fontSize = 10.sp) }
        Spacer(Modifier.height(2.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PointChip("停车点", state.parking != null, Palette.gold) {
                if (state.parking != null) onClearPoint("parking") else onSavePoint("parking")
            }
            PointChip("起点", state.start != null, Palette.cyan) {
                if (state.start != null) onClearPoint("start") else onSavePoint("start")
            }
        }
        Text(
            if (state.parking == null && state.start == null) "点按保存当前位置" else "再点清除该点",
            color = Palette.dim,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun PointChip(label: String, saved: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (saved) color.copy(alpha = 0.22f) else Palette.bgCard)
            .border(1.dp, color, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(if (saved) "清除$label" else "保存$label", color = color, fontSize = 11.sp)
    }
}

@Composable
fun CompassDial(
    heading: Float,
    parkingBearing: Float?,
    startBearing: Float?,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = min(cx, cy) - 6.dp.toPx()
        drawCircle(Color(0xFF0C1826), radius = r + 4.dp.toPx(), center = Offset(cx, cy))
        drawCircle(Palette.cyan.copy(alpha = 0.9f), radius = r, center = Offset(cx, cy), style = Stroke(width = 2.4f))

        rotate(-heading, Offset(cx, cy)) {
            for (deg in 0 until 360 step 10) {
                val rad = Math.toRadians(deg.toDouble() - 90.0)
                val outer = r
                val inner = if (deg % 90 == 0) r - 12.dp.toPx() else if (deg % 30 == 0) r - 8.dp.toPx() else r - 4.dp.toPx()
                val color = when (deg) {
                    0 -> Palette.coral
                    else -> if (deg % 90 == 0) Palette.text else Palette.dim.copy(alpha = 0.7f)
                }
                drawLine(
                    color,
                    Offset(cx + (inner * cos(rad)).toFloat(), cy + (inner * sin(rad)).toFloat()),
                    Offset(cx + (outer * cos(rad)).toFloat(), cy + (outer * sin(rad)).toFloat()),
                    strokeWidth = if (deg % 90 == 0) 3f else 1.6f,
                )
            }
        }

        // Fixed "this way" marker at 12 o'clock
        val tip = Offset(cx, cy - r + 2.dp.toPx())
        val path = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(tip.x - 6.dp.toPx(), tip.y + 10.dp.toPx())
            lineTo(tip.x + 6.dp.toPx(), tip.y + 10.dp.toPx())
            close()
        }
        drawPath(path, Palette.cyan)

        fun mark(bearing: Float, color: Color) {
            val rel = ((bearing - heading) % 360f + 360f) % 360f
            val rad = Math.toRadians(rel.toDouble() - 90.0)
            val pr = r - 18.dp.toPx()
            drawCircle(
                color,
                5.dp.toPx(),
                Offset(cx + (pr * cos(rad)).toFloat(), cy + (pr * sin(rad)).toFloat()),
            )
        }
        parkingBearing?.let { mark(it, Palette.gold) }
        startBearing?.let { mark(it, Palette.cyan) }
    }


    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val labels = listOf("北" to 0f, "东" to 90f, "南" to 180f, "西" to 270f)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val distPx = with(density) { 40.dp.toPx() }
        labels.forEach { (name, deg) ->
            val rel = ((deg - heading) % 360f + 360f) % 360f
            val ang = Math.toRadians(rel.toDouble() - 90.0)
            val ox = (distPx * cos(ang)).roundToInt()
            val oy = (distPx * sin(ang)).roundToInt()
            Text(
                name,
                color = if (name == "北") Palette.coral else Palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.offset { IntOffset(ox, oy) },
            )
        }
    }
    }
}

@Composable
fun AboutScreen(catalog: TideCatalog) {
    val s = catalog.station
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text("关于 / About", color = Palette.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        item {
            Text("${s.nameZh}  ${s.nameEn}", color = Palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
        item { Text("24.52°N  54.38°E", color = Palette.cyan, fontSize = 12.sp) }
        item { Text("时区 Asia/Dubai (UTC+4)", color = Palette.dim, fontSize = 11.sp) }
        item { Text("基准面 ${s.datum}", color = Palette.dim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp)) }
        item { Text("覆盖 ${s.coverage}", color = Palette.cyan, fontSize = 11.sp) }
        item {
            Text(
                "数据来源：${s.sourceName}\n${s.sourceUrl}\n取数日期 ${s.retrieved}",
                color = Palette.dim,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item {
            Text(
                s.note,
                color = Palette.gold,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item {
            Text(
                s.extra,
                color = Palette.dim,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            Text(
                "高潮/低潮时间与高度均来自上述预报，没有编造数字。曲线是相邻高潮与低潮之间的余弦插值。没有找到可引用的扎耶德港调和常数，因此不做分潮外推。",
                color = Palette.dim,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
