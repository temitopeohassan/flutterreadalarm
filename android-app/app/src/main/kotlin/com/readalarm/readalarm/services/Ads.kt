package com.readalarm.readalarm.services

import android.app.Activity
import android.content.Context
import android.util.Log
import android.view.ViewGroup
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
 * Ads for free users: one banner under the tabs and, now and then, an
 * interstitial after a reading session. Never on the alarm, player or
 * paywall screens. Google's consent form (UMP) is shown first where the
 * law requires it. Ad units are Google's test units unless the build
 * passes real ones.
 *
 * Kept light for low-memory phones: one banner for the whole app, created
 * once and reused across tabs (AdMob refreshes it on its own schedule),
 * paused while ReadAlarm is in the background and released when Android
 * asks for memory; the interstitial loads only when a session ends.
 */
object Ads {
    private const val MIN_GAP_MS = 10 * 60_000L
    private const val DAILY_CAP = 3

    var ready by mutableStateOf(false)
        private set
    private var starting = false
    private var banner: AdView? = null
    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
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
            MobileAds.initialize(activity.applicationContext) { ready = true }
        } catch (e: Exception) {
            Log.w("ReadAlarm", "Starting ads failed", e)
        }
    }

    /** The app's one banner, created on first use and reused after. */
    internal fun bannerView(context: Context, widthDp: Int): AdView {
        banner?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.resume()
            return view
        }
        return AdView(context).apply {
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
            adUnitId = BuildConfig.ADMOB_BANNER
            adListener = object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w("ReadAlarm", "Banner failed to load: ${error.message}")
                }
            }
            loadAd(AdRequest.Builder().build())
            banner = this
        }
    }

    /** ReadAlarm went to the background: no ad refreshes meanwhile. */
    fun pause() = banner?.pause()

    fun resume() = banner?.resume()

    /** Frees the ads' memory (Android is short of it, or the screen closed). */
    fun release() {
        banner?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        banner = null
        interstitial = null
    }

    /** Loads an interstitial for the end of this session, if one may show. */
    fun prepareInterstitial(context: Context, isPremium: Boolean) {
        if (isPremium || !ready || interstitial != null || loadingInterstitial || !capsAllow()) return
        loadingInterstitial = true
        InterstitialAd.load(
            context.applicationContext, BuildConfig.ADMOB_INTERSTITIAL, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loadingInterstitial = false
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingInterstitial = false
                    Log.w("ReadAlarm", "Interstitial failed to load: ${error.message}")
                }
            },
        )
    }

    private fun capsAllow(): Boolean {
        if (LocalDate.now() != day) {
            day = LocalDate.now()
            shownToday = 0
        }
        return shownToday < DAILY_CAP && System.currentTimeMillis() - lastShown >= MIN_GAP_MS
    }

    /** Shows the interstitial if one loaded and the caps allow. */
    fun maybeShowInterstitial(activity: Activity, isPremium: Boolean): Boolean {
        val ad = interstitial
        if (isPremium || ad == null || !capsAllow()) return false
        interstitial = null
        ad.show(activity)
        lastShown = System.currentTimeMillis()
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

/** The app's banner, full width; takes no space until loaded. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    if (!Ads.ready) return
    val width = LocalConfiguration.current.screenWidthDp
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context -> Ads.bannerView(context, width) },
        // Kept for the next time the tabs show, just paused.
        onRelease = { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.pause()
        },
    )
}
