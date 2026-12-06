package com.kant.tide.data

/** Published high/low predictions embedded for offline use. Do not invent numbers. */
object EmbeddedTides {
    val catalog: TideCatalog by lazy { build() }

    private fun build(): TideCatalog {
        val station = Station(
            nameEn = "Mina Zayed",
            nameZh = "扎耶德港",
            lat = 24.52,
            lon = 54.38,
            timezone = "Asia/Dubai",
            datum = "Mean Lower Low Water (MLLW)",
            sourceName = "tide-forecast.com (Mina Zayed, U.A.E.)",
            sourceUrl = "https://www.tide-forecast.com/locations/Mina-Zayed/tides/latest",
            retrieved = "2026-11-11",
            coverage = "2026-11-11 to 2026-12-10",
            note = "预报站点为扎耶德港 Mina Zayed。河口、水道和米尔法等地的实际潮时和水位可能有偏差。数据是预报，请结合现场情况。",
            extra = "11月11日至12月9日高潮/低潮来自 tide-forecast.com，基准面 MLLW。12月10日来自 tidetime.org 月历，该页未标明基准面；因 12月1–9日数值与 tide-forecast.com 相差不超过 0.01 m，按 MLLW 推断。日出日落来自同一份 tide-forecast.com 30 日表（12月10日日出按该序列较 12月9日晚 1 分钟）。曲线为相邻高潮与低潮之间的余弦插值。未找到可引用的扎耶德港调和常数，因此没有用分潮模型外推。大潮/小潮日期根据潮差和月相推算。",
        )
        val days = listOf(
            DayData("2026-11-11", "06:35", "17:37", "tide-forecast.com", listOf(ExtremeData("03:03", 1.47, ExtremeType.HIGH), ExtremeData("07:25", 1.16, ExtremeType.LOW), ExtremeData("13:46", 2.08, ExtremeType.HIGH), ExtremeData("21:10", 0.48, ExtremeType.LOW))),
            DayData("2026-11-12", "06:36", "17:36", "tide-forecast.com", listOf(ExtremeData("03:42", 1.44, ExtremeType.HIGH), ExtremeData("07:50", 1.18, ExtremeType.LOW), ExtremeData("14:16", 2.08, ExtremeType.HIGH), ExtremeData("21:46", 0.49, ExtremeType.LOW))),
            DayData("2026-11-13", "06:36", "17:36", "tide-forecast.com", listOf(ExtremeData("04:20", 1.39, ExtremeType.HIGH), ExtremeData("08:15", 1.19, ExtremeType.LOW), ExtremeData("14:49", 2.06, ExtremeType.HIGH), ExtremeData("22:25", 0.54, ExtremeType.LOW))),
            DayData("2026-11-14", "06:37", "17:36", "tide-forecast.com", listOf(ExtremeData("05:00", 1.35, ExtremeType.HIGH), ExtremeData("08:40", 1.20, ExtremeType.LOW), ExtremeData("15:23", 2.02, ExtremeType.HIGH), ExtremeData("23:06", 0.61, ExtremeType.LOW))),
            DayData("2026-11-15", "06:38", "17:35", "tide-forecast.com", listOf(ExtremeData("05:45", 1.32, ExtremeType.HIGH), ExtremeData("09:08", 1.21, ExtremeType.LOW), ExtremeData("16:00", 1.94, ExtremeType.HIGH), ExtremeData("23:49", 0.69, ExtremeType.LOW))),
            DayData("2026-11-16", "06:38", "17:35", "tide-forecast.com", listOf(ExtremeData("06:38", 1.31, ExtremeType.HIGH), ExtremeData("09:47", 1.24, ExtremeType.LOW), ExtremeData("16:42", 1.84, ExtremeType.HIGH))),
            DayData("2026-11-17", "06:39", "17:35", "tide-forecast.com", listOf(ExtremeData("00:35", 0.78, ExtremeType.LOW), ExtremeData("07:39", 1.34, ExtremeType.HIGH), ExtremeData("10:53", 1.28, ExtremeType.LOW), ExtremeData("17:31", 1.70, ExtremeType.HIGH))),
            DayData("2026-11-18", "06:40", "17:34", "tide-forecast.com", listOf(ExtremeData("01:21", 0.85, ExtremeType.LOW), ExtremeData("08:35", 1.41, ExtremeType.HIGH), ExtremeData("12:52", 1.30, ExtremeType.LOW), ExtremeData("18:40", 1.56, ExtremeType.HIGH))),
            DayData("2026-11-19", "06:40", "17:34", "tide-forecast.com", listOf(ExtremeData("02:07", 0.92, ExtremeType.LOW), ExtremeData("09:17", 1.52, ExtremeType.HIGH), ExtremeData("15:08", 1.22, ExtremeType.LOW), ExtremeData("20:19", 1.43, ExtremeType.HIGH))),
            DayData("2026-11-20", "06:41", "17:34", "tide-forecast.com", listOf(ExtremeData("02:51", 0.98, ExtremeType.LOW), ExtremeData("09:54", 1.65, ExtremeType.HIGH), ExtremeData("16:39", 1.06, ExtremeType.LOW), ExtremeData("22:04", 1.37, ExtremeType.HIGH))),
            DayData("2026-11-21", "06:42", "17:34", "tide-forecast.com", listOf(ExtremeData("03:34", 1.03, ExtremeType.LOW), ExtremeData("10:28", 1.80, ExtremeType.HIGH), ExtremeData("17:37", 0.88, ExtremeType.LOW), ExtremeData("23:27", 1.35, ExtremeType.HIGH))),
            DayData("2026-11-22", "06:42", "17:33", "tide-forecast.com", listOf(ExtremeData("04:16", 1.06, ExtremeType.LOW), ExtremeData("11:04", 1.94, ExtremeType.HIGH), ExtremeData("18:24", 0.70, ExtremeType.LOW))),
            DayData("2026-11-23", "06:43", "17:33", "tide-forecast.com", listOf(ExtremeData("00:31", 1.36, ExtremeType.HIGH), ExtremeData("04:57", 1.09, ExtremeType.LOW), ExtremeData("11:41", 2.07, ExtremeType.HIGH), ExtremeData("19:07", 0.54, ExtremeType.LOW))),
            DayData("2026-11-24", "06:44", "17:33", "tide-forecast.com", listOf(ExtremeData("01:25", 1.38, ExtremeType.HIGH), ExtremeData("05:38", 1.10, ExtremeType.LOW), ExtremeData("12:20", 2.18, ExtremeType.HIGH), ExtremeData("19:50", 0.42, ExtremeType.LOW))),
            DayData("2026-11-25", "06:44", "17:33", "tide-forecast.com", listOf(ExtremeData("02:13", 1.39, ExtremeType.HIGH), ExtremeData("06:20", 1.11, ExtremeType.LOW), ExtremeData("13:00", 2.26, ExtremeType.HIGH), ExtremeData("20:33", 0.35, ExtremeType.LOW))),
            DayData("2026-11-26", "06:45", "17:33", "tide-forecast.com", listOf(ExtremeData("02:59", 1.39, ExtremeType.HIGH), ExtremeData("07:02", 1.12, ExtremeType.LOW), ExtremeData("13:43", 2.29, ExtremeType.HIGH), ExtremeData("21:16", 0.33, ExtremeType.LOW))),
            DayData("2026-11-27", "06:46", "17:33", "tide-forecast.com", listOf(ExtremeData("03:46", 1.39, ExtremeType.HIGH), ExtremeData("07:46", 1.13, ExtremeType.LOW), ExtremeData("14:26", 2.27, ExtremeType.HIGH), ExtremeData("22:01", 0.36, ExtremeType.LOW))),
            DayData("2026-11-28", "06:47", "17:33", "tide-forecast.com", listOf(ExtremeData("04:34", 1.40, ExtremeType.HIGH), ExtremeData("08:33", 1.15, ExtremeType.LOW), ExtremeData("15:11", 2.19, ExtremeType.HIGH), ExtremeData("22:46", 0.42, ExtremeType.LOW))),
            DayData("2026-11-29", "06:47", "17:33", "tide-forecast.com", listOf(ExtremeData("05:27", 1.41, ExtremeType.HIGH), ExtremeData("09:26", 1.19, ExtremeType.LOW), ExtremeData("15:57", 2.07, ExtremeType.HIGH), ExtremeData("23:32", 0.51, ExtremeType.LOW))),
            DayData("2026-11-30", "06:48", "17:33", "tide-forecast.com", listOf(ExtremeData("06:23", 1.45, ExtremeType.HIGH), ExtremeData("10:31", 1.24, ExtremeType.LOW), ExtremeData("16:47", 1.90, ExtremeType.HIGH))),
            DayData("2026-12-01", "06:49", "17:33", "tide-forecast.com", listOf(ExtremeData("00:19", 0.61, ExtremeType.LOW), ExtremeData("07:22", 1.51, ExtremeType.HIGH), ExtremeData("11:58", 1.28, ExtremeType.LOW), ExtremeData("17:43", 1.70, ExtremeType.HIGH))),
            DayData("2026-12-02", "06:50", "17:33", "tide-forecast.com", listOf(ExtremeData("01:05", 0.73, ExtremeType.LOW), ExtremeData("08:19", 1.60, ExtremeType.HIGH), ExtremeData("13:51", 1.26, ExtremeType.LOW), ExtremeData("18:56", 1.51, ExtremeType.HIGH))),
            DayData("2026-12-03", "06:50", "17:33", "tide-forecast.com", listOf(ExtremeData("01:52", 0.84, ExtremeType.LOW), ExtremeData("09:09", 1.69, ExtremeType.HIGH), ExtremeData("15:43", 1.15, ExtremeType.LOW), ExtremeData("20:36", 1.37, ExtremeType.HIGH))),
            DayData("2026-12-04", "06:51", "17:33", "tide-forecast.com", listOf(ExtremeData("02:39", 0.95, ExtremeType.LOW), ExtremeData("09:53", 1.78, ExtremeType.HIGH), ExtremeData("17:03", 0.99, ExtremeType.LOW), ExtremeData("22:26", 1.30, ExtremeType.HIGH))),
            DayData("2026-12-05", "06:52", "17:33", "tide-forecast.com", listOf(ExtremeData("03:25", 1.04, ExtremeType.LOW), ExtremeData("10:31", 1.86, ExtremeType.HIGH), ExtremeData("17:57", 0.83, ExtremeType.LOW), ExtremeData("23:56", 1.31, ExtremeType.HIGH))),
            DayData("2026-12-06", "06:52", "17:33", "tide-forecast.com", listOf(ExtremeData("04:11", 1.12, ExtremeType.LOW), ExtremeData("11:06", 1.92, ExtremeType.HIGH), ExtremeData("18:39", 0.70, ExtremeType.LOW))),
            DayData("2026-12-07", "06:53", "17:34", "tide-forecast.com", listOf(ExtremeData("01:02", 1.33, ExtremeType.HIGH), ExtremeData("04:53", 1.18, ExtremeType.LOW), ExtremeData("11:39", 1.98, ExtremeType.HIGH), ExtremeData("19:16", 0.60, ExtremeType.LOW))),
            DayData("2026-12-08", "06:54", "17:34", "tide-forecast.com", listOf(ExtremeData("01:53", 1.36, ExtremeType.HIGH), ExtremeData("05:33", 1.22, ExtremeType.LOW), ExtremeData("12:13", 2.03, ExtremeType.HIGH), ExtremeData("19:52", 0.53, ExtremeType.LOW))),
            DayData("2026-12-09", "06:54", "17:34", "tide-forecast.com", listOf(ExtremeData("02:34", 1.38, ExtremeType.HIGH), ExtremeData("06:10", 1.23, ExtremeType.LOW), ExtremeData("12:47", 2.07, ExtremeType.HIGH), ExtremeData("20:27", 0.48, ExtremeType.LOW))),
            DayData("2026-12-10", "06:55", "17:34", "tidetime.org", listOf(ExtremeData("03:11", 1.38, ExtremeType.HIGH), ExtremeData("06:45", 1.23, ExtremeType.LOW), ExtremeData("13:22", 2.09, ExtremeType.HIGH), ExtremeData("21:02", 0.47, ExtremeType.LOW)))
        )
        return TideCatalog.fromData(station, days)
    }
}

