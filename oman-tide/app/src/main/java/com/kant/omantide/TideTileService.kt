package com.kant.omantide

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders as L
import androidx.wear.protolayout.ModifiersBuilders as M
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.time.Instant
import java.time.format.DateTimeFormatter

class TideTileService : TileService() {
    companion object {
        const val RES_VER = "5"
        private val MAPS = intArrayOf(
            R.drawable.tile_map_00, R.drawable.tile_map_01, R.drawable.tile_map_02, R.drawable.tile_map_03,
            R.drawable.tile_map_04, R.drawable.tile_map_05, R.drawable.tile_map_06, R.drawable.tile_map_07,
            R.drawable.tile_map_08, R.drawable.tile_map_09, R.drawable.tile_map_10)
        const val AMBER = 0xFFFFC857.toInt(); const val CYAN = 0xFF3DFFF0.toInt(); const val GREEN = 0xFF35E08A.toInt()
        const val DIM = 0xFFC5D0DE.toInt(); const val BG = 0xCC050A12.toInt()
        val HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        fun stepFor(h: Double) = Math.round(h / Art.STEP_M).toInt().coerceIn(0, Art.STEPS - 1)
        fun lerpColor(a: Int, b: Int, f: Float): Int {
            fun c(s: Int) = (((a shr s) and 255) * (1 - f) + ((b shr s) and 255) * f).toInt() shl s
            return (0xFF shl 24) or c(16) or c(8) or c(0)
        }
    }

    override fun onTileRequest(req: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val now = System.currentTimeMillis()
        val slot = 15 * 60_000L
        val start = now - now % slot
        val tl = TimelineBuilders.Timeline.Builder()
        for (i in 0 until 48) {           // 12 h of 15-min entries
            val a = start + i * slot
            val b = a + slot
            tl.addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setValidity(TimelineBuilders.TimeInterval.Builder().setStartMillis(if (i == 0) 0 else a).setEndMillis(b).build())
                    .setLayout(L.Layout.Builder().setRoot(layout(if (i == 0) now else a + slot / 2)).build())
                    .build())
        }
        return Futures.immediateFuture(
            TileBuilders.Tile.Builder().setResourcesVersion(RES_VER)
                .setTileTimeline(tl.build())
                .setFreshnessIntervalMillis(6 * 3600_000L)
                .build())
    }

    override fun onTileResourcesRequest(req: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        val r = ResourceBuilders.Resources.Builder().setVersion(RES_VER)
        MAPS.forEachIndexed { i, id ->
            r.addIdToImageMapping("map_$i", ResourceBuilders.ImageResource.Builder()
                .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(id).build()).build())
        }
        return Futures.immediateFuture(r.build())
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = true) =
        L.Text.Builder().setText(s).setMaxLines(1).setFontStyle(
            L.FontStyle.Builder().setSize(sp(size)).setColor(argb(color))
                .setWeight(if (bold) L.FONT_WEIGHT_BOLD else L.FONT_WEIGHT_NORMAL).build()).build()

    private fun full(child: L.LayoutElement, v: Int, h: Int, pad: M.Padding) =
        L.Box.Builder().setWidth(expand()).setHeight(expand()).setVerticalAlignment(v).setHorizontalAlignment(h)
            .setModifiers(M.Modifiers.Builder().setPadding(pad).build()).addContent(child).build()

    private fun pad(top: Float = 0f, bottom: Float = 0f, start: Float = 0f, end: Float = 0f) =
        M.Padding.Builder().setTop(dp(top)).setBottom(dp(bottom)).setStart(dp(start)).setEnd(dp(end)).build()

    private fun layout(t: Long): L.LayoutElement {
        val zone = Tide.st.zone
        val h = Tide.heightAt(t)
        val root = L.Box.Builder().setWidth(expand()).setHeight(expand())
        if (h == null) {
            root.addContent(text("潮汐表已过期 · 请更新", 14f, AMBER))
            return root.build()
        }
                val step = stepFor(h)
        val openApp = M.Clickable.Builder().setId("open_app").setOnClick(
            ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder().setPackageName(packageName)
                    .setClassName("com.kant.omantide.MainActivity").build()).build()).build()

        // 1. aerial map
        root.addContent(L.Image.Builder().setResourceId("map_$step").setWidth(expand()).setHeight(expand())
            .setContentScaleMode(L.CONTENT_SCALE_MODE_CROP).build())

        // 2. compass band + N/E/S/W
        root.addContent(L.Arc.Builder().setAnchorAngle(degrees(0f)).setAnchorType(L.ARC_ANCHOR_START)
            .addContent(L.ArcLine.Builder().setLength(degrees(360f)).setThickness(dp(13f)).setColor(argb(0xA0050A12.toInt())).build()).build())
        for ((lab, ang) in listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f)) {
            root.addContent(L.Arc.Builder().setAnchorAngle(degrees(ang)).setAnchorType(L.ARC_ANCHOR_CENTER)
                .setModifiers(M.Modifiers.Builder().setPadding(pad(1f, 1f, 1f, 1f)).build())
                .addContent(L.ArcText.Builder().setText(lab).setFontStyle(L.FontStyle.Builder().setSize(sp(11f))
                    .setWeight(L.FONT_WEIGHT_BOLD).setColor(argb(if (lab == "N") 0xFFFF5A5A.toInt() else 0xFFFFFFFF.toInt())).build()).build())
                .build())
        }

        // 3. 24 h tide ring (clock style: 00:00 at top), future dimmed, now marker
        val day0 = Instant.ofEpochMilli(t).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val ring = L.Arc.Builder().setAnchorAngle(degrees(0f)).setAnchorType(L.ARC_ANCHOR_START)
            .setModifiers(M.Modifiers.Builder().setPadding(pad(15f, 15f, 15f, 15f)).build())
        val nowFrac = (t - day0) / 86_400_000.0
        for (i in 0 until 48) {
            val tm = day0 + (i + 0.5) * 1_800_000L
            val hh = Tide.heightAt(tm.toLong()) ?: h
            var c = lerpColor(AMBER, CYAN, ((hh - 0.1) / 2.85).toFloat().coerceIn(0f, 1f))
            if ((i + 0.5) / 48.0 > nowFrac) c = (c and 0x00FFFFFF) or (0x70 shl 24)
            ring.addContent(L.ArcLine.Builder().setLength(degrees(7.5f)).setThickness(dp(3.5f)).setColor(argb(c)).build())
        }
        root.addContent(ring.build())
        root.addContent(L.Arc.Builder().setAnchorAngle(degrees((nowFrac * 360).toFloat())).setAnchorType(L.ARC_ANCHOR_CENTER)
            .setModifiers(M.Modifiers.Builder().setPadding(pad(12f, 12f, 12f, 12f)).build())
            .addContent(L.ArcLine.Builder().setLength(degrees(4f)).setThickness(dp(9f)).setColor(argb(0xFFFFFFFF.toInt())).build()).build())

        // 4. top state chip: solid colour, black text (sun-readable)
        val stt = Tide.state(t)!!
        val chipBg = when (stt.kind) { 0 -> 0xFFFFA726.toInt(); 1 -> 0xFF22D3EE.toInt(); else -> 0xFFFFFFFF.toInt() }
        val chip = L.Column.Builder().setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER)
            .addContent(L.Box.Builder().setModifiers(M.Modifiers.Builder()
                .setBackground(M.Background.Builder().setColor(argb(chipBg)).setCorner(M.Corner.Builder().setRadius(dp(15f)).build()).build())
                .setPadding(pad(2f, 2f, 12f, 12f)).build())
                .addContent(L.Row.Builder().setVerticalAlignment(L.VERTICAL_ALIGN_CENTER)
                    .addContent(text(stt.chip + "  ", 17f, 0xFF000000.toInt()))
                    .addContent(text(String.format("%.2f m", h), 15f, 0xFF000000.toInt()))
                    .build()).build())
            .addContent(L.Spacer.Builder().setHeight(dp(2f)).build())
            .addContent(L.Box.Builder().setModifiers(M.Modifiers.Builder()
                .setBackground(M.Background.Builder().setColor(argb(0xE6050A12.toInt())).setCorner(M.Corner.Builder().setRadius(dp(8f)).build()).build())
                .setPadding(pad(1f, 1f, 7f, 7f)).build())
                .addContent(text(stt.sub + " · 预测", 11f, 0xFFFFFFFF.toInt())).build())
        root.addContent(full(chip.build(), L.VERTICAL_ALIGN_TOP, L.HORIZONTAL_ALIGN_CENTER, pad(top = 19f)))

        // 5. bottom: next low / high + crab hint
        val nl = Tide.next(t, false); val nh = Tide.next(t, true)
        fun hm(e: Extreme?) = e?.let { HM.format(Instant.ofEpochMilli(it.epochMs).atZone(zone)) } ?: "--"
        val times = L.Row.Builder().setVerticalAlignment(L.VERTICAL_ALIGN_CENTER)
            .addContent(L.Column.Builder().setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER).setWidth(dp(86f))
                .addContent(text("低 ${hm(nl)}", 13f, AMBER)).addContent(text(nl?.let { String.format("%.2f m", it.h) } ?: "", 10f, DIM, false)).build())
            .addContent(L.Spacer.Builder().setWidth(dp(28f)).build())
            .addContent(L.Column.Builder().setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER).setWidth(dp(86f))
                .addContent(text("高 ${hm(nh)}", 13f, CYAN)).addContent(text(nh?.let { String.format("%.2f m", it.h) } ?: "", 10f, DIM, false)).build())
        val w = Tide.crabWindow(t)
        val hint = when {
            w == null -> "🦀 24h 内无低潮好时段"
            w.first <= t -> "🦀 好时段至 ${HM.format(Instant.ofEpochMilli(w.second).atZone(zone))}"
            else -> "🦀 好时段 ${HM.format(Instant.ofEpochMilli(w.first).atZone(zone))}–${HM.format(Instant.ofEpochMilli(w.second).atZone(zone))}"
        }
        val bottom = L.Column.Builder().setHorizontalAlignment(L.HORIZONTAL_ALIGN_CENTER)
            .addContent(times.build())
            .addContent(text(hint, 10f, if (w != null && w.first <= t) GREEN else DIM))
        root.addContent(full(bottom.build(), L.VERTICAL_ALIGN_BOTTOM, L.HORIZONTAL_ALIGN_CENTER, pad(bottom = 26f, end = 18f)))

        // 6. round "App" button (top-right), opens the app
        val btn = L.Box.Builder().setWidth(dp(34f)).setHeight(dp(34f))
            .setModifiers(M.Modifiers.Builder().setClickable(openApp)
                .setBackground(M.Background.Builder().setColor(argb(0xFF0FB5A8.toInt())).setCorner(M.Corner.Builder().setRadius(dp(17f)).build()).build())
                .setBorder(M.Border.Builder().setWidth(dp(1.5f)).setColor(argb(0xFFFFFFFF.toInt())).build()).build())
            .addContent(text("App", 11f, 0xFFFFFFFF.toInt()))
        root.addContent(full(btn.build(), L.VERTICAL_ALIGN_BOTTOM, L.HORIZONTAL_ALIGN_END, pad(bottom = 92f, end = 26f)))
        return root.build()
    }
}
