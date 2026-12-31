package com.kilas.ecolens.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.kilas.ecolens.AppContainer
import com.kilas.ecolens.R
import com.kilas.ecolens.data.auth.GoogleAccountResult
import com.kilas.ecolens.data.repository.AuthResult
import com.kilas.ecolens.databinding.FragmentLoginBinding
import com.kilas.ecolens.ui.ViewModelFactory
import com.kilas.ecolens.util.navigateSafely
import kotlinx.coroutines.launch

/** Login screen: Google, or email and password. */
class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private val viewModel: LoginViewModel by viewModels {
        ViewModelFactory(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnLogin.setOnClickListener {
            viewModel.signInWithEmail(
                binding.etEmail.text.toString(), binding.etPassword.text.toString()
            )
        }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE && binding.btnLogin.isEnabled) {
                binding.btnLogin.performClick()
            }
            false
        }
        binding.btnGoogle.setOnClickListener { signInWithGoogle() }
        binding.btnForgotPassword.setOnClickListener {
            viewModel.sendPasswordReset(binding.etEmail.text.toString())
        }
        binding.tvToRegister.setOnClickListener {
            findNavController().navigateSafely(R.id.action_login_to_register)
        }

        observeViewModel()
    }

    private fun signInWithGoogle() {
        binding.btnGoogle.isEnabled = false // One account sheet at a time
        val googleAuthClient = AppContainer.get(requireContext()).googleAuthClient
        viewLifecycleOwner.lifecycleScope.launch {
            val result = googleAuthClient.chooseAccount(requireActivity())
            binding.btnGoogle.isEnabled = true
            when (result) {
                is GoogleAccountResult.Success -> viewModel.signInWithGoogle(result.idToken, result.name)
                GoogleAccountResult.Unavailable -> viewModel.showMessage(R.string.error_google_unavailable)
                GoogleAccountResult.Cancelled -> Unit
            }
        }
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
            binding.btnLogin.isEnabled = !isLoading
            binding.btnGoogle.isEnabled = !isLoading
            binding.btnForgotPassword.isEnabled = !isLoading
            binding.tvToRegister.isEnabled = !isLoading
        }

        viewModel.message.observe(viewLifecycleOwner) { messageResId ->
            messageResId?.let {
                Toast.makeText(requireContext(), it, Toast.LENGTH_LONG).show()
                viewModel.clearMessage()
            }
        }

        viewModel.loginState.observe(viewLifecycleOwner) { result ->
            when (result) {
                is AuthResult.Success -> {
                    viewModel.resetState()
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.welcome_user, result.displayName),
                        Toast.LENGTH_SHORT
                    ).show()
                    findNavController().navigateSafely(
                        if (result.needsOnboarding) R.id.action_login_to_onboarding
                        else R.id.action_login_to_home
                    )
                }
                is AuthResult.Error -> {
                    viewModel.resetState()
                    Toast.makeText(requireContext(), result.messageResId, Toast.LENGTH_LONG).show()
                }
                null -> Unit
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
