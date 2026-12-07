package com.mechanicel.tomsdarts.ui.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import com.mechanicel.tomsdarts.TomsDartsApp
import com.mechanicel.tomsdarts.online.AdBanner
import com.mechanicel.tomsdarts.online.AdPlacement

/**
 * Adaptives Banner am unteren Rand eines Online-Screens (ADR-0047). Fragt ueber
 * [com.mechanicel.tomsdarts.online.OnlineAds] Login + Consent ab; erst danach wird
 * das SDK initialisiert und ein Banner geladen. Ohne Freigabe bleibt die Flaeche
 * leer (keine Hoehe). Nur fuer [AdPlacement]-Screens - nie im Offline-Kern.
 */
@Composable
fun OnlineAdBanner(placement: AdPlacement, modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    val activity = context.findActivity() ?: return
    val onlineAds = (context.applicationContext as? TomsDartsApp)?.container?.onlineAds ?: return
    var allowed by remember(placement) { mutableStateOf(false) }
    LaunchedEffect(placement) {
        allowed = onlineAds.prepareBanner(activity, placement)
    }
    if (!allowed) return
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        val widthDp = maxWidth.value.toInt()
        val banner: AdBanner = remember(widthDp) {
            onlineAds.createBanner(activity, widthDp)
        } ?: return@BoxWithConstraints
        DisposableEffect(banner) {
            onDispose { banner.destroy() }
        }
        key(banner) { AndroidView(factory = { banner.view }) }
    }
}

/** Sucht die Activity hinter einem (Compose-)Context; UMP-Formulare brauchen sie. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
