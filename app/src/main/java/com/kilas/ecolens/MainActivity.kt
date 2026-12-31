package com.kilas.ecolens

import android.os.Bundle
import android.view.View
import androidx.annotation.IdRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.kilas.ecolens.data.local.SessionManager
import com.kilas.ecolens.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyWindowInsets()

        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        // Link BottomNavigationView with Navigation Controller
        binding.bottomNavView.setupWithNavController(navController)

        // Control bottom nav visibility based on destination
        navController.addOnDestinationChangedListener { _, destination, _ ->
            when (destination.id) {
                R.id.loginFragment,
                R.id.registerFragment,
                R.id.onboardingFragment,
                R.id.quizPlayFragment -> {
                    binding.bottomNavView.visibility = View.GONE
                }
                else -> {
                    binding.bottomNavView.visibility = View.VISIBLE
                }
            }
        }

        // Only on a fresh start: after a rotation or language change the NavController
        // restores its own back stack.
        if (savedInstanceState == null) {
            firstDestination()?.let { destinationId ->
                // Pop the entire back stack so this screen is the sole root
                val navOptions = NavOptions.Builder()
                    .setPopUpTo(R.id.nav_graph, true)
                    .build()
                navController.navigate(destinationId, null, navOptions)
            }
        }
    }

    /** The screen to show instead of Home, or null if the user can go straight to Home. */
    @IdRes
    private fun firstDestination(): Int? {
        val sessionManager = SessionManager(this)
        sessionManager.retireLegacySession()
        return when {
            !AppContainer.get(this).authRepository.isLoggedIn() -> R.id.loginFragment
            !sessionManager.hasCompletedOnboarding() -> R.id.onboardingFragment
            else -> null
        }
    }

    /** Switches tab exactly as if the user had tapped it, so the back stack stays consistent. */
    fun openTab(@IdRes itemId: Int) {
        binding.bottomNavView.selectedItemId = itemId
    }

    /** Keeps content clear of system bars, camera cutouts and the keyboard (Android 15+ is edge-to-edge). */
    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.container) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }
}
