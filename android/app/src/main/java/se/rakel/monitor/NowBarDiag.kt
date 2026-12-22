package se.rakel.monitor

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Visar varför Now Bar / Live Updates inte tar emot notisen. Fälten som kräver Android 16
 * läses via reflektion så att appen även kompilerar mot äldre SDK.
 */
object NowBarDiag {

    private fun callBool(target: Any, name: String): Boolean? = try {
        target.javaClass.getMethod(name).invoke(target) as? Boolean
    } catch (_: Throwable) {
        null
    }

    fun report(ctx: Context): String {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val sb = StringBuilder()
        sb.appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Notifications enabled: ${nm.areNotificationsEnabled()}")
        sb.appendLine("Live notifications allowed for app: ${callBool(nm, "canPostPromotedNotifications") ?: "n/a (needs Android 16)"}")

        val active = try {
            nm.activeNotifications.firstOrNull { it.id == Notifier.ID_LIVE }
        } catch (_: Throwable) {
            null
        }
        if (active == null) {
            sb.appendLine("Ongoing notification: not active (start monitoring first)")
        } else {
            val n = active.notification
            val flag = try {
                Notification::class.java.getField("FLAG_PROMOTED_ONGOING").getInt(null)
            } catch (_: Throwable) {
                null
            }
            sb.appendLine("Ongoing notification: active")
            sb.appendLine("Promotion requested: ${n.extras.getBoolean("android.requestPromotedOngoing")}")
            sb.appendLine("Promotable: ${callBool(n, "hasPromotableCharacteristics") ?: "n/a"}")
            sb.appendLine("Promoted by system: ${if (flag != null) (n.flags and flag) != 0 else "n/a"}")
            sb.appendLine("Channel importance: ${nm.getNotificationChannel(n.channelId)?.importance ?: "?"}")
        }
        return sb.toString().trim()
    }
}
