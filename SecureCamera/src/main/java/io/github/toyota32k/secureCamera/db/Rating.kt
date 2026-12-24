package io.github.toyota32k.secureCamera.db

import androidx.annotation.DrawableRes
import io.github.toyota32k.secureCamera.R

enum class Rating(val ytLabel:String, val v:Int, @param:DrawableRes val icon:Int, val flag:Int) {
    RatingNone("NORMAL", 3, R.drawable.ic_none, 0x1),
    Rating1("DREADFUL", 1, R.drawable.ic_rating_1, 0x2),
    Rating2("BAD", 2, R.drawable.ic_rating_2, 0x4),
    Rating3("GOOD", 4, R.drawable.ic_rating_3, 0x8),
    Rating4("EXCELLENT", 5, R.drawable.ic_rating_4, 0x10);

    companion object {
        fun fromValue(v: Int, def: Rating = RatingNone): Rating {
            return entries.find { it.v == v } ?: def
        }

        fun fromBitFlags(flag: Int): List<Rating> {
            return entries.filter { (flag and it.flag) != 0 }
        }
        fun List<Rating>.toBitFlags(): Int {
            return fold(0) { acc, r -> acc or r.flag }
        }
    }
}
