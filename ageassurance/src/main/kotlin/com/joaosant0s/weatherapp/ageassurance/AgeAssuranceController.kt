package com.joaosant0s.weatherapp.ageassurance

import android.app.Activity
import android.content.Context
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.ApplicableAgeFeaturesRequest
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.ApplicableAgeFeature
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AgeState { UNCHECKED, CHECKING, SHARED, NOT_SHARED, VERIFICATION_REQUIRED, UNAVAILABLE }
data class AgeSnapshot(val state: AgeState = AgeState.UNCHECKED, val mandatory: Boolean? = null, val lower: Int? = null, val upper: Int? = null, val explanation: String = "Age signals have not been requested.")

/** Transient state only. Age information is never sent to weather APIs or analytics. */
class AgeAssuranceController(context: Context) {
    private val manager = AgeSignalsManagerFactory.create(context.applicationContext)
    private val mutable = MutableStateFlow(AgeSnapshot())
    val state = mutable.asStateFlow()
    fun check(activity: Activity) {
        if (mutable.value.state == AgeState.CHECKING) return
        mutable.value = mutable.value.copy(state = AgeState.CHECKING, explanation = "Checking with Google Play…")
        manager.getApplicableAgeFeatures(ApplicableAgeFeaturesRequest.builder().build())
            .addOnSuccessListener { result ->
                mutable.value = mutable.value.copy(mandatory = result.features().contains(ApplicableAgeFeature.MANDATORY_SHARING))
                request(activity)
            }.addOnFailureListener { error -> unavailable(error) }
    }
    private fun request(activity: Activity) {
        manager.requestAgeSignalsAccess(AgeSignalsAccessRequest.builder().setActivity(activity).build())
            .addOnSuccessListener { result ->
                when (result.ageSignalsStatus()) {
                    AgeSignalsStatus.SHARED -> manager.checkAgeSignals(AgeSignalsRequest.builder().build())
                        .addOnSuccessListener { signals -> mutable.value = AgeSnapshot(AgeState.SHARED, mutable.value.mandatory, signals.ageLower(), signals.ageUpper(), "Age signals shared through Google Play. Missing bounds remain unknown.") }
                        .addOnFailureListener { unavailable(it) }
                    AgeSignalsStatus.NOT_SHARED -> mutable.value = mutable.value.copy(state = AgeState.NOT_SHARED, lower = null, upper = null, explanation = "Age range is not shared. We do not infer adulthood.")
                    AgeSignalsStatus.VERIFICATION_REQUIRED -> mutable.value = mutable.value.copy(state = AgeState.VERIFICATION_REQUIRED, lower = null, upper = null, explanation = "Complete age verification or supervision setup in the Google Play Store, then retry.")
                    else -> mutable.value = mutable.value.copy(state = AgeState.UNAVAILABLE, explanation = "Google Play returned an unrecognized access state.")
                }
            }.addOnFailureListener { unavailable(it) }
    }
    private fun unavailable(error: Exception) {
        mutable.value = AgeSnapshot(AgeState.UNAVAILABLE, mutable.value.mandatory, explanation = "Age signals unavailable. A sideloaded debug app may not be eligible. ${error.message.orEmpty()}")
    }
}
