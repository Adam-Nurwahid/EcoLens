package com.kilas.ecolens.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.kilas.ecolens.AppContainer
import com.kilas.ecolens.R
import com.kilas.ecolens.data.auth.GoogleAccountResult
import com.kilas.ecolens.data.repository.AuthResult
import com.kilas.ecolens.databinding.FragmentRegisterBinding
import com.kilas.ecolens.ui.ViewModelFactory
import com.kilas.ecolens.util.navigateSafely
import kotlinx.coroutines.launch

class RegisterFragment : Fragment() {

    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RegisterViewModel by viewModels {
        ViewModelFactory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegisterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnRegister.setOnClickListener {
            viewModel.register(
                binding.etFullName.text.toString(),
                binding.etEmail.text.toString(),
                binding.etPassword.text.toString()
            )
        }

        binding.btnGoogle.setOnClickListener { signInWithGoogle() }

        binding.tvToLogin.setOnClickListener {
            findNavController().navigateUp()
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
            binding.btnRegister.isEnabled = !isLoading
            binding.btnGoogle.isEnabled = !isLoading
        }

        viewModel.registerState.observe(viewLifecycleOwner) { result ->
            result?.let {
                when (it) {
                    is AuthResult.Success -> {
                        // With Google, the account may already exist
                        val message = if (it.needsOnboarding) R.string.account_created else R.string.welcome_user
                        Toast.makeText(requireContext(), getString(message, it.displayName), Toast.LENGTH_SHORT).show()
                        viewModel.resetState()
                        findNavController().navigateSafely(
                            if (it.needsOnboarding) R.id.action_register_to_onboarding
                            else R.id.action_register_to_home
                        )
                    }
                    is AuthResult.Error -> {
                        Toast.makeText(requireContext(), it.messageResId, Toast.LENGTH_LONG).show()
                        viewModel.resetState()
                    }
                }
            }
        }
    }

    private fun signInWithGoogle() {
        binding.btnGoogle.isEnabled = false // One account sheet at a time
        val googleAuthClient = AppContainer.get(requireContext()).googleAuthClient
        viewLifecycleOwner.lifecycleScope.launch {
            val result = googleAuthClient.chooseAccount(requireActivity())
            binding.btnGoogle.isEnabled = true
            when (result) {
                is GoogleAccountResult.Success -> viewModel.signInWithGoogle(result.idToken, result.name)
                GoogleAccountResult.Unavailable ->
                    Toast.makeText(requireContext(), R.string.error_google_unavailable, Toast.LENGTH_LONG).show()
                GoogleAccountResult.Cancelled -> Unit
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
