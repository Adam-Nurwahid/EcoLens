package com.kilas.ecolens.ui.scan

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import com.kilas.ecolens.R
import com.kilas.ecolens.TFLiteClassifier
import com.kilas.ecolens.data.model.WasteCategory
import com.kilas.ecolens.databinding.BottomSheetScanResultBinding
import com.kilas.ecolens.ui.ViewModelFactory
import com.kilas.ecolens.util.formatPercent
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

class ScanResultBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetScanResultBinding? = null
    private val binding get() = _binding!!

    // Share the ScanViewModel of the parent ScanFragment. The result is read from there, so it
    // survives rotation; fields set on this fragment would be lost when it is recreated.
    private val scanViewModel: ScanViewModel by viewModels(
        ownerProducer = { requireParentFragment() },
        factoryProducer = { ViewModelFactory(requireContext()) }
    )

    // ---------------------------------------------------------------------------
    // Force expanded state so the button is always visible
    // ---------------------------------------------------------------------------

    override fun onStart() {
        super.onStart()
        val dialog = dialog as? BottomSheetDialog ?: return
        val bottomSheet = dialog.findViewById<View>(
            com.google.android.material.R.id.design_bottom_sheet
        ) ?: return
        val behavior = BottomSheetBehavior.from(bottomSheet)
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        behavior.skipCollapsed = true
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetScanResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val state = scanViewModel.scanResultState.value
        if (state == null) {
            // The app was restarted by the system and the photo is gone
            dismiss()
            return
        }
        val category = state.wasteCategory

        binding.imgResultThumbnail.setImageBitmap(state.bitmap)
        binding.tvResultLabel.setText(category.nameResId)
        binding.tvResultLabel.setTextColor(ContextCompat.getColor(requireContext(), category.colorResId))
        binding.cardResultCategory.setCardBackgroundColor(ContextCompat.getColor(requireContext(), category.lightBgResId))

        binding.tvConfidence.text = getString(
            R.string.confidence_value, requireContext().formatPercent(state.result.confidence, 1)
        )
        binding.tvDisposalTip.setText(category.disposalTipResId)

        // Sort class probabilities descending before display
        val probsDetail = TFLiteClassifier.CLASS_NAMES
            .zip(state.result.allProbabilities.toList())
            .sortedByDescending { it.second }
            .joinToString(" • ") { (label, probability) ->
                getString(
                    R.string.label_value,
                    getString(WasteCategory.fromLabel(label).shortNameResId),
                    requireContext().formatPercent(probability * 100f, 1)
                )
            }
        binding.tvProbabilitiesDetail.text = getString(R.string.probabilities_detail, probsDetail)

        binding.btnScanAgain.setOnClickListener {
            scanViewModel.resetResult()
            scanViewModel.clearPreview()
            dismiss()
        }

        // Feedback button
        binding.btnReportFeedback.setOnClickListener {
            showFeedbackDialog(state.result.label)
        }
    }

    /** Swiped away or closed with Back: forget the result so it does not pop up again. */
    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        scanViewModel.resetResult()
    }

    // ---------------------------------------------------------------------------
    // Feedback dialog
    // ---------------------------------------------------------------------------

    private fun showFeedbackDialog(predictedLabel: String) {
        val context = requireContext()

        // Build a compact inline layout programmatically to keep the dialog self-contained.
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }

        val tvTitle = TextView(context).apply {
            setText(R.string.feedback_choose_category)
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        }
        container.addView(tvTitle)

        val radioGroup = RadioGroup(context).apply {
            orientation = RadioGroup.VERTICAL
            val topMargin = (8 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = topMargin }
        }

        val categories = listOf(WasteCategory.ORGANIK, WasteCategory.ANORGANIK, WasteCategory.B3)
        val radioButtons = categories.map { category ->
            RadioButton(context).apply {
                setText(category.nameResId)
                textSize = 14f
            }
        }
        radioButtons.forEach { radioGroup.addView(it) }
        container.addView(radioGroup)

        val etNote = EditText(context).apply {
            setHint(R.string.feedback_note_hint)
            textSize = 13f
            val topMargin = (12 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = topMargin }
        }
        container.addView(etNote)

        AlertDialog.Builder(context)
            .setTitle(R.string.feedback_title)
            .setView(ScrollView(context).apply { addView(container) })
            .setPositiveButton(R.string.action_send) { dialog, _ ->
                val selectedIndex = radioButtons.indexOfFirst { it.isChecked }
                val selectedCategoryId = categories.getOrNull(selectedIndex)?.id
                val note = etNote.text.toString().trim().ifEmpty { null }

                scanViewModel.saveFeedback(
                    predictedCategory = predictedLabel,
                    correctCategory = selectedCategoryId,
                    note = note,
                    imageUri = null   // bitmap URI not available in this scope
                )

                dialog.dismiss()
                Toast.makeText(context, R.string.feedback_thanks, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
