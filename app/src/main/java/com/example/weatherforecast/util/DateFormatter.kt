package com.example.weatherforecast.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 时间格式化的唯一出口：三个页面和导出共用，避免"同一个数据三种显示样子"。
 * 日记日期只保存日历日（epochDay），不使用本地零点毫秒，跨时区不会漂移。
 */
object DateFormatter {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    private val fullFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")
    private val shortFormatter = DateTimeFormatter.ofPattern("MM-dd")
    private val yearMonthFormatter = DateTimeFormatter.ofPattern("yyyy年M月")

    fun today(): LocalDate = LocalDate.now(zone)

    /**
     * Material3 DatePicker 返回的是"当天 0 点的 UTC 毫秒"，
     * 直接入库会在东八区显示成前一天，必须先按 UTC 取出日期再换成本地当天 0 点。
     */
    fun fromDatePickerUtcMillis(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

    /** 反向转换：把"本地当天 0 点"换成 DatePicker 认识的 UTC 毫秒（回显已选日期） */
    fun toDatePickerUtcMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun isToday(date: LocalDate): Boolean = date == LocalDate.now(zone)

    fun formatFull(date: LocalDate): String = date.format(fullFormatter)

    fun formatShort(date: LocalDate): String = date.format(shortFormatter)

    fun formatYearMonth(year: Int, month: Int): String =
        LocalDate.of(year, month, 1).format(yearMonthFormatter)

    fun yearOf(date: LocalDate): Int = date.year

    fun monthOf(date: LocalDate): Int = date.monthValue
}
