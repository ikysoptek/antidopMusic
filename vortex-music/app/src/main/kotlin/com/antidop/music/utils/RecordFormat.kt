package com.antidop.music.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.antidop.music.R
import java.util.Locale

/** Format angka rekor: >= 1000 tampil "1.000+" (pemisah titik gaya Indonesia). */
object RecordFormat {
    fun count(n: Long): String =
        if (n >= 1000L) String.format(Locale.US, "%,d", n).replace(',', '.') + "+" else n.toString()

    fun count(n: Int): String = count(n.toLong())
}

/** Label "N Hari" (lokal) dengan format 1.000+ untuk streak besar. */
@Composable
fun streakDaysLabel(n: Int): String {
    val base = stringResource(R.string.streak_days_count, n)
    return if (n >= 1000) base.replace(n.toString(), RecordFormat.count(n)) else base
}
