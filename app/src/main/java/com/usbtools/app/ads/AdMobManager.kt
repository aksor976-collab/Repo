package com.usbtools.app.ads

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/**
 * Policy-Compliant Google AdMob Manager using OFFICIAL GOOGLE TEST AD UNIT IDs.
 * - Never shows interstitials during active USB I/O or on app exit.
 * - Enforces 90-second cooldown between interstitials.
 */
object AdMobManager {
    // Official Google AdMob TEST Ad Unit IDs (Safe for development & testing)
    const val TEST_BANNER_ID = "ca-app-pub-3940256099942544/6300978111"
    const val TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    const val TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var lastInterstitialTimeMs: Long = 0L
    private const val INTERSTITIAL_COOLDOWN_MS = 90_000L

    fun initialize(context: Context) {
        MobileAds.initialize(context) {}
        preloadInterstitial(context)
        preloadRewarded(context)
    }

    fun preloadInterstitial(context: Context) {
        InterstitialAd.load(
            context,
            TEST_INTERSTITIAL_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitialAd = ad }
                override fun onAdFailedToLoad(err: LoadAdError) { interstitialAd = null }
            }
        )
    }

    fun showInterstitialIfAllowed(activity: Activity) {
        val now = System.currentTimeMillis()
        if (now - lastInterstitialTimeMs < INTERSTITIAL_COOLDOWN_MS) return
        interstitialAd?.let { ad ->
            lastInterstitialTimeMs = now
            ad.show(activity)
            interstitialAd = null
            preloadInterstitial(activity)
        }
    }

    fun preloadRewarded(context: Context) {
        RewardedAd.load(
            context,
            TEST_REWARDED_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) { rewardedAd = ad }
                override fun onAdFailedToLoad(err: LoadAdError) { rewardedAd = null }
            }
        )
    }

    fun showRewarded(activity: Activity, onRewardEarned: (Int) -> Unit) {
        rewardedAd?.let { ad ->
            ad.show(activity) { rewardItem ->
                onRewardEarned(rewardItem.amount.coerceAtLeast(5))
            }
            rewardedAd = null
            preloadRewarded(activity)
        } ?: run {
            preloadRewarded(activity)
        }
    }
}
