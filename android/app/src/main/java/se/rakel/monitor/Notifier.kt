package se.rakel.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat

/** "●●○○" – de fyra pluppar som text. */
fun dots(level: Int): String {
    val l = level.coerceIn(0, 4)
    return "●".repeat(l) + "○".repeat(4 - l)
}

/** Varningstext för nuvarande läge (används av både appen och notisen). */
fun bannerFor(lang: String, st: RakelState): String = when {
    !st.running -> I18n.t(lang, "banner_stopped")
    st.level == 0 ->
        if (st.connected || st.testMode) I18n.t(lang, "banner_none")
        else I18n.engineMessage(lang, st.message)
    else -> I18n.t(lang, "banner_l${st.level}")
}

object Notifier {
    const val CH_LIVE = "live_v1"
    const val ID_LIVE = 1001
    const val ID_ALERT = 1002

    fun alertChannel(level: Int) = "alert_l${level}_v1"

    private val levelColors = intArrayOf(
        0xFF8A97A6.toInt(), 0xFFFFD54F.toInt(), 0xFFFFA726.toInt(), 0xFFFF7043.toInt(), 0xFFE53935.toInt(),
    )
    private val alertSounds = intArrayOf(R.raw.alert_l1, R.raw.alert_l2, R.raw.alert_l3, R.raw.alert_l4)
    private val vibrations = arrayOf(
        longArrayOf(0, 120),
        longArrayOf(0, 150, 100, 150),
        longArrayOf(0, 200, 80, 200, 80, 200),
        longArrayOf(0, 400, 100, 400, 100, 400),
    )

    /** Tyst kanal för den pågående notisen + en kanal per varningsnivå med eget ljud. */
    fun createChannels(ctx: Context, lang: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)

        val live = NotificationChannel(
            CH_LIVE, I18n.t(lang, "notif_ch_live"), NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = I18n.t(lang, "notif_ch_live_desc")
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(live)

        for (level in 1..4) {
            val ch = NotificationChannel(
                alertChannel(level), I18n.t(lang, "notif_ch_alert", level),
                if (level == 1) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = I18n.t(lang, "notif_ch_alert_desc")
                val attrs = AudioAttributes.Builder()
                    .setUsage(if (level == 4) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                setSound(Uri.parse("android.resource://${ctx.packageName}/${alertSounds[level - 1]}"), attrs)
                enableVibration(true)
                vibrationPattern = vibrations[level - 1]
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun openAppIntent(ctx: Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun stopIntent(ctx: Context): PendingIntent =
        PendingIntent.getService(
            ctx, 1,
            Intent(ctx, MonitorService::class.java).setAction(MonitorService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun dbmText(lang: String, st: RakelState): String =
        if (st.sweeps > 0) "${I18n.num(lang, st.bestDbm.toDouble(), 1)} dBm" else "— dBm"

    /**
     * Den pågående notisen: statusfältsikon med 4 staplar, titel med pluppar + dBm.
     * Standardstil (BigTextStyle) utan egna vyer så att Android 16 "Live Updates" /
     * Samsung One UI 8 Now Bar kan lyfta den. Kortinfo i statusfältets chip = pluppar.
     */
    fun buildLive(ctx: Context, st: RakelState, lang: String): Notification {
        val level = if (st.running) st.level else 0
        val prefix = if (st.testMode) I18n.t(lang, "notif_test_prefix") + " · " else ""
        val title = "$prefix${dots(level)}  ${dbmText(lang, st)}"
        val banner = bannerFor(lang, st)
        val detail = buildString {
            append(banner)
            if (st.sweeps > 0) {
                append('\n')
                append(I18n.t(lang, "snr_line",
                    I18n.num(lang, st.bestFreqMHz, 4), I18n.num(lang, st.snrDb.toDouble(), 0)))
                val trend = when (st.trend) {
                    1 -> I18n.t(lang, "trend_closer")
                    -1 -> I18n.t(lang, "trend_away")
                    else -> ""
                }
                if (level > 0 && trend.isNotEmpty()) append("  ·  $trend")
            }
        }

        val b = NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(R.drawable.ic_stat_level, level)
            .setContentTitle(title)
            .setContentText(banner)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setColor(levelColors[level])
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(ctx))
            .addAction(0, I18n.t(lang, "notif_stop"), stopIntent(ctx))

        // Android 16 Live Updates (visas i Samsung One UI 8 Now Bar). Ignoreras på äldre versioner.
        // Extras sätts som reserv; på Android 16+ anropas även plattformens egna metoder.
        b.extras.putBoolean("android.requestPromotedOngoing", true)
        b.extras.putString("android.shortCriticalText", dots(level))
        val base = b.build()
        return promote(ctx, base, dots(level))
    }

    /**
     * Anropar Android 16:s officiella setRequestPromotedOngoing/setShortCriticalText via reflektion
     * (så att bygget inte kräver compileSdk 36). Misslyckas anropet returneras notisen oförändrad.
     */
    private fun promote(ctx: Context, n: Notification, chip: String): Notification {
        if (Build.VERSION.SDK_INT < 36) return n
        return try {
            val pb = Notification.Builder.recoverBuilder(ctx, n)
            val cls = Notification.Builder::class.java
            cls.getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType).invoke(pb, true)
            cls.getMethod("setShortCriticalText", String::class.java).invoke(pb, chip)
            pb.build()
        } catch (_: Throwable) {
            n
        }
    }

    /** Varningsnotis som ger ljud/vibration (kanalen avgör ljudet). Ersätter föregående. */
    fun buildAlert(ctx: Context, level: Int, st: RakelState, lang: String): Notification {
        val l = level.coerceIn(1, 4)
        val prefix = if (st.testMode) I18n.t(lang, "notif_test_prefix") + " · " else ""
        val title = "$prefix${dots(l)}  ${dbmText(lang, st)}"
        val text = I18n.t(lang, "banner_l$l")
        return NotificationCompat.Builder(ctx, alertChannel(l))
            .setSmallIcon(R.drawable.ic_stat_level, l)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(levelColors[l])
            .setCategory(if (l == 4) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (l == 1) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(6000)
            .setContentIntent(openAppIntent(ctx))
            .build()
    }
}
