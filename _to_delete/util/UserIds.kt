package com.adam.ecolens.util

import java.text.Normalizer

/**
 * Turns the name typed at login into the Firestore document ID used for the account.
 * Ordinary names are returned unchanged, so existing accounts keep working.
 */
object UserIds {

    private const val MAX_NAME_LENGTH = 100
    private val RESERVED = Regex("__.*__")

    /** Same name typed on different keyboards (e.g. composed/decomposed accents) must match. */
    fun cleanName(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFC).trim().take(MAX_NAME_LENGTH).trim()

    /** Firestore rejects IDs that contain "/", are "." or "..", or look like "__x__". */
    fun fromName(cleanName: String): String {
        val id = cleanName.replace('/', '_')
        return if (id == "." || id == ".." || RESERVED.matches(id)) "u_$id" else id
    }
}
