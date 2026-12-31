package com.kilas.ecolens.ui.quiz

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.kilas.ecolens.R
import com.kilas.ecolens.databinding.DialogQuizResultBinding
import com.kilas.ecolens.databinding.FragmentQuizPlayBinding
import com.kilas.ecolens.ui.ViewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
/**
 * Active quiz play screen.
 *
 * On creation, [QuizPlayViewModel.loadLevel] is called, which fetches the level from the
 * in-memory Firestore cache (or triggers a network fetch on the first visit). A spinner
 * is shown while loading. If the fetch fails, a kid-friendly error panel with a retry
 * button is shown. Once loaded, the quiz runs entirely in-memory with no additional
 * network calls until the quiz is submitted.
 */
class QuizPlayFragment : Fragment() {

    private var _binding: FragmentQuizPlayBinding? = null
    private val binding get() = _binding!!

    private val viewModel: QuizPlayViewModel by viewModels {
        ViewModelFactory(requireContext())
    }

    /** Stored as a field so the retry click listener can call loadLevel() without re-reading args. */
    private var levelId: Int = 1

    /** Coroutine job for the auto-advance delay — cancelled in onDestroyView(). */
    private var autoAdvanceJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentQuizPlayBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        levelId = arguments?.getInt("levelId", 1) ?: 1
        viewModel.loadLevel(levelId)

        setupOptionListeners()
        setupRetry()
        observeViewModel()
    }

    private fun setupOptionListeners() {
        val radioButtons = listOf(
            binding.rbOption0,
            binding.rbOption1,
            binding.rbOption2,
            binding.rbOption3
        )

        radioButtons.forEachIndexed { index, radioButton ->
            radioButton.setOnClickListener {
                viewModel.selectAnswer(index)
            }
        }

        // The submit button is only used to check an answer; advancing is now automatic.
        binding.btnSubmit.setOnClickListener {
            if (viewModel.isAnswerSubmitted.value == true) {
                // Manual tap still works as a skip if user doesn't want to wait.
                autoAdvanceJob?.cancel()
                viewModel.nextQuestion()
            } else {
                if (viewModel.selectedAnswerIndex.value == null) {
                    return@setOnClickListener
                }
                viewModel.submitAnswer()
            }
        }
    }

    private fun setupRetry() {
        binding.btnPlayRetry.setOnClickListener {
            viewModel.loadLevel(levelId)
        }
    }

    private fun observeViewModel() {
        // Loading state: show spinner, hide content and error panel
        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.progressBarQuizPlay.visibility = if (isLoading) View.VISIBLE else View.GONE
            if (isLoading) {
                binding.scrollContent.visibility = View.GONE
                binding.layoutPlayError.visibility = View.GONE
            }
        }

        // Error state: hide spinner + content, show error panel with message
        viewModel.errorMessage.observe(viewLifecycleOwner) { msg ->
            if (msg != null) {
                binding.layoutPlayError.visibility = View.VISIBLE
                binding.tvPlayErrorMessage.setText(msg)
                binding.scrollContent.visibility = View.GONE
                binding.progressBarQuizPlay.visibility = View.GONE
            } else {
                binding.layoutPlayError.visibility = View.GONE
            }
        }

        viewModel.isSaving.observe(viewLifecycleOwner) { isSaving ->
            if (isSaving) {
                binding.progressBarQuizPlay.visibility = View.VISIBLE
                binding.btnSubmit.isEnabled = false
            } else if (viewModel.isLoading.value != true) {
                binding.progressBarQuizPlay.visibility = View.GONE
            }
        }

        viewModel.questionProgress.observe(viewLifecycleOwner) { progress ->
            binding.tvProgress.text =
                getString(R.string.question_progress, progress.current, progress.total)
            binding.pbQuestionProgress.max = progress.total
            binding.pbQuestionProgress.progress = progress.current
        }

        viewModel.currentQuestion.observe(viewLifecycleOwner) { q ->
            // Show content scroll view once we have a question
            binding.scrollContent.visibility = View.VISIBLE

            binding.tvQuestionText.text = q.questionText
            binding.rgOptions.clearCheck()
            binding.cardExplanation.visibility = View.GONE
            binding.btnSubmit.setText(R.string.action_check_answer)

            val radioButtons = listOf(
                binding.rbOption0,
                binding.rbOption1,
                binding.rbOption2,
                binding.rbOption3
            )

            radioButtons.forEachIndexed { i, rb ->
                if (i < q.options.size) {
                    rb.visibility = View.VISIBLE
                    rb.text = q.options[i]
                    rb.isEnabled = true
                    rb.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                } else {
                    rb.visibility = View.GONE
                }
            }
        }

        viewModel.selectedAnswerIndex.observe(viewLifecycleOwner) { selectedIndex ->
            binding.btnSubmit.isEnabled = selectedIndex != null || viewModel.isAnswerSubmitted.value == true
            // Show the choice again after a rotation
            if (selectedIndex != null) {
                (binding.rgOptions.getChildAt(selectedIndex) as? RadioButton)?.isChecked = true
            }
        }

        viewModel.isAnswerSubmitted.observe(viewLifecycleOwner) { isSubmitted ->
            if (isSubmitted) {
                val q = viewModel.currentQuestion.value ?: return@observe
                val selected = viewModel.selectedAnswerIndex.value ?: return@observe
                val isCorrect = selected == q.correctAnswerIndex

                binding.cardExplanation.visibility = View.VISIBLE
                if (isCorrect) {
                    binding.tvAnswerStatus.text = getString(R.string.answer_correct, viewModel.pointsPerQuestion())
                    binding.tvAnswerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_dark))
                } else {
                    binding.tvAnswerStatus.setText(R.string.answer_wrong)
                    binding.tvAnswerStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.category_b3))
                }
                binding.tvExplanationText.text = q.explanation

                val radioButtons = listOf(binding.rbOption0, binding.rbOption1, binding.rbOption2, binding.rbOption3)
                radioButtons.forEachIndexed { idx, rb ->
                    rb.isEnabled = false
                    if (idx == q.correctAnswerIndex) {
                        rb.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary))
                    } else if (idx == selected) {
                        rb.setTextColor(ContextCompat.getColor(requireContext(), R.color.category_b3))
                    }
                }

                // Update button label but auto-advance after delay so user sees feedback.
                val isLastQuestion = viewModel.questionProgress.value?.let { it.current == it.total } == true
                binding.btnSubmit.setText(if (isLastQuestion) R.string.action_see_result else R.string.action_next_question)
                binding.btnSubmit.isEnabled = viewModel.isSaving.value != true

                // On small screens the explanation appears below the fold
                binding.scrollContent.post {
                    _binding?.let { it.scrollContent.smoothScrollTo(0, it.cardExplanation.bottom) }
                }

                // Cancel any previous pending advance, then schedule the new one.
                autoAdvanceJob?.cancel()
                autoAdvanceJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(readingTimeMillis(q.explanation))
                    viewModel.nextQuestion()
                }
            }
        }

        viewModel.quizCompletedState.observe(viewLifecycleOwner) { state ->
            state?.let {
                showResultDialog(it)
            }
        }
    }

    /** Longer explanations stay longer, so slower readers can finish them. */
    private fun readingTimeMillis(text: String): Long =
        (text.length * 60L).coerceIn(2_000L, 10_000L)

    private var resultDialog: AlertDialog? = null

    private fun showResultDialog(state: QuizCompletedState) {
        // Prevent duplicate dialogs
        resultDialog?.dismiss()

        val filledStars = "★".repeat(state.correctCount)
        val emptyStars = "☆".repeat((state.totalQuestions - state.correctCount).coerceAtLeast(0))

        val spannableStars = SpannableStringBuilder(filledStars + emptyStars).apply {
            if (filledStars.isNotEmpty()) {
                setSpan(
                    ForegroundColorSpan(Color.parseColor("#FFD700")),
                    0,
                    filledStars.length,
                    SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            if (emptyStars.isNotEmpty()) {
                setSpan(
                    ForegroundColorSpan(Color.parseColor("#B0B0B0")),
                    filledStars.length,
                    filledStars.length + emptyStars.length,
                    SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }

        val dialogBinding = DialogQuizResultBinding.inflate(LayoutInflater.from(requireContext()))

        dialogBinding.tvDialogStars.text = spannableStars
        dialogBinding.tvDialogScore.text = getString(R.string.final_score, state.score)
        dialogBinding.tvDialogMessage.text =
            getString(R.string.quiz_result_message, state.correctCount, state.totalQuestions)

        resultDialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .setCancelable(false)
            .create()

        resultDialog?.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.btnDialogClose.setOnClickListener {
            resultDialog?.dismiss()
            if (isAdded) {
                findNavController().navigateUp()
            }
        }

        resultDialog?.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        autoAdvanceJob?.cancel()
        autoAdvanceJob = null
        resultDialog?.dismiss()
        resultDialog = null
        _binding = null
    }

}
