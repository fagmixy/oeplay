package com.example

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.databinding.ActivityMainBinding
import com.example.oeplay.OEPlayApp
import com.example.oeplay.ui.LiveTvActivity
import com.example.oeplay.ui.UpdateDialogHelper
import com.example.oeplay.ui.applyTvFocusScale
import kotlinx.coroutines.launch

/**
 * OEPlay Login & Launch Entry:
 * - Only asks for username and password (no host or port fields).
 * - Silently fetches remote GitHub Raw server JSON (2500ms, no-cache) on open.
 * - Checks GitHub Releases API latest on open and shows non-intrusive update dialog if newer.
 * - Offers built-in Demo Mode for instant testing without Xtream credentials.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var app: OEPlayApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = OEPlayApp.from(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLogin) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        setupLanguageButtons()
        setupLoginActions()

        // Silently warm remote GitHub Raw JSON server pool + check GitHub Releases latest
        lifecycleScope.launch {
            app.configRepository.refreshServers()
        }
        lifecycleScope.launch {
            val release = app.updateChecker.checkLatestRelease(force = false)
            if (release != null) {
                UpdateDialogHelper.show(this@MainActivity, release)
            }
        }

        // Prefill last username if saved (never exposes host/port)
        if (app.prefs.username.isNotBlank()) {
            binding.etUsername.setText(app.prefs.username)
        }

        // Auto-resume active session if credentials or demo mode already saved
        if (app.prefs.hasSavedCredentials() && !intent.getBooleanExtra(EXTRA_FORCE_LOGIN, false)) {
            app.xtreamApiClient.restoreSavedSession()
            openLiveTv()
            return
        }

        binding.btnSignIn.requestFocus()
    }

    private fun setupLanguageButtons() {
        val current = app.prefs.languageCode
        binding.btnLangAr.isSelected = current == "ar"
        binding.btnLangFr.isSelected = current == "fr"
        binding.btnLangEn.isSelected = current == "en"

        val clickListener: (String) -> Unit = { code ->
            if (app.prefs.languageCode != code) {
                app.prefs.languageCode = code
                app.applySavedLocale(code)
            }
        }

        binding.btnLangAr.applyTvFocusScale(1.06f)
        binding.btnLangFr.applyTvFocusScale(1.06f)
        binding.btnLangEn.applyTvFocusScale(1.06f)

        binding.btnLangAr.setOnClickListener { clickListener("ar") }
        binding.btnLangFr.setOnClickListener { clickListener("fr") }
        binding.btnLangEn.setOnClickListener { clickListener("en") }
    }

    private fun setupLoginActions() {
        binding.btnSignIn.applyTvFocusScale(1.03f)
        binding.btnDemoMode.applyTvFocusScale(1.03f)

        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                performLogin()
                true
            } else {
                false
            }
        }

        binding.btnSignIn.setOnClickListener { performLogin() }
        binding.btnDemoMode.setOnClickListener {
            app.xtreamApiClient.enterDemoMode()
            openLiveTv()
        }
    }

    private fun performLogin() {
        val user = binding.etUsername.text?.toString().orEmpty()
        val pass = binding.etPassword.text?.toString().orEmpty()
        if (user.isBlank() || pass.isBlank()) {
            showStatus(getString(R.string.error_empty_credentials), loading = false)
            return
        }

        binding.btnSignIn.isEnabled = false
        binding.btnDemoMode.isEnabled = false
        showStatus(getString(R.string.login_connecting), loading = true)

        lifecycleScope.launch {
            val result = app.xtreamApiClient.authenticateWithFailover(
                username = user,
                password = pass,
                onStatus = { msg -> runOnUiThread { showStatus(msg, loading = true) } }
            )

            binding.btnSignIn.isEnabled = true
            binding.btnDemoMode.isEnabled = true

            result.onSuccess {
                openLiveTv()
            }.onFailure { err ->
                showStatus(err.message ?: getString(R.string.error_login_failed), loading = false)
            }
        }
    }

    private fun showStatus(message: String, loading: Boolean) {
        binding.statusContainer.visibility = View.VISIBLE
        binding.progressLogin.visibility = if (loading) View.VISIBLE else View.GONE
        binding.tvLoginStatus.text = message
    }

    private fun openLiveTv() {
        startActivity(Intent(this, LiveTvActivity::class.java))
        finish()
    }

    companion object {
        const val EXTRA_FORCE_LOGIN = "extra_force_login"
    }
}
