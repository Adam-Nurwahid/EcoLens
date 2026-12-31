package com.kilas.ecolens.ui.scan

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.kilas.ecolens.R
import com.kilas.ecolens.databinding.FragmentScanBinding
import com.kilas.ecolens.ui.ViewModelFactory
import java.io.File

class ScanFragment : Fragment() {

    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ScanViewModel by viewModels {
        ViewModelFactory(requireContext())
    }

    // Ambil gambar dari galeri
    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { viewModel.processImage(it) }
        }

    // Ambil foto ukuran penuh dari kamera. The file name is fixed, so the photo is still found
    // if Android closes this app while the camera is open (common on low-memory phones).
    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { saved: Boolean ->
            if (saved) viewModel.processImage(cameraPhotoUri())
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnGallery.setOnClickListener {
            launchOrExplain(R.string.error_no_gallery) { pickImageLauncher.launch("image/*") }
        }

        binding.btnCamera.setOnClickListener {
            launchOrExplain(R.string.error_no_camera) { takePictureLauncher.launch(cameraPhotoUri()) }
        }

        observeViewModel()
    }

    private fun cameraPhotoUri(): Uri {
        val context = requireContext()
        val directory = File(context.cacheDir, "camera").apply { mkdirs() }
        return FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", File(directory, "scan.jpg")
        )
    }

    /** Some devices (tablets, Chromebooks) have no camera or gallery app. */
    private fun launchOrExplain(messageResId: Int, launch: () -> Unit) {
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), messageResId, Toast.LENGTH_LONG).show()
        }
    }

    private fun observeViewModel() {
        viewModel.isClassifying.observe(viewLifecycleOwner) { isBusy ->
            binding.progressBarScan.visibility = if (isBusy) View.VISIBLE else View.GONE
            binding.btnCamera.isEnabled = !isBusy
            binding.btnGallery.isEnabled = !isBusy
        }

        viewModel.preview.observe(viewLifecycleOwner) { bitmap ->
            binding.imgPreview.setImageBitmap(bitmap)
            binding.layoutPlaceholder.visibility = if (bitmap == null) View.VISIBLE else View.GONE
        }

        viewModel.errorMessage.observe(viewLifecycleOwner) { messageResId ->
            messageResId?.let {
                Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
                viewModel.clearError()
            }
        }

        viewModel.scanResultState.observe(viewLifecycleOwner) { state ->
            // After a rotation the sheet is restored by the system; do not stack a second one
            if (state != null && childFragmentManager.findFragmentByTag(RESULT_SHEET_TAG) == null) {
                ScanResultBottomSheet().show(childFragmentManager, RESULT_SHEET_TAG)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val RESULT_SHEET_TAG = "ScanResultBottomSheet"
    }
}
