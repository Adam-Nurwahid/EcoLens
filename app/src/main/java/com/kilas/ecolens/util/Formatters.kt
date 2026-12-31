package com.kilas.ecolens.util

import android.content.Context
import androidx.core.os.ConfigurationCompat
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

/** The locale the UI is currently shown in (respects the in-app language choice). */
val Context.currentLocale: Locale
    get() = ConfigurationCompat.getLocales(resources.configuration).get(0) ?: Locale.getDefault()

fun Context.formatNumber(value: Long): String =
    NumberFormat.getIntegerInstance(currentLocale).format(value)

/** Formats a 0..100 value as a percentage, e.g. 98.5f -> "98.5%" (en), "98,5%" (id). */
fun Context.formatPercent(valueOutOf100: Float, decimals: Int): String {
    val format = NumberFormat.getPercentInstance(currentLocale)
    format.minimumFractionDigits = decimals
    format.maximumFractionDigits = decimals
    return format.format(valueOutOf100 / 100.0)
}

fun Context.formatDateTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, currentLocale)
        .format(Date(millis))
