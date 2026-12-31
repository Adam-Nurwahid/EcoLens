package com.kilas.ecolens.data.model

import androidx.annotation.ColorRes
import androidx.annotation.StringRes

data class EncyclopediaItem(
    val id: String,
    @StringRes val labelResId: Int,
    @ColorRes val labelColorResId: Int,
    @StringRes val titleResId: Int,
    @StringRes val shortDescResId: Int,
    @StringRes val fullContentResId: Int,
    val iconEmoji: String
)
