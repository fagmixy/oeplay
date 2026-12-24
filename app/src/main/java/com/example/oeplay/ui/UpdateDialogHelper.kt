package com.example.oeplay.ui

import android.app.Dialog
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.databinding.DialogUpdateBinding
import com.example.oeplay.OEPlayApp
import com.example.oeplay.data.UpdateRelease
import kotlinx.coroutines.launch

/**
 * Displays a non-intrusive glassmorphic update dialog with live APK download progress
 * and system installer launch via FileProvider.
 */
object UpdateDialogHelper {

    fun show(activity: AppCompatActivity, release: UpdateRelease) {
        if (activity.isFinishing || activity.isDestroyed) return

        val app = OEPlayApp.from(activity)
        val dialog = Dialog(activity, R.style.OEPlayGlassDialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val binding = DialogUpdateBinding.inflate(LayoutInflater.from(activity))
        dialog.setContentView(binding.root)
        dialog.setCancelable(true)

        binding.tvUpdateTitle.text = activity.getString(R.string.update_title, release.tagName)
        binding.tvUpdateNotes.text = release.releaseNotes.ifBlank {
            activity.getString(R.string.update_default_notes)
        }

        binding.btnUpdateLater.setOnClickListener { dialog.dismiss() }
        binding.btnUpdateInstall.setOnClickListener {
            if (!app.updateChecker.canRequestPackageInstalls()) {
                Toast.makeText(
                    activity,
                    R.string.update_permission_needed,
                    Toast.LENGTH_LONG
                ).show()
                activity.startActivity(app.updateChecker.buildInstallSettingsIntent())
                return@setOnClickListener
            }

            if (release.apkDownloadUrl.isBlank()) {
                Toast.makeText(
                    activity,
                    activity.getString(R.string.update_failed, "No APK found"),
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            binding.btnUpdateInstall.isEnabled = false
            binding.progressUpdate.visibility = View.VISIBLE
            binding.tvUpdateProgress.visibility = View.VISIBLE
            binding.tvUpdateProgress.text = activity.getString(R.string.update_downloading, 0)

            activity.lifecycleScope.launch {
                val result = app.updateChecker.downloadApk(release.apkDownloadUrl) { pct ->
                    binding.progressUpdate.progress = pct
                    binding.tvUpdateProgress.text =
                        activity.getString(R.string.update_downloading, pct)
                }
                result.onSuccess { apkFile ->
                    dialog.dismiss()
                    app.updateChecker.launchApkInstaller(apkFile)
                }.onFailure { err ->
                    binding.btnUpdateInstall.isEnabled = true
                    binding.tvUpdateProgress.text =
                        activity.getString(R.string.update_failed, err.message ?: "Error")
                }
            }
        }

        dialog.show()
        binding.btnUpdateInstall.requestFocus()
    }
}
