package com.example.system

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

data class ParsedCampusNotice(
    val title: String,
    val plainContent: String,
    val category: String,
    val location: String,
    val startTimeMillis: Long,
    val deadlineMillis: Long,
    val summaryHint: String
)

object CampusAcademicHelper {
    private const val PREFS_ACADEMIC = "campus_academic_week_prefs"
    private const val KEY_WEEK_ONE_MONDAY = "week_one_monday_millis"

    private val WEEKDAY_NAMES = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

    fun getSemesterWeekOneMondayMillis(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_ACADEMIC, Context.MODE_PRIVATE)
        val stored = prefs.getLong(KEY_WEEK_ONE_MONDAY, 0L)
        if (stored > 0L) return stored

        val defaultMonday = computeDefaultSemesterFirstMonday(System.currentTimeMillis())
        prefs.edit().putLong(KEY_WEEK_ONE_MONDAY, defaultMonday).apply()
        return defaultMonday
    }

    /**
     * Allows the student to calibrate the current teaching week number (e.g., 1..22)
     * with a single tap, automatically back-calculating Week 1 Monday 00:00.
     */
    fun setCurrentAcademicWeek(context: Context, currentWeekNumber: Int, nowMillis: Long = System.currentTimeMillis()) {
        val safeWeek = currentWeekNumber.coerceIn(1, 30)
        val thisWeekMonday = normalizeToMondayStart(nowMillis)
        val weekOneMonday = thisWeekMonday - (safeWeek - 1).toLong() * 7L * 24L * 3600_000L
        context.getSharedPreferences(PREFS_ACADEMIC, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_WEEK_ONE_MONDAY, weekOneMonday)
            .apply()
    }

    fun getAcademicWeekNumber(context: Context, targetMillis: Long = System.currentTimeMillis()): Int {
        val weekOneMonday = getSemesterWeekOneMondayMillis(context)
        val targetMonday = normalizeToMondayStart(if (targetMillis > 0L) targetMillis else System.currentTimeMillis())
        val diffDays = kotlin.math.round((targetMonday - weekOneMonday) / (24.0 * 3600_000.0)).toInt()
        val week = (diffDays / 7) + 1
        return week.coerceIn(1, 30)
    }

    fun formatAcademicWeekBadge(context: Context, targetMillis: Long = System.currentTimeMillis()): String {
        val effectiveMillis = if (targetMillis > 0L) targetMillis else System.currentTimeMillis()
        val weekNum = getAcademicWeekNumber(context, effectiveMillis)
        val cal = Calendar.getInstance().apply { timeInMillis = effectiveMillis }
        val dayOfWeekIdx = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        return "第 ${weekNum} 周 · ${WEEKDAY_NAMES[dayOfWeekIdx]}"
    }

    /**
     * Formats the Monday-to-Sunday range for the academic week of [targetMillis],
     * e.g., "第 10 周（11月2日 周一 ～ 11月8日 周日）".
     */
    fun formatAcademicWeekRangeHeader(context: Context, targetMillis: Long = System.currentTimeMillis()): String {
        val effectiveMillis = if (targetMillis > 0L) targetMillis else System.currentTimeMillis()
        val weekNum = getAcademicWeekNumber(context, effectiveMillis)
        val mondayMillis = normalizeToMondayStart(effectiveMillis)
        val monCal = Calendar.getInstance().apply { timeInMillis = mondayMillis }
        val sunCal = Calendar.getInstance().apply {
            timeInMillis = mondayMillis
            add(Calendar.DAY_OF_YEAR, 6)
        }
        val monStr = "${monCal.get(Calendar.MONTH) + 1} 月 ${monCal.get(Calendar.DAY_OF_MONTH)} 日"
        val sunStr = "${sunCal.get(Calendar.MONTH) + 1} 月 ${sunCal.get(Calendar.DAY_OF_MONTH)} 日"
        return "第 ${weekNum} 周（${monStr} 周一 ～ ${sunStr} 周日）"
    }

    fun formatWeekdayLabel(targetMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = targetMillis }
        val dayOfWeekIdx = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return "${WEEKDAY_NAMES[dayOfWeekIdx]} · ${month} 月 ${day} 日"
    }

    fun formatShortWeekTag(context: Context, targetMillis: Long): String {
        if (targetMillis <= 0L) return ""
        val weekNum = getAcademicWeekNumber(context, targetMillis)
        val cal = Calendar.getInstance().apply { timeInMillis = targetMillis }
        val dayOfWeekIdx = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        return "第 ${weekNum} 周 · ${WEEKDAY_NAMES[dayOfWeekIdx]}"
    }

    private fun normalizeToMondayStart(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val dow = get(Calendar.DAY_OF_WEEK)
            val offsetToMonday = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
            add(Calendar.DAY_OF_YEAR, offsetToMonday)
        }
        return cal.timeInMillis
    }

    private fun computeDefaultSemesterFirstMonday(nowMillis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val month = cal.get(Calendar.MONTH)
        val startCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            when {
                month >= Calendar.AUGUST -> {
                    set(Calendar.MONTH, Calendar.SEPTEMBER)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                month >= Calendar.FEBRUARY -> {
                    set(Calendar.MONTH, Calendar.FEBRUARY)
                    set(Calendar.DAY_OF_MONTH, 24)
                }
                else -> {
                    add(Calendar.YEAR, -1)
                    set(Calendar.MONTH, Calendar.SEPTEMBER)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
            }
        }
        return normalizeToMondayStart(startCal.timeInMillis)
    }

    /**
     * Converts Arabic digits ("15") or Chinese numerals ("三", "两点", "十二", "二十五", "三十") to Int.
     */
    fun parseChineseOrArabicInt(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim()
        s.toIntOrNull()?.let { return it }

        val digitMap = mapOf(
            '零' to 0, '〇' to 0,
            '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        if (s.length == 1) {
            if (s[0] == '十') return 10
            return digitMap[s[0]]
        }
        if (s.contains('十')) {
            val parts = s.split('十', limit = 2)
            val tens = if (parts[0].isEmpty()) 1 else (digitMap[parts[0].last()] ?: return null)
            val ones = if (parts.size < 2 || parts[1].isEmpty()) 0 else (digitMap[parts[1].first()] ?: return null)
            return tens * 10 + ones
        }
        var result = 0
        for (ch in s) {
            val d = digitMap[ch] ?: return null
            result = result * 10 + d
        }
        return result
    }

    private data class ParsedClockTime(
        val hour24: Int,
        val minute: Int,
        val periodHint: String
    )

    private fun resolve24Hour(rawHour: Int, period: String, fallbackContextPeriod: String = ""): Int {
        val effectivePeriod = period.ifBlank { fallbackContextPeriod }
        return when {
            effectivePeriod.contains("下午") ||
                effectivePeriod.contains("午后") ||
                effectivePeriod.contains("傍晚") ||
                effectivePeriod.contains("晚上") ||
                effectivePeriod.contains("今晚") ||
                effectivePeriod.contains("明晚") ||
                effectivePeriod.contains("夜里") ||
                effectivePeriod.contains("夜间") ||
                effectivePeriod.contains("晚") -> {
                when {
                    rawHour in 1..11 -> rawHour + 12
                    rawHour == 12 && (effectivePeriod.contains("夜") || effectivePeriod.contains("晚")) -> 23
                    else -> rawHour.coerceIn(0, 23)
                }
            }
            effectivePeriod.contains("中午") || effectivePeriod.contains("午间") -> {
                if (rawHour in 1..3) rawHour + 12 else rawHour.coerceIn(0, 23)
            }
            effectivePeriod.contains("凌晨") || effectivePeriod.contains("半夜") || effectivePeriod.contains("午夜") -> {
                if (rawHour == 12) 0 else rawHour.coerceIn(0, 23)
            }
            else -> rawHour.coerceIn(0, 23)
        }
    }

    private val SINGLE_TIME_PATTERN = Pattern.compile(
        "(凌晨|半夜|午夜|早上|早晨|今早|明早|今晨|明晨|上午|中午|午间|下午|午后|傍晚|晚上|今晚|明晚|夜里|夜间|早|晚)?\\s*" +
            "(?:" +
            "(\\d{1,2})\\s*[:：]\\s*(\\d{1,2})" +
            "|" +
            "(\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*[点时](?:\\s*(半)|\\s*(一刻)|\\s*(三刻)|\\s*(\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*分?)?" +
            ")"
    )

    private val TIME_RANGE_PATTERN = Pattern.compile(
        "((?:凌晨|早上|早晨|今早|明早|上午|中午|午间|下午|午后|傍晚|晚上|今晚|明晚|夜里|早|晚)?\\s*(?:\\d{1,2}\\s*[:：]\\s*\\d{1,2}|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*[点时](?:半|一刻|三刻|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*分?)?))" +
            "\\s*(?:到|至|~|～|—|–|-)\\s*" +
            "((?:凌晨|早上|早晨|上午|中午|午间|下午|午后|傍晚|晚上|夜里|早|晚)?\\s*(?:\\d{1,2}\\s*[:：]\\s*\\d{1,2}|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*[点时](?:半|一刻|三刻|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*分?)?))"
    )

    private fun parseClockTimeToken(token: String, inheritedPeriod: String = ""): ParsedClockTime? {
        val m = SINGLE_TIME_PATTERN.matcher(token.trim())
        if (!m.find()) return null
        val period = m.group(1)?.trim().orEmpty()
        val colonHourStr = m.group(2)
        val colonMinStr = m.group(3)
        if (colonHourStr != null && colonMinStr != null) {
            val rawHour = colonHourStr.toIntOrNull() ?: return null
            val minute = colonMinStr.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val hour24 = resolve24Hour(rawHour, period, inheritedPeriod)
            return ParsedClockTime(hour24, minute, period.ifBlank { inheritedPeriod })
        }

        val cnHourStr = m.group(4) ?: return null
        val rawHour = parseChineseOrArabicInt(cnHourStr) ?: return null
        val isHalf = m.group(5) != null
        val isQuarter = m.group(6) != null
        val isThreeQuarters = m.group(7) != null
        val cnMinStr = m.group(8)
        val minute = when {
            isHalf -> 30
            isQuarter -> 15
            isThreeQuarters -> 45
            !cnMinStr.isNullOrBlank() -> (parseChineseOrArabicInt(cnMinStr) ?: 0).coerceIn(0, 59)
            else -> 0
        }
        val hour24 = resolve24Hour(rawHour, period, inheritedPeriod)
        return ParsedClockTime(hour24, minute, period.ifBlank { inheritedPeriod })
    }

    /**
     * High-Precision Chinese Campus Notice & Natural Language Schedule Parser.
     * Accurately extracts date (explicit dates, Chinese dates, academic weeks, weekdays, relative days),
     * time or time-range (Arabic & Chinese numerals, 12h/24h periods, relative hours/minutes),
     * category, location, and clean title.
     */
    fun parseCampusNoticeText(
        rawText: String,
        nowMillis: Long = System.currentTimeMillis(),
        context: Context? = null
    ): ParsedCampusNotice {
        val cleaned = rawText.trim()
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        // Check relative minute/hour offset first (e.g., "半小时后", "两小时后", "45分钟后")
        val relMinutesMatcher = Pattern.compile("(\\d{1,3}|[一二两三四五六七八九十]{1,3})\\s*分钟(?:后|之后|内|以内)").matcher(cleaned)
        val relHoursMatcher = Pattern.compile("(\\d{1,2}|[一二两三四五六七八九十]{1,2})\\s*个?(半)?\\s*小时(?:后|之后|内|以内)").matcher(cleaned)
        val halfHourMatcher = Pattern.compile("半\\s*个?\\s*小时(?:后|之后|内|以内)").matcher(cleaned)

        var startTimeMillis: Long
        var deadlineMillis: Long
        var matchedDateLabel = ""

        if (relMinutesMatcher.find()) {
            val mins = parseChineseOrArabicInt(relMinutesMatcher.group(1)) ?: 30
            deadlineMillis = nowMillis + mins * 60_000L
            startTimeMillis = deadlineMillis
            matchedDateLabel = "${mins}分钟后"
        } else if (halfHourMatcher.find()) {
            deadlineMillis = nowMillis + 30 * 60_000L
            startTimeMillis = deadlineMillis
            matchedDateLabel = "半小时后"
        } else if (relHoursMatcher.find()) {
            val hrs = parseChineseOrArabicInt(relHoursMatcher.group(1)) ?: 1
            val extraHalf = if (relHoursMatcher.group(2) != null) 30L else 0L
            deadlineMillis = nowMillis + (hrs * 60L + extraHalf) * 60_000L
            startTimeMillis = deadlineMillis
            matchedDateLabel = if (extraHalf > 0) "${hrs}个半小时后" else "${hrs}小时后"
        } else {
            val baseDateCal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            var hasExplicitDate = false

            // 1A. Academic Week + Weekday: e.g., "第12周周五", "第十二周星期三"
            val academicWeekMatcher = Pattern.compile(
                "第\\s*(\\d{1,2}|[一二三四五六七八九十]{1,3})\\s*周\\s*(?:的)?\\s*(?:周|星期|礼拜)?([一二三四五六日天七])"
            ).matcher(cleaned)

            // 1B. Explicit Year/Month/Day with 月: e.g. "2026年11月5日", "十一月五号", "11月5日下午"
            val cnMonthDayMatcher = Pattern.compile(
                "(?:(20\\d{2})\\s*[年./-])?\\s*(\\d{1,2}|[一二三四五六七八九十]{1,2})\\s*月\\s*(\\d{1,2}|[一二三四五六七八九十]{1,3})\\s*(?:[日号]|(?=[\\s上午下午晚上早晚周星期\\d]|$))"
            ).matcher(cleaned)

            // 1C. Slash / Dash / Dot Month-Day: e.g. "2026-11-05", "11/05", "11.5" (not part of time like 11:05)
            val slashDotDateMatcher = Pattern.compile(
                "(?<![:\\d])(?:(20\\d{2})[./-])?(0?[1-9]|1[0-2])[./-](0?[1-9]|[12]\\d|3[01])(?![:\\d])"
            ).matcher(cleaned)

            // 1D. Relative Day Offset: "三天后", "5天后"
            val daysLaterMatcher = Pattern.compile(
                "(\\d{1,3}|[一二两三四五六七八九十]{1,3})\\s*个?\\s*[天日](?:后|之后|内|以内)"
            ).matcher(cleaned)

            // 1E. Relative Week Offset: "两周后", "1个星期后"
            val weeksLaterMatcher = Pattern.compile(
                "(\\d{1,2}|[一二两三四五六七八九十]{1,2})\\s*个?\\s*(?:周|星期|礼拜)(?:后|之后|内|以内)"
            ).matcher(cleaned)

            // 1F. Weekday: "本周五", "下周三", "下星期一", "周四", "礼拜天"
            val weekdayMatcher = Pattern.compile(
                "(下下周|下下星期|下下礼拜|下周|下星期|下礼拜|本周|这周|本星期|这星期|本礼拜|这礼拜|星期|礼拜|周)\\s*([一二三四五六日天七])"
            ).matcher(cleaned)

            if (academicWeekMatcher.find()) {
                val weekNum = parseChineseOrArabicInt(academicWeekMatcher.group(1)) ?: 1
                val dayChar = academicWeekMatcher.group(2) ?: "一"
                val weekOneMonday = if (context != null) {
                    getSemesterWeekOneMondayMillis(context)
                } else {
                    computeDefaultSemesterFirstMonday(nowMillis)
                }
                val dayOffset = weekdayCharToMondayOffset(dayChar)
                baseDateCal.timeInMillis =
                    weekOneMonday + ((weekNum - 1).toLong() * 7L + dayOffset) * 24L * 3600_000L
                hasExplicitDate = true
                matchedDateLabel = "第 ${weekNum} 周 · 周${ if (dayChar == "天" || dayChar == "七") "日" else dayChar }"
            } else if (cnMonthDayMatcher.find()) {
                val yearStr = cnMonthDayMatcher.group(1)
                val month = parseChineseOrArabicInt(cnMonthDayMatcher.group(2)) ?: (nowCal.get(Calendar.MONTH) + 1)
                val day = parseChineseOrArabicInt(cnMonthDayMatcher.group(3)) ?: nowCal.get(Calendar.DAY_OF_MONTH)
                if (!yearStr.isNullOrBlank()) {
                    baseDateCal.set(Calendar.YEAR, yearStr.toInt())
                }
                baseDateCal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                baseDateCal.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
                if (yearStr.isNullOrBlank() && baseDateCal.timeInMillis < nowMillis - 15L * 24L * 3600_000L) {
                    baseDateCal.add(Calendar.YEAR, 1)
                }
                hasExplicitDate = true
                matchedDateLabel = "${month}月${day}日"
            } else if (slashDotDateMatcher.find()) {
                val yearStr = slashDotDateMatcher.group(1)
                val month = slashDotDateMatcher.group(2)?.toIntOrNull() ?: (nowCal.get(Calendar.MONTH) + 1)
                val day = slashDotDateMatcher.group(3)?.toIntOrNull() ?: nowCal.get(Calendar.DAY_OF_MONTH)
                if (!yearStr.isNullOrBlank()) {
                    baseDateCal.set(Calendar.YEAR, yearStr.toInt())
                }
                baseDateCal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                baseDateCal.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
                if (yearStr.isNullOrBlank() && baseDateCal.timeInMillis < nowMillis - 15L * 24L * 3600_000L) {
                    baseDateCal.add(Calendar.YEAR, 1)
                }
                hasExplicitDate = true
                matchedDateLabel = "${month}月${day}日"
            } else if (cleaned.contains("大后天")) {
                baseDateCal.add(Calendar.DAY_OF_YEAR, 3)
                hasExplicitDate = true
                matchedDateLabel = "大后天"
            } else if (cleaned.contains("后天")) {
                baseDateCal.add(Calendar.DAY_OF_YEAR, 2)
                hasExplicitDate = true
                matchedDateLabel = "后天"
            } else if (cleaned.contains("明天") || cleaned.contains("明日") ||
                cleaned.contains("明早") || cleaned.contains("明晚") ||
                cleaned.contains("明晨") || cleaned.contains("次日")
            ) {
                baseDateCal.add(Calendar.DAY_OF_YEAR, 1)
                hasExplicitDate = true
                matchedDateLabel = "明天"
            } else if (cleaned.contains("今天") || cleaned.contains("今日") ||
                cleaned.contains("今晚") || cleaned.contains("今早") ||
                cleaned.contains("今晨") || cleaned.contains("今夜") ||
                cleaned.contains("本日") || cleaned.contains("当天")
            ) {
                hasExplicitDate = true
                matchedDateLabel = "今天"
            } else if (daysLaterMatcher.find()) {
                val days = parseChineseOrArabicInt(daysLaterMatcher.group(1)) ?: 1
                baseDateCal.add(Calendar.DAY_OF_YEAR, days.coerceIn(1, 365))
                hasExplicitDate = true
                matchedDateLabel = "${days}天后"
            } else if (weeksLaterMatcher.find()) {
                val weeks = parseChineseOrArabicInt(weeksLaterMatcher.group(1)) ?: 1
                baseDateCal.add(Calendar.DAY_OF_YEAR, (weeks * 7).coerceIn(7, 365))
                hasExplicitDate = true
                matchedDateLabel = "${weeks}周后"
            } else if (weekdayMatcher.find()) {
                val prefix = weekdayMatcher.group(1) ?: "周"
                val dayChar = weekdayMatcher.group(2) ?: "五"
                val currentMonday = normalizeToMondayStart(nowMillis)
                val dayOffset = weekdayCharToMondayOffset(dayChar)
                val weekBonus = when {
                    prefix.startsWith("下下") -> 14
                    prefix.startsWith("下") -> 7
                    else -> 0
                }
                baseDateCal.timeInMillis = currentMonday + (dayOffset + weekBonus) * 24L * 3600_000L
                val todayStart = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (baseDateCal.timeInMillis < todayStart && !prefix.startsWith("下")) {
                    baseDateCal.add(Calendar.DAY_OF_YEAR, 7)
                }
                hasExplicitDate = true
                matchedDateLabel = "${prefix}${if (dayChar == "天" || dayChar == "七") "日" else dayChar}"
            }

            // Detect overall period hint in sentence (e.g. "周五晚上在学习通提交，10点截止")
            val sentencePeriodHint = when {
                cleaned.contains("凌晨") || cleaned.contains("半夜") || cleaned.contains("午夜") -> "凌晨"
                cleaned.contains("早上") || cleaned.contains("早晨") || cleaned.contains("今早") ||
                    cleaned.contains("明早") || cleaned.contains("今晨") || cleaned.contains("明晨") -> "早上"
                cleaned.contains("上午") -> "上午"
                cleaned.contains("中午") || cleaned.contains("午间") -> "中午"
                cleaned.contains("下午") || cleaned.contains("午后") -> "下午"
                cleaned.contains("傍晚") -> "傍晚"
                cleaned.contains("晚上") || cleaned.contains("今晚") || cleaned.contains("明晚") ||
                    cleaned.contains("夜里") || cleaned.contains("夜间") ||
                    Regex("[一二三四五六日天today明今]晚").containsMatchIn(cleaned) -> "晚上"
                else -> ""
            }

            // 2. Parse Time Range OR Single Time
            val rangeMatcher = TIME_RANGE_PATTERN.matcher(cleaned)
            val singleMatcher = SINGLE_TIME_PATTERN.matcher(cleaned)

            if (rangeMatcher.find()) {
                val startToken = rangeMatcher.group(1) ?: ""
                val endToken = rangeMatcher.group(2) ?: ""
                val startParsed = parseClockTimeToken(startToken, sentencePeriodHint)
                val endParsed = parseClockTimeToken(
                    endToken,
                    startParsed?.periodHint?.ifBlank { sentencePeriodHint } ?: sentencePeriodHint
                )
                val sHour = startParsed?.hour24 ?: 14
                val sMin = startParsed?.minute ?: 0
                var eHour = endParsed?.hour24 ?: (sHour + 1).coerceAtMost(23)
                val eMin = endParsed?.minute ?: 0
                if (eHour < sHour && eHour in 1..11) {
                    eHour += 12
                }

                val startCal = (baseDateCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, sHour.coerceIn(0, 23))
                    set(Calendar.MINUTE, sMin.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val endCal = (baseDateCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, eHour.coerceIn(0, 23))
                    set(Calendar.MINUTE, eMin.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (!hasExplicitDate && endCal.timeInMillis <= nowMillis) {
                    startCal.add(Calendar.DAY_OF_YEAR, 1)
                    endCal.add(Calendar.DAY_OF_YEAR, 1)
                    matchedDateLabel = "明天"
                } else if (!hasExplicitDate) {
                    matchedDateLabel = "今天"
                }
                startTimeMillis = startCal.timeInMillis
                deadlineMillis = endCal.timeInMillis.coerceAtLeast(startTimeMillis)
            } else if (singleMatcher.find()) {
                val parsedTime = parseClockTimeToken(singleMatcher.group(0) ?: "", sentencePeriodHint)
                val hour = parsedTime?.hour24 ?: 18
                val minute = parsedTime?.minute ?: 0
                val pointCal = (baseDateCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                    set(Calendar.MINUTE, minute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (!hasExplicitDate && pointCal.timeInMillis <= nowMillis) {
                    pointCal.add(Calendar.DAY_OF_YEAR, 1)
                    matchedDateLabel = "明天"
                } else if (!hasExplicitDate) {
                    matchedDateLabel = "今天"
                }
                deadlineMillis = pointCal.timeInMillis
                startTimeMillis = deadlineMillis
            } else {
                // Period-only or no time specified
                val (defaultHour, defaultMin) = when (sentencePeriodHint) {
                    "凌晨" -> 1 to 0
                    "早上" -> 8 to 30
                    "上午" -> 10 to 0
                    "中午" -> 12 to 0
                    "下午" -> 15 to 0
                    "傍晚" -> 18 to 0
                    "晚上" -> 20 to 0
                    else -> {
                        val isSubmission = cleaned.contains("交") || cleaned.contains("提交") ||
                            cleaned.contains("截止") || cleaned.contains("DDL", ignoreCase = true)
                        if (isSubmission) {
                            23 to 59
                        } else if (hasExplicitDate) {
                            10 to 0
                        } else {
                            val nextHour = (nowCal.get(Calendar.HOUR_OF_DAY) + 2).coerceIn(8, 22)
                            nextHour to 0
                        }
                    }
                }
                val pointCal = (baseDateCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, defaultHour)
                    set(Calendar.MINUTE, defaultMin)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (!hasExplicitDate && pointCal.timeInMillis <= nowMillis) {
                    pointCal.add(Calendar.DAY_OF_YEAR, 1)
                    matchedDateLabel = "明天"
                } else if (!hasExplicitDate) {
                    matchedDateLabel = "今天"
                }
                deadlineMillis = pointCal.timeInMillis
                startTimeMillis = deadlineMillis
            }
        }

        // 3. Parse Category
        val category = when {
            cleaned.contains("考") || cleaned.contains("测验") || cleaned.contains("模考") ||
                cleaned.contains("四级") || cleaned.contains("六级") || cleaned.contains("复习") -> "考试复习"
            cleaned.contains("实验") || cleaned.contains("科研") || cleaned.contains("论文") ||
                cleaned.contains("组会") || cleaned.contains("开题") || cleaned.contains("文献") -> "科研实验"
            cleaned.contains("社团") || cleaned.contains("招新") || cleaned.contains("比赛") ||
                cleaned.contains("活动") || cleaned.contains("志愿") || cleaned.contains("晚会") -> "社团活动"
            cleaned.contains("实习") || cleaned.contains("简历") || cleaned.contains("兼职") ||
                cleaned.contains("面试") || cleaned.contains("宣讲") -> "工作"
            cleaned.contains("取快递") || cleaned.contains("拿快递") || cleaned.contains("买") ||
                cleaned.contains("超市") || cleaned.contains("医院") || cleaned.contains("聚餐") ||
                cleaned.contains("电影") || cleaned.contains("跑步") || cleaned.contains("健身") -> "个人"
            else -> "课程作业"
        }

        // 4. Parse Location / Submission Platform
        val locationKeywords = listOf(
            "学习通", "雨课堂", "腾讯会议", "飞书", "钉钉", "邮箱", "教务网",
            "超星", "BB平台", "Canvas", "图书馆", "体育馆", "大活", "学生活动中心", "食堂", "操场"
        )
        val platformMatch = locationKeywords.firstOrNull { cleaned.contains(it) }
        val roomMatcher = Pattern.compile(
            "(?:在|到|于|去)?\\s*([一二三四五六七八九十A-Za-z0-9]{1,8}(?:教|教学楼|实验楼|综合楼|机电楼|信息楼|理学楼|文科楼|楼|阶|实|馆|室|机房)[-—]?[A-Za-z0-9一二三四五六楼层室]{0,6})"
        ).matcher(cleaned)
        val location = when {
            roomMatcher.find() -> roomMatcher.group(1)?.trim().orEmpty()
            platformMatch != null -> platformMatch
            else -> ""
        }

        // 5. Parse Clean Actionable Title
        val bookMarkMatcher = Pattern.compile("《([^》]{2,24})》").matcher(cleaned)
        val bracketMatcher = Pattern.compile("【([^】]{2,20})】").matcher(cleaned)
        val extractedTitle = when {
            bookMarkMatcher.find() -> {
                val bookName = bookMarkMatcher.group(1) ?: ""
                val suffix = when {
                    cleaned.contains("实验") -> "实验报告提交"
                    cleaned.contains("作业") -> "课程作业提交"
                    cleaned.contains("答辩") -> "课程答辩"
                    cleaned.contains("考试") || cleaned.contains("测验") -> "考试复习"
                    else -> "待办事项"
                }
                "《$bookName》$suffix"
            }
            bracketMatcher.find() -> {
                val tag = bracketMatcher.group(1) ?: ""
                val rest = cleaned.replace("【$tag】", "").trim()
                    .split("，", "。", "！", "\n", "；")
                    .firstOrNull { it.length >= 3 }
                    ?.let { stripLeadingTimeAndBoilerplate(it) }
                    ?.take(20)
                    ?.ifEmpty { tag } ?: tag
                rest
            }
            else -> {
                val clauses = cleaned
                    .replace(Regex("^(各位同学|同学们|通知|群公告|全体成员|提醒)[：:，,\\s]*"), "")
                    .split("，", "。", "；", "！", "\n")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val actionClause = clauses.firstOrNull {
                    it.contains("提交") || it.contains("上交") || it.contains("交") ||
                        it.contains("完成") || it.contains("参加") || it.contains("考试") ||
                        it.contains("答辩") || it.contains("作业") || it.contains("实验") ||
                        it.contains("开会") || it.contains("班会") || it.contains("组会") ||
                        it.contains("讲座")
                } ?: clauses.firstOrNull() ?: "新建校园备忘"
                stripLeadingTimeAndBoilerplate(actionClause)
                    .ifEmpty { actionClause }
                    .take(24)
            }
        }

        val timeSummary = if (startTimeMillis != deadlineMillis) {
            val endFmt = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(deadlineMillis))
            "${MemoAlarmScheduler.formatDateTime(startTimeMillis)} ~ $endFmt"
        } else {
            MemoAlarmScheduler.formatDateTime(deadlineMillis)
        }

        return ParsedCampusNotice(
            title = extractedTitle,
            plainContent = cleaned,
            category = category,
            location = location,
            startTimeMillis = startTimeMillis,
            deadlineMillis = deadlineMillis,
            summaryHint = "已识别：${extractedTitle} · 时间 $timeSummary" +
                if (location.isNotBlank()) " · 地点 $location" else ""
        )
    }

    private fun weekdayCharToMondayOffset(dayChar: String): Int = when (dayChar) {
        "一" -> 0
        "二" -> 1
        "三" -> 2
        "四" -> 3
        "五" -> 4
        "六" -> 5
        else -> 6
    }

    private fun stripLeadingTimeAndBoilerplate(input: String): String {
        var s = input.trim()
        s = s.replace(Regex("^请?(?:大家|同学们|各位同学|各位)?\\s*(?:务必要?|记得|按时|准时)?\\s*(?:于|在)?\\s*"), "")
        // Strip leading date/time expressions
        s = s.replace(
            Regex("^(?:(?:20\\d{2}[年./-])?(?:\\d{1,2}|[一二三四五六七八九十]{1,2})[月./-](?:\\d{1,2}|[一二三四五六七八九十]{1,3})[日号]?|大后天|后天|明天|明日|明早|明晚|明晨|次日|今天|今日|今晚|今早|今晨|今夜|本日|当天|(?:第\\s*(?:\\d{1,2}|[一二三四五六七八九十]{1,3})\\s*周)?\\s*(?:下下周|下下星期|下周|下星期|本周|这周|本星期|星期|礼拜|周)[一二三四五六日天七]|(?:\\d{1,3}|[一二两三四五六七八九十]{1,3})\\s*个?(?:天|日|周|星期|小时|分钟)(?:后|之后|内|以内))\\s*"),
            ""
        )
        // Strip leading time range or clock time
        s = s.replace(
            Regex("^(?:(?:凌晨|半夜|午夜|早上|早晨|今早|明早|上午|中午|午间|下午|午后|傍晚|晚上|今晚|明晚|夜里|夜间|早|晚)?\\s*(?:\\d{1,2}\\s*[:：]\\s*\\d{1,2}|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*[点时](?:半|一刻|三刻|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*分?)?)?(?:\\s*(?:到|至|~|～|—|–|-)\\s*(?:凌晨|早上|上午|中午|下午|傍晚|晚上|早|晚)?\\s*(?:\\d{1,2}\\s*[:：]\\s*\\d{1,2}|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*[点时](?:半|一刻|三刻|(?:\\d{1,2}|[零〇一二两三四五六七八九十]{1,3})\\s*分?)?))?)+\\s*(?:前|之前|以前|准时|左右)?\\s*"),
            ""
        )
        s = s.replace(Regex("^(?:于|在|到|去)\\s*"), "")
        return s.trim()
    }
}
