package com.kilas.ecolens.data.repository

import com.kilas.ecolens.R
import com.kilas.ecolens.data.model.EncyclopediaItem

/** Article texts live in the strings.xml resources so they follow the user's language. */
class EducationRepository {

    fun getEncyclopediaItems(): List<EncyclopediaItem> = listOf(
        EncyclopediaItem(
            "enc_1", R.string.category_organic, R.color.category_organik,
            R.string.enc_organic_title, R.string.enc_organic_desc, R.string.enc_organic_content, "🌱"
        ),
        EncyclopediaItem(
            "enc_2", R.string.category_inorganic, R.color.category_anorganik,
            R.string.enc_inorganic_title, R.string.enc_inorganic_desc, R.string.enc_inorganic_content, "🍾"
        ),
        EncyclopediaItem(
            "enc_3", R.string.category_hazardous, R.color.category_b3,
            R.string.enc_hazardous_title, R.string.enc_hazardous_desc, R.string.enc_hazardous_content, "🔋"
        ),
        EncyclopediaItem(
            "enc_4", R.string.enc_label_3r, R.color.primary,
            R.string.enc_reduce_title, R.string.enc_reduce_desc, R.string.enc_reduce_content, "🛑"
        ),
        EncyclopediaItem(
            "enc_5", R.string.enc_label_3r, R.color.primary,
            R.string.enc_reuse_title, R.string.enc_reuse_desc, R.string.enc_reuse_content, "🔄"
        ),
        EncyclopediaItem(
            "enc_6", R.string.enc_label_3r, R.color.primary,
            R.string.enc_recycle_title, R.string.enc_recycle_desc, R.string.enc_recycle_content, "♻️"
        )
    )
}
