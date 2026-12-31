package com.kilas.ecolens.util

import android.os.Bundle
import androidx.annotation.IdRes
import androidx.navigation.NavController

/**
 * Navigates only if [actionId] is valid from the current destination.
 * A quick double tap would otherwise fire the action twice; by the second time the
 * destination has already changed and navigate() throws IllegalArgumentException.
 */
fun NavController.navigateSafely(@IdRes actionId: Int, args: Bundle? = null) {
    if (currentDestination?.getAction(actionId) != null) {
        navigate(actionId, args)
    }
}
