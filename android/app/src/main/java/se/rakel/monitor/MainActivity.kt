package se.rakel.monitor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private val vm: MonitorViewModel by viewModels()
    private var pendingTest = false

    // Notisbehörighet (Android 13+). Mätningen startar oavsett svar; utan tillstånd
    // saknas bara notisen och varningsljudet (vibration används då som reserv).
    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            vm.start(pendingTest)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            RakelTheme {
                MonitorScreen(
                    vm = vm,
                    onStart = ::requestStart,
                    onLaunchDriver = ::launchDriver,
                )
            }
        }
    }

    private fun requestStart(test: Boolean) {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingTest = test
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.start(test)
        }
    }

    /** Öppnar RTL-SDR-drivrutinsappen (som äger USB-donglen). Saknas den öppnas Play Store. */
    private fun launchDriver() {
        val pkg = "marto.rtl_tcp_andro"
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            startActivity(launch)
        } else {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
            } catch (_: Exception) {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                )
            }
        }
    }
}
