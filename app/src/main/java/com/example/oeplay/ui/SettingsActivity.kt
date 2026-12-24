package com.example.oeplay.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.databinding.ActivitySettingsBinding
import com.example.oeplay.OEPlayApp
import kotlinx.coroutines.launch

/**
 * Settings screen:
 * - Multi-language AR (RTL), FR (LTR), EN (LTR) switcher
 * - Manual Refresh of hidden GitHub server JSON & Xtream catalog
 * - MPEG-TS preference toggle for Live TV
 * - GitHub Releases auto-update check toggle & manual check
 * - Editable placeholder GitHub Raw Config URL & Releases repo slug
 * - Sign Out
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var app: OEPlayApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = OEPlayApp.from(this)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        bindValues()
        bindListeners()
    }

    private fun bindValues() {
        val session = app.xtreamApiClient.currentSession ?: app.xtreamApiClient.restoreSavedSession()
        val acctName = if (app.prefs.isDemoMode) "Demo Mode" else session?.username ?: "-"
        val expiry = session?.expiryFormatted ?: app.prefs.accountExpiry.ifBlank { "-" }

        binding.tvVersionBadge.text = getString(R.string.settings_version_label, BuildConfig.VERSION_NAME)
        binding.tvAccountStatus.text = getString(R.string.settings_account_status, acctName, expiry)
        binding.tvServersPoolCount.text =
            getString(R.string.settings_servers_loaded, app.configRepository.getServerCount())

        val lang = app.prefs.languageCode
        binding.btnSetLangAr.isSelected = lang == "ar"
        binding.btnSetLangFr.isSelected = lang == "fr"
        binding.btnSetLangEn.isSelected = lang == "en"

        binding.switchPreferTs.isChecked = app.prefs.preferMpegTs
        binding.switchAutoUpdate.isChecked = app.prefs.autoCheckUpdates
        binding.etConfigUrl.setText(app.prefs.remoteConfigUrl)
        binding.etReleasesRepo.setText(app.prefs.githubReleasesRepo)
    }

    private fun bindListeners() {
        listOf(
            binding.btnSettingsBack, binding.btnSetLangAr, binding.btnSetLangFr,
            binding.btnSetLangEn, binding.btnSettingsRefresh, binding.btnCheckUpdate,
            binding.btnSaveEndpoints, binding.btnSignOut
        ).forEach { it.applyTvFocusScale(1.03f) }

        binding.btnSettingsBack.setOnClickListener { finish() }

        val switchLang: (String) -> Unit = { code ->
            if (app.prefs.languageCode != code) {
                app.prefs.languageCode = code
                app.applySavedLocale(code)
            }
        }
        binding.btnSetLangAr.setOnClickListener { switchLang("ar") }
        binding.btnSetLangFr.setOnClickListener { switchLang("fr") }
        binding.btnSetLangEn.setOnClickListener { switchLang("en") }

        binding.switchPreferTs.setOnCheckedChangeListener { _, isChecked ->
            app.prefs.preferMpegTs = isChecked
        }
        binding.switchAutoUpdate.setOnCheckedChangeListener { _, isChecked ->
            app.prefs.autoCheckUpdates = isChecked
        }

        binding.btnSettingsRefresh.setOnClickListener {
            lifecycleScope.launch {
                val servers = app.configRepository.refreshServers()
                binding.tvServersPoolCount.text =
                    getString(R.string.settings_servers_loaded, servers.size)
                app.xtreamApiClient.syncCatalog()
                Toast.makeText(this@SettingsActivity, R.string.live_synced, Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnCheckUpdate.setOnClickListener {
            lifecycleScope.launch {
                val release = app.updateChecker.checkLatestRelease(force = true)
                if (release != null) {
                    UpdateDialogHelper.show(this@SettingsActivity, release)
                } else {
                    Toast.makeText(
                        this@SettingsActivity,
                        getString(R.string.settings_up_to_date, BuildConfig.VERSION_NAME),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        binding.btnSaveEndpoints.setOnClickListener {
            app.prefs.remoteConfigUrl = binding.etConfigUrl.text?.toString().orEmpty()
            app.prefs.githubReleasesRepo = binding.etReleasesRepo.text?.toString().orEmpty()
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
        }

        binding.btnSignOut.setOnClickListener {
            app.xtreamApiClient.logout()
            val intent = Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_FORCE_LOGIN, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
            finish()
        }
    }
}
