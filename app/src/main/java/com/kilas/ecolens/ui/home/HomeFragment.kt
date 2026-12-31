package com.kilas.ecolens.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.kilas.ecolens.MainActivity
import com.kilas.ecolens.R
import com.kilas.ecolens.data.local.SessionManager
import com.kilas.ecolens.databinding.FragmentHomeBinding
import com.kilas.ecolens.ui.ViewModelFactory
import com.kilas.ecolens.util.formatNumber

/**
 * Home screen — displays user name, total points, and daily tip.
 * Data is loaded from Firestore via [HomeViewModel].
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels {
        ViewModelFactory(requireContext())
    }

    /** One-time Dashboard coach-marks tutorial — lazily created, safe to access post-layout. */
    private val tutorialManager by lazy {
        DashboardTutorialManager(
            fragment = this,
            sessionManager = SessionManager(requireContext())
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvDailyTip.text = resources.getStringArray(R.array.daily_tips).random()

        // Navigation shortcuts
        binding.cardHeroBanner.setOnClickListener { openTab(R.id.navigation_learn) }
        binding.btnBannerScan.setOnClickListener { openTab(R.id.navigation_learn) }
        binding.cardShortcutScan.setOnClickListener { openTab(R.id.navigation_scan) }
        binding.cardShortcutLearn.setOnClickListener { openTab(R.id.navigation_learn) }
        binding.cardShortcutQuiz.setOnClickListener { openTab(R.id.navigation_quiz) }

        viewModel.userProfile.observe(viewLifecycleOwner) { profile ->
            profile?.let {
                binding.tvStudentName.text = it.name
                binding.tvUserPoints.text =
                    getString(R.string.xp_value, requireContext().formatNumber(it.totalPoints))
            }
        }

        // Start the one-time walkthrough after the first layout pass, so every target view
        // has real coordinates. Posted because views must not be added during layout.
        binding.root.doOnLayout { root ->
            root.post {
                if (_binding != null) tutorialManager.showIfNeeded()
            }
        }
    }

    /** Refresh every time the screen is shown, so XP earned in a quiz or scan appears. */
    override fun onResume() {
        super.onResume()
        viewModel.loadData()
    }

    private fun openTab(@IdRes itemId: Int) {
        (requireActivity() as MainActivity).openTab(itemId)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tutorialManager.removeOverlay()
        _binding = null
    }
}
