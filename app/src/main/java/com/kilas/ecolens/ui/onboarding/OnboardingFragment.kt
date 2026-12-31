package com.kilas.ecolens.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.ArrayRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.kilas.ecolens.R
import com.kilas.ecolens.data.local.SessionManager
import com.kilas.ecolens.databinding.FragmentOnboardingBinding
import com.kilas.ecolens.ui.ViewModelFactory
import com.kilas.ecolens.util.navigateSafely
import com.google.android.material.button.MaterialButton

/**
 * First-time onboarding survey.
 *
 * Shown exactly once — after a successful login — to gauge the user's baseline
 * knowledge about waste and recycling. Answers and the completion flag are
 * persisted via [SessionManager] (SharedPreferences) before navigating to Home.
 *
 * Survey progress is kept in this fragment and saved across configuration changes.
 */
class OnboardingFragment : Fragment() {

    private var _binding: FragmentOnboardingBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager

    /**
     * One survey question. Texts come from resources; [storedAnswers] are the labels saved to
     * Firestore. They stay the same in every UI language so that results can be compared,
     * and match what earlier app versions saved.
     */
    private class Question(
        @ArrayRes val optionsResId: Int,
        val storedAnswers: List<String>,
        val points: List<Int>
    )

    // Q1–Q4 rate knowledge (most knowledgeable option = most points); Q5 is only a preference.
    private val questions = listOf(
        Question(
            R.array.onboarding_options_1,
            listOf("✅  Ya, tahu", "🤔  Kurang yakin", "❌  Belum tahu"),
            listOf(10, 5, 2)
        ),
        Question(
            R.array.onboarding_options_2,
            listOf("✅  Selalu", "🔄  Kadang-kadang", "❌  Belum pernah"),
            listOf(10, 5, 2)
        ),
        Question(
            R.array.onboarding_options_3,
            listOf("✅  Sering", "🔄  Jarang", "❌  Tidak pernah"),
            listOf(10, 5, 2)
        ),
        Question(
            R.array.onboarding_options_4,
            listOf("✅  Ya, tahu", "🤔  Pernah dengar", "❌  Belum tahu"),
            listOf(10, 5, 2)
        ),
        Question(
            R.array.onboarding_options_5,
            listOf("📚  Belajar tentang lingkungan", "🔍  Mengidentifikasi sampah", "🎮  Bermain kuis"),
            listOf(5, 5, 5)
        )
    )

    private var currentStep = 0
    /** Index of the chosen option per question, or [NO_ANSWER]. */
    private var selectedOptions = IntArray(questions.size) { NO_ANSWER }
    private val viewModel: OnboardingViewModel by viewModels { ViewModelFactory(requireContext()) }

    // ---------------------------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------------------------

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOnboardingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sessionManager = SessionManager(requireContext())

        // Restore state after configuration change
        savedInstanceState?.let {
            currentStep = it.getInt(STATE_STEP, 0)
            it.getIntArray(STATE_ANSWERS)?.let { saved -> selectedOptions = saved }
        }

        renderStep()

        binding.btnNext.setOnClickListener { onNextClicked() }
        binding.tvSkip.setOnClickListener { finishOnboarding() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, currentStep)
        outState.putIntArray(STATE_ANSWERS, selectedOptions)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // ---------------------------------------------------------------------------
    // Rendering
    // ---------------------------------------------------------------------------

    private fun renderStep() {
        val question = questions[currentStep]
        val total = questions.size
        val stepNumber = currentStep + 1

        // Progress bar
        binding.progressIndicator.max = total
        binding.progressIndicator.progress = stepNumber
        binding.tvStepCounter.text = getString(R.string.onboarding_step, stepNumber, total)

        // Question text
        binding.tvQuestion.text = resources.getStringArray(R.array.onboarding_questions)[currentStep]

        // Rebuild answer buttons dynamically
        binding.optionsContainer.removeAllViews()
        resources.getStringArray(question.optionsResId).forEachIndexed { index, optionText ->
            val btn = buildOptionButton(index, optionText, index == selectedOptions[currentStep])
            binding.optionsContainer.addView(btn)
        }

        // Next / Finish button label
        val isLastStep = currentStep == total - 1
        binding.btnNext.setText(if (isLastStep) R.string.action_start_learning else R.string.action_next)
        binding.btnNext.isEnabled = selectedOptions[currentStep] != NO_ANSWER

        // On last step, hide skip link (the "Mulai Belajar" button already advances)
        binding.tvSkip.visibility = if (isLastStep) View.INVISIBLE else View.VISIBLE
    }

    private fun buildOptionButton(index: Int, label: String, isSelected: Boolean): MaterialButton {
        val context = requireContext()
        val btn = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            strokeWidth = resources.getDimensionPixelSize(R.dimen.option_stroke_width)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = resources.getDimensionPixelSize(R.dimen.spacing_small) }
            layoutParams = params
            setPadding(
                resources.getDimensionPixelSize(R.dimen.spacing_medium),
                resources.getDimensionPixelSize(R.dimen.spacing_small),
                resources.getDimensionPixelSize(R.dimen.spacing_medium),
                resources.getDimensionPixelSize(R.dimen.spacing_small)
            )
            cornerRadius = resources.getDimensionPixelSize(R.dimen.card_corner_radius_medium)
            if (isSelected) {
                setBackgroundColor(ContextCompat.getColor(context, R.color.primary))
                setTextColor(ContextCompat.getColor(context, R.color.white))
                strokeColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.primary)
                )
            } else {
                setBackgroundColor(ContextCompat.getColor(context, R.color.card_surface))
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                strokeColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.divider)
                )
            }
        }
        btn.setOnClickListener {
            selectedOptions[currentStep] = index
            renderStep()
        }
        return btn
    }

    // ---------------------------------------------------------------------------
    // Navigation
    // ---------------------------------------------------------------------------

    private fun onNextClicked() {
        if (currentStep < questions.size - 1) {
            currentStep++
            renderStep()
        } else {
            finishOnboarding()
        }
    }

    private fun finishOnboarding() {
        val answers = questions.mapIndexed { i, q -> q.storedAnswers.getOrElse(selectedOptions[i]) { "" } }
        val bonusPoints = questions.mapIndexed { i, q -> q.points.getOrElse(selectedOptions[i]) { 0 } }.sum()

        // Award the bonus once, even if a second tap arrives while the screen is closing
        if (!sessionManager.hasCompletedOnboarding()) {
            sessionManager.setOnboardingCompleted(answers.joinToString("|"))
            viewModel.submitOnboarding(answers, bonusPoints)
            if (bonusPoints > 0) {
                Toast.makeText(requireContext(), getString(R.string.onboarding_bonus, bonusPoints), Toast.LENGTH_SHORT).show()
            }
        }
        findNavController().navigateSafely(R.id.action_onboarding_to_home)
    }

    companion object {
        private const val NO_ANSWER = -1
        private const val STATE_STEP = "onboarding_step"
        private const val STATE_ANSWERS = "onboarding_answers"
    }
}
