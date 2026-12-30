package com.adam.ecolens.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.adam.ecolens.R
import com.adam.ecolens.data.model.CategoryStat
import com.adam.ecolens.data.model.WasteCategory
import com.adam.ecolens.databinding.FragmentProfileBinding
import com.adam.ecolens.ui.ViewModelFactory
import com.adam.ecolens.ui.profile.adapter.ScanHistoryAdapter
import com.adam.ecolens.util.formatNumber
import com.adam.ecolens.util.formatPercent
import com.adam.ecolens.util.navigateSafely
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

/**
 * Profile screen — displays user info, scan history, and category breakdown.
 * All data is fetched from Firestore via [ProfileViewModel].
 */
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels {
        ViewModelFactory(requireContext())
    }

    private lateinit var scanHistoryAdapter: ScanHistoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupLanguage()
        setupLogout()
        observeViewModel()
    }

    /**
     * Refresh profile data every time the fragment becomes visible.
     * This ensures the pie chart, scan history, and points are always
     * up-to-date after the user returns from the Scan screen.
     */
    override fun onResume() {
        super.onResume()
        viewModel.loadProfileData()
    }

    private fun setupRecyclerView() {
        scanHistoryAdapter = ScanHistoryAdapter()
        binding.rvScanHistory.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = scanHistoryAdapter
        }
    }

    private fun setupLanguage() {
        binding.btnLanguage.setOnClickListener {
            val names = arrayOf(getString(R.string.language_system)) + LANGUAGES.map { it.second }
            val current = AppCompatDelegate.getApplicationLocales().get(0)?.language
            // Compare Locale objects' codes: Android may report Indonesian as "in" or "id"
            val checked = 1 + LANGUAGES.indexOfFirst { Locale.forLanguageTag(it.first).language == current }

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.language)
                .setSingleChoiceItems(names, checked) { dialog, which ->
                    dialog.dismiss()
                    val locales = if (which == 0) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(LANGUAGES[which - 1].first)
                    }
                    AppCompatDelegate.setApplicationLocales(locales)
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }
    }

    private fun setupLogout() {
        binding.btnLogout.setOnClickListener {
            viewModel.logout()
            findNavController().navigateSafely(R.id.action_profile_to_login)
        }
    }

    private fun observeViewModel() {
        // Observe Firestore user profile (LiveData — replaces Room Flow)
        viewModel.userProfile.observe(viewLifecycleOwner) { profile ->
            profile?.let {
                binding.tvProfileName.text = it.name
                binding.tvProfileUsername.text = "@${it.name.lowercase().replace(" ", "_")}"
                binding.tvProfilePoints.text = getString(R.string.xp_value, requireContext().formatNumber(it.totalPoints))
                binding.tvProfileLevel.text = getString(R.string.level_value, it.unlockedLevel)
            }
        }

        // Observe scan history list
        viewModel.scanHistory.observe(viewLifecycleOwner) { history ->
            if (history.isEmpty()) {
                binding.tvEmptyHistory.visibility = View.VISIBLE
                binding.rvScanHistory.visibility = View.GONE
            } else {
                binding.tvEmptyHistory.visibility = View.GONE
                binding.rvScanHistory.visibility = View.VISIBLE
                scanHistoryAdapter.submitList(history.take(MAX_HISTORY_ITEMS))
            }
        }

        // Observe category statistics
        viewModel.categoryStats.observe(viewLifecycleOwner) { stats ->
            binding.chartDonut.setCategoryStats(stats)

            val map = stats.associateBy { it.category }
            // The same numbers are readable as text next to the chart
            val organic = statText(WasteCategory.ORGANIK, map[WasteCategory.ORGANIK])
            val inorganic = statText(WasteCategory.ANORGANIK, map[WasteCategory.ANORGANIK])
            val hazardous = statText(WasteCategory.B3, map[WasteCategory.B3])

            binding.tvOrganikStat.text = organic
            binding.tvAnorganikStat.text = inorganic
            binding.tvB3Stat.text = hazardous
        }
    }

    private fun statText(category: WasteCategory, stat: CategoryStat?): String = getString(
        R.string.category_stat,
        getString(category.shortNameResId),
        requireContext().formatNumber((stat?.count ?: 0).toLong()),
        requireContext().formatPercent(stat?.percentage ?: 0f, 0)
    )

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        /** The history list is not recycled inside the scroll view, so keep it short. */
        const val MAX_HISTORY_ITEMS = 20

        /**
         * Language tag to its own name (never translated, so everyone can find theirs).
         * Keep in sync with res/xml/locales_config.xml.
         */
        val LANGUAGES = listOf(
            "en" to "English",
            "id" to "Bahasa Indonesia",
            "es" to "Español",
            "ar" to "العربية"
        )
    }
}
