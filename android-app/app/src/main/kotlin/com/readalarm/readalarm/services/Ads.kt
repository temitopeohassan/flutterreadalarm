package com.readalarm.readalarm.services

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.readalarm.readalarm.BuildConfig
import java.time.LocalDate

/**
 * Ads for free users: a banner on the main screens and an interstitial
 * now and then after a session, never on the alarm screens. Google's
 * consent form (UMP) is shown first where the law requires it. Ad units
 * are Google's test units unless the build passes real ones.
 */
object Ads {
    private const val MIN_GAP_MS = 10 * 60_000L
    private const val DAILY_CAP = 3

    var ready by mutableStateOf(false)
        private set
    private var starting = false
    private var interstitial: InterstitialAd? = null
    private var lastShown = 0L
    private var shownToday = 0
    private var day = LocalDate.now()

    /** Gathers consent, then starts the SDK. Call after onboarding, free users only. */
    fun start(activity: Activity) {
        if (starting) return
        starting = true
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    if (error != null) Log.w("ReadAlarm", "Consent form: ${error.message}")
                    begin(activity, consent)
                }
            },
            { error ->
                // Offline: ads may still be allowed from an earlier answer.
                Log.w("ReadAlarm", "Consent update failed: ${error.message}")
                begin(activity, consent)
            },
        )
    }

    private fun begin(activity: Activity, consent: ConsentInformation) {
        if (!consent.canRequestAds() || ready) return
        try {
            MobileAds.initialize(activity.applicationContext) {
                ready = true
                loadInterstitial(activity.applicationContext)
            }
        } catch (e: Exception) {
            Log.w("ReadAlarm", "Starting ads failed", e)
        }
    }

    private fun loadInterstitial(context: Context) {
        InterstitialAd.load(
            context, BuildConfig.ADMOB_INTERSTITIAL, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w("ReadAlarm", "Interstitial failed to load: ${error.message}")
                }
            },
        )
    }

    /** Shows an interstitial if one is loaded and the caps allow. */
    fun maybeShowInterstitial(activity: Activity, isPremium: Boolean): Boolean {
        val ad = interstitial
        val now = System.currentTimeMillis()
        if (LocalDate.now() != day) {
            day = LocalDate.now()
            shownToday = 0
        }
        if (isPremium || ad == null || shownToday >= DAILY_CAP || now - lastShown < MIN_GAP_MS) return false
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = loadInterstitial(activity.applicationContext)
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) =
                loadInterstitial(activity.applicationContext)
        }
        ad.show(activity)
        lastShown = now
        shownToday++
        return true
    }

    fun privacyOptionsRequired(context: Context): Boolean = try {
        UserMessagingPlatform.getConsentInformation(context).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    } catch (e: Exception) {
        false
    }

    fun showPrivacyOptions(activity: Activity) =
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { e -> if (e != null) Log.w("ReadAlarm", e.message) }
}

/** An anchored adaptive banner, full width; takes no space until loaded. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    if (!Ads.ready) return
    val width = LocalConfiguration.current.screenWidthDp
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width))
                adUnitId = BuildConfig.ADMOB_BANNER
                adListener = object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w("ReadAlarm", "Banner failed to load: ${error.message}")
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() },
    )
}
