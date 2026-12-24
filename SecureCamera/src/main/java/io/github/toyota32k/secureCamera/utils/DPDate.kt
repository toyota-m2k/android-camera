package io.github.toyota32k.secureCamera.utils

import java.util.Calendar

/**
 * 日付（年月日）。month は 0 から始まる（Calendar.MONTH と同じ）。
 *
 * intValue は設定（Settings.PlayListSetting）に保存されるので、値の形式を変えないこと。
 */
data class DPDate(val intValue: Int) {
    constructor(year: Int, month: Int, day: Int) : this(year * 10000 + month * 100 + day)

    val year: Int get() = intValue / 10000
    val month: Int get() = (intValue % 10000) / 100
    val day: Int get() = intValue % 100

    val isValid: Boolean get() = intValue > 0 && intValue != Int.MAX_VALUE

    fun coerceIn(min: DPDate, max: DPDate) = DPDate(intValue.coerceIn(min.intValue, max.intValue))

    operator fun compareTo(d: DPDate): Int = intValue.compareTo(d.intValue)

    override fun toString(): String = "$year / ${month + 1} / $day"

    companion object {
        val Today: DPDate
            get() = Calendar.getInstance().run { DPDate(get(Calendar.YEAR), get(Calendar.MONTH), get(Calendar.DAY_OF_MONTH)) }
        val Invalid = DPDate(0)
        val InvalidMin get() = Invalid
        val InvalidMax = DPDate(Int.MAX_VALUE)
        fun fromInt(v: Int) = DPDate(v / 10000, (v % 10000) / 100, v % 100)
    }
}
