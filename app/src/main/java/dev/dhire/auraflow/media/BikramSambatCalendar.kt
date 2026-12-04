package dev.dhire.auraflow.media

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object BikramSambatCalendar {

    private val nepalZone = ZoneId.of("Asia/Kathmandu")

    // Verified official BS month lengths (Baisakh..Chaitra) for BS 2080..2090
    // Exact Anchor: BS 2080-01-01 == AD 2023-04-14
    private val anchorAd = LocalDate.of(2023, 4, 14)

    private val bsMonthDays: Array<IntArray> = arrayOf(
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30), // 2080 (365)
        intArrayOf(31, 31, 32, 32, 31, 30, 30, 30, 29, 30, 30, 30), // 2081 (366)
        intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30), // 2082 (365)
        intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30), // 2083 (365)
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 31), // 2084 (366)
        intArrayOf(30, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31), // 2085 (365)
        intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30), // 2086 (365)
        intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30), // 2087 (365)
        intArrayOf(31, 31, 32, 32, 31, 30, 30, 30, 29, 30, 30, 30), // 2088 (366)
        intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30), // 2089 (365)
        intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30)  // 2090 (365)
    )

    private val monthsEn = arrayOf(
        "Baisakh", "Jestha", "Ashadh", "Shrawan", "Bhadra", "Ashwin",
        "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra"
    )
    private val monthsNp = arrayOf(
        "वैशाख", "जेठ", "असार", "साउन", "भदौ", "असोज",
        "कार्तिक", "मंसिर", "पुस", "माघ", "फागुन", "चैत"
    )
    private val daysEn = arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val daysNp = arrayOf("सोम", "मंगल", "बुध", "बिही", "शुक्र", "शनि", "आइत")

    fun formatToday(nepaliScript: Boolean, dayOffset: Int = 0): String {
        val today = LocalDate.now(nepalZone).plusDays(dayOffset.toLong())
        return formatLocalDate(today, nepaliScript, includeDayOfWeek = true)
    }

    fun formatEpochMs(epochMs: Long, nepaliScript: Boolean, dayOffset: Int = 0, includeDayOfWeek: Boolean = false): String {
        val date = Instant.ofEpochMilli(epochMs).atZone(nepalZone).toLocalDate().plusDays(dayOffset.toLong())
        return formatLocalDate(date, nepaliScript, includeDayOfWeek)
    }

    fun formatLocalDate(date: LocalDate, nepaliScript: Boolean, includeDayOfWeek: Boolean): String {
        var remaining = ChronoUnit.DAYS.between(anchorAd, date).toInt()
        val dowIdx = (date.dayOfWeek.value - 1).coerceIn(0, 6)

        if (remaining < 0) return date.toString()

        var yIdx = 0
        var mIdx = 0
        while (yIdx < bsMonthDays.size) {
            val monthLen = bsMonthDays[yIdx][mIdx]
            if (remaining < monthLen) break
            remaining -= monthLen
            mIdx++
            if (mIdx == 12) {
                mIdx = 0
                yIdx++
            }
        }
        if (yIdx >= bsMonthDays.size) return date.toString()

        val bsDay = remaining + 1
        return if (nepaliScript) {
            val core = "${toDevanagari(bsDay)} ${monthsNp[mIdx]}"
            if (includeDayOfWeek) "${daysNp[dowIdx]}, $core" else core
        } else {
            val core = "$bsDay ${monthsEn[mIdx]}"
            if (includeDayOfWeek) "${daysEn[dowIdx]}, $core" else core
        }
    }

    fun toDevanagariString(input: String): String =
        input.map { ch -> if (ch in '0'..'9') ('०' + (ch - '0')) else ch }.joinToString("")

    private fun toDevanagari(n: Int): String = toDevanagariString(n.toString())
}
