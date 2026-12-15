package com.hyperdialer.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.ServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import androidx.core.graphics.drawable.IconCompat
import com.hyperdialer.HyperDialerApp
import com.hyperdialer.InCallActivity
import com.hyperdialer.R

class CustomInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        CallManager.attach(this)
        createNotificationChannel()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.onCallAdded(call)
        showCallNotification(call)
        if (HyperDialerApp.isInForeground) openCallUi()
    }

    override fun onCallRemoved(call: Call) {
        CallManager.onCallRemoved(call)
        if (CallManager.call.value == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
        } else {
            CallManager.call.value?.call?.let(::showCallNotification)
        }
        super.onCallRemoved(call)
    }

    override fun onBind(intent: Intent?): IBinder? = super.onBind(intent)

    override fun onDestroy() {
        CallManager.detach(this)
        super.onDestroy()
    }

    internal fun accountLabel(handle: PhoneAccountHandle?): String {
        if (handle == null) return "SIM"
        return CallManager.phoneAccounts(this).firstOrNull { it.handle == handle }?.label ?: "SIM"
    }

    internal fun refreshCallNotification(call: Call) { showCallNotification(call) }

    private fun openCallUi() {
        runCatching {
            startActivity(Intent(this, InCallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            })
        }
    }

    private fun showCallNotification(call: Call) {
        val ringing = call.state == Call.STATE_RINGING
        val person = Person.Builder()
            .setName(call.details.handle?.schemeSpecificPart?.takeIf(String::isNotBlank) ?: "Unknown caller")
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_dialer))
            .setImportant(true)
            .build()
        val activityIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val decline = actionIntent(ACTION_DECLINE, 102)
        val answer = actionIntent(ACTION_ANSWER, 101)
        val hangup = actionIntent(ACTION_HANGUP, 103)
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dialer)
            .setContentTitle(if (ringing) "Incoming call" else "Call in progress")
            .setContentText(person.name?.toString() ?: "Unknown caller")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(activityIntent)
            .setFullScreenIntent(activityIntent, ringing)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(
                if (ringing) NotificationCompat.CallStyle.forIncomingCall(person, decline, answer)
                else NotificationCompat.CallStyle.forOngoingCall(person, hangup),
            )
        } else if (ringing) {
            builder.addAction(R.drawable.ic_dialer, "Decline", decline)
                .addAction(R.drawable.ic_dialer, "Answer", answer)
        } else {
            builder.addAction(R.drawable.ic_dialer, "End call", hangup)
        }

        val notification: Notification = builder.build()
        runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        }.onFailure {
            runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun actionIntent(action: String, requestCode: Int) = PendingIntent.getBroadcast(
        this,
        requestCode,
        Intent(this, CallActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "Calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Incoming and ongoing phone calls"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_ANSWER = "com.hyperdialer.action.ANSWER"
        const val ACTION_DECLINE = "com.hyperdialer.action.DECLINE"
        const val ACTION_HANGUP = "com.hyperdialer.action.HANGUP"
        const val CHANNEL_ID = "phone_calls"
        const val NOTIFICATION_ID = 4102
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CustomInCallService.ACTION_ANSWER -> CallManager.answer()
            CustomInCallService.ACTION_DECLINE -> CallManager.decline()
            CustomInCallService.ACTION_HANGUP -> CallManager.hangup()
        }
    }
}
