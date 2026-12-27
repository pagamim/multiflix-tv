package com.application.multiflix.update

import com.application.multiflix.i18n.l
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.application.multiflix.MultiFlixApp

/**
 * Receives the result of the PackageInstaller session started by [AppUpdater]. On
 * STATUS_PENDING_USER_ACTION it opens the system install confirmation screen.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val updater = (context.applicationContext as? MultiFlixApp)?.container?.appUpdater
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = readConfirmIntent(intent)
            if (confirm == null) {
                updater?.onInstallResult(PackageInstaller.STATUS_FAILURE, l("Confirmação de instalação indisponível.", "Install confirmation unavailable."))
                return
            }
            val pkg = confirm.component?.packageName.orEmpty()
            val trusted = pkg.isEmpty() ||
                pkg.contains("packageinstaller") ||
                pkg.contains("permissioncontroller") ||
                pkg.contains("package_installer")
            if (!trusted) {
                Log.w(TAG, "unexpected installer package: $pkg")
                updater?.onInstallResult(PackageInstaller.STATUS_FAILURE, l("Aplicativo de instalação inesperado.", "Unexpected installer app."))
                return
            }
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(confirm) }
                .onFailure { updater?.onInstallResult(PackageInstaller.STATUS_FAILURE, it.message) }
            return
        }
        Log.i(TAG, "install status=$status message=$message")
        updater?.onInstallResult(status, message)
    }

    private fun readConfirmIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    companion object {
        private const val TAG = "UpdateInstall"
        const val ACTION_INSTALL_STATUS = "com.application.multiflix.action.INSTALL_STATUS"
    }
}
