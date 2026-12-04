package dev.josegaldamez.tarea_3_1_crud_usuarios

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class EmployeeMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        android.os.Handler(mainLooper).post { PushRegistration.register(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (FirebaseAuth.getInstance().currentUser == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        val channelId = ensureEmployeeNotificationChannel(this)
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = message.notification?.body ?: message.data["body"] ?: "Tienes una nueva notificación."
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_employee_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        manager.notify(message.messageId?.hashCode() ?: System.nanoTime().hashCode(), notification)
    }
}

internal fun ensureEmployeeNotificationChannel(context: Context): String {
    val id = context.getString(R.string.employee_notification_channel)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(id, "Avisos del directorio", NotificationManager.IMPORTANCE_DEFAULT)
        channel.lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        manager.createNotificationChannel(channel)
    }
    return id
}

internal object PushRegistration {
    private val messaging get() = FirebaseMessaging.getInstance()
    private val auth get() = FirebaseAuth.getInstance()
    private val context get() = FirebaseApp.getInstance().applicationContext
    private val preferences get() = context.getSharedPreferences("fcm_registration", Context.MODE_PRIVATE)
    private var generation = 0
    private var signingOut = false
    private var tokenDeletion: Task<Void>? = null

    fun register(refreshedToken: String? = null) {
        val uid = auth.currentUser?.uid ?: return
        if (signingOut) return
        val request = ++generation
        if (preferences.getBoolean("rotateToken", false)) {
            revokeToken().addOnCompleteListener { task ->
                if (request == generation && isActive(uid) && task.isSuccessful) register()
            }
            return
        }

        messaging.isAutoInitEnabled = true
        val tokenTask = refreshedToken?.let { Tasks.forResult(it) } ?: messaging.token
        val installationTask = FirebaseInstallations.getInstance().id
        Tasks.whenAll(tokenTask, installationTask).addOnCompleteListener { task ->
            if (request != generation || !isActive(uid)) return@addOnCompleteListener
            if (task.isSuccessful) {
                tokenRef(uid, installationTask.result).setValue(tokenTask.result).addOnFailureListener {
                    if (request == generation && isActive(uid)) logPushError("registro del dispositivo")
                }
            } else {
                logPushError("obtención del token")
            }
        }
    }

    fun unregister(uid: String, onComplete: () -> Unit) {
        signingOut = true
        generation++
        messaging.isAutoInitEnabled = false
        NotificationManagerCompat.from(context).cancelAll()
        preferences.edit().putBoolean("rotateToken", true).apply()

        val removal = FirebaseInstallations.getInstance().id.onSuccessTask { installation ->
            if (auth.currentUser?.uid == uid) tokenRef(uid, installation).removeValue()
            else Tasks.forResult(null)
        }
        Tasks.whenAll(removal, revokeToken()).addOnCompleteListener { onComplete() }
    }

    fun onSignedOut() {
        generation++
        signingOut = false
        messaging.isAutoInitEnabled = false
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun isActive(uid: String) = !signingOut && auth.currentUser?.uid == uid

    private fun revokeToken(): Task<Void> {
        tokenDeletion?.takeIf { !it.isComplete }?.let { return it }
        return messaging.deleteToken().also { task ->
            tokenDeletion = task
            task.addOnSuccessListener { preferences.edit().remove("rotateToken").apply() }
        }
    }

    private fun tokenRef(uid: String, installation: String) = FirebaseDatabase.getInstance()
        .getReference("usuarios").child(uid).child("fcmTokens").child(installation)

    private fun logPushError(stage: String) {
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.log("FCM: error en $stage")
        crashlytics.recordException(IllegalStateException("FCM: $stage"))
    }
}
