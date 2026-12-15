package com.hyperdialer.telecom

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import com.hyperdialer.data.PhoneAccountOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CallSnapshot(
    val call: Call,
    val state: Int,
    val number: String,
    val accountLabel: String,
    val connectedAtMillis: Long?,
)

object CallManager {
    private val mutableCall = MutableStateFlow<CallSnapshot?>(null)
    val call: StateFlow<CallSnapshot?> = mutableCall.asStateFlow()

    @Volatile private var inCallService: CustomInCallService? = null
    @Volatile private var activeCall: Call? = null
    @Volatile var isMuted: Boolean = false
        private set
    @Volatile var isSpeaker: Boolean = false
        private set
    private val callbacks = HashMap<Call, Call.Callback>()

    internal fun attach(service: CustomInCallService) { inCallService = service }
    internal fun detach(service: CustomInCallService) {
        if (inCallService === service) inCallService = null
    }

    internal fun onCallAdded(call: Call) {
        activeCall = call
        isMuted = false
        isSpeaker = false
        val callback = object : Call.Callback() {
            override fun onStateChanged(changedCall: Call, state: Int) {
                publish(changedCall)
                inCallService?.refreshCallNotification(changedCall)
            }
            override fun onDetailsChanged(changedCall: Call, details: Call.Details) = publish(changedCall)
            override fun onParentChanged(changedCall: Call, parent: Call?) = publish(changedCall)
            override fun onChildrenChanged(changedCall: Call, children: MutableList<Call>) = publish(changedCall)
        }
        callbacks[call] = callback
        call.registerCallback(callback)
        publish(call)
    }

    internal fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let(call::unregisterCallback)
        if (activeCall === call) {
            activeCall = null
            isMuted = false
            isSpeaker = false
        }
        if (mutableCall.value?.call === call) mutableCall.value = null
    }

    private fun publish(call: Call) {
        val old = mutableCall.value?.takeIf { it.call === call }
        val activeNow = call.state == Call.STATE_ACTIVE
        val connectedAt = if (activeNow) old?.connectedAtMillis ?: System.currentTimeMillis() else old?.connectedAtMillis
        val details = call.details
        val number = details.handle?.schemeSpecificPart.orEmpty()
        val label = inCallService?.accountLabel(details.accountHandle).orEmpty()
        mutableCall.value = CallSnapshot(call, call.state, number, label.ifBlank { "SIM" }, connectedAt)
    }

    fun phoneAccounts(context: Context): List<PhoneAccountOption> {
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        return runCatching {
            var simIndex = 0
            telecom.callCapablePhoneAccounts.map { handle ->
                val phoneAccount = runCatching { telecom.getPhoneAccount(handle) }.getOrNull()
                val label = if (phoneAccount?.hasCapabilities(android.telecom.PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true) {
                    "SIM ${++simIndex}"
                } else {
                    phoneAccount?.label?.toString()?.takeIf(String::isNotBlank) ?: "Phone"
                }
                PhoneAccountOption(handle.id, label, handle)
            }
        }.getOrDefault(emptyList())
    }

    fun placeCall(context: Context, number: String, account: PhoneAccountHandle? = null): Boolean {
        val normalized = number.trim()
        if (normalized.isBlank()) return false
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return false
        return runCatching {
            val extras = Bundle().apply {
                account?.let { putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
            }
            telecom.placeCall(Uri.fromParts("tel", normalized, null), extras)
            true
        }.onFailure { Log.w("HyperDialer", "Unable to place call", it) }.getOrDefault(false)
    }

    fun answer() {
        activeCall?.takeIf { it.state == Call.STATE_RINGING }?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
    }
    fun decline() { activeCall?.disconnect() }
    fun hangup() { activeCall?.disconnect() }

    fun toggleMute(): Boolean {
        val next = !isMuted
        inCallService?.setMuted(next)
        isMuted = next
        return next
    }

    fun toggleSpeaker(): Boolean {
        val service = inCallService ?: return isSpeaker
        val next = !isSpeaker
        service.setAudioRoute(if (next) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
        isSpeaker = next
        return next
    }

    fun toggleHold(): Boolean {
        val current = activeCall ?: return false
        if (current.state == Call.STATE_HOLDING) current.unhold()
        else if (current.state == Call.STATE_ACTIVE) current.hold()
        return current.state == Call.STATE_HOLDING
    }

    fun sendDtmf(digit: Char, durationMillis: Long = 120L) {
        val current = activeCall ?: return
        current.playDtmfTone(digit)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            runCatching { current.stopDtmfTone() }
        }, durationMillis)
    }
}
