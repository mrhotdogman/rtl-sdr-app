package se.rakel.monitor

import android.content.Context
import android.content.Intent

/** Genvägar till systemets inställningssidor. (android.provider.Settings anges fullt ut – vår egen klass heter också Settings.) */
object SystemSettings {

    private fun launch(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }

    fun notifications(ctx: Context) {
        launch(
            ctx,
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        )
    }

    /** Android 16: "Live-notiser" (visas i Samsung Now Bar). Faller tillbaka på vanliga notisinställningar. */
    fun liveNotifications(ctx: Context) {
        val ok = launch(
            ctx,
            Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
        )
        if (!ok) notifications(ctx)
    }

    /** Listan över batterioptimering – välj appen och "Obegränsad"/"Optimera inte". */
    fun battery(ctx: Context) {
        val ok = launch(ctx, Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        if (!ok) launch(
            ctx,
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(android.net.Uri.parse("package:${ctx.packageName}")),
        )
    }
}
