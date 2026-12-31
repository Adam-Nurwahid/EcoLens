package com.kilas.ecolens.data.model

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.kilas.ecolens.R

/**
 * [id] is the stable label used by the ML model and stored in Firestore — never translate it.
 * Everything shown to the user comes from string resources.
 */
enum class WasteCategory(
    val id: String,
    @StringRes val nameResId: Int,
    @StringRes val shortNameResId: Int,
    @StringRes val disposalTipResId: Int,
    @ColorRes val colorResId: Int,
    @ColorRes val lightBgResId: Int,
    val emoji: String
) {
    ORGANIK(
        id = "organik",
        nameResId = R.string.category_organic,
        shortNameResId = R.string.category_organic_short,
        disposalTipResId = R.string.disposal_tip_organic,
        colorResId = R.color.category_organik,
        lightBgResId = R.color.category_organik_light,
        emoji = "🌱"
    ),
    ANORGANIK(
        id = "anorganik",
        nameResId = R.string.category_inorganic,
        shortNameResId = R.string.category_inorganic_short,
        disposalTipResId = R.string.disposal_tip_inorganic,
        colorResId = R.color.category_anorganik,
        lightBgResId = R.color.category_anorganik_light,
        emoji = "🍾"
    ),
    B3(
        id = "b3",
        nameResId = R.string.category_hazardous,
        shortNameResId = R.string.category_hazardous_short,
        disposalTipResId = R.string.disposal_tip_hazardous,
        colorResId = R.color.category_b3,
        lightBgResId = R.color.category_b3_light,
        emoji = "🔋"
    );

    companion object {
        fun fromLabel(label: String): WasteCategory {
            return when (label.lowercase().trim()) {
                "organik" -> ORGANIK
                "anorganik" -> ANORGANIK
                "b3" -> B3
                else -> ANORGANIK
            }
        }
    }
}
