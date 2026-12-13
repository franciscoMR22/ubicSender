package com.example.ubicsender.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.ubicsender.MainActivity
import com.example.ubicsender.R
import com.example.ubicsender.location.GpsLocationSource

/**
 * Servicio en primer plano de tipo `location` que mantiene la grabación con la pantalla apagada o
 * la aplicación en segundo plano. Escribe los puntos del GPS en el GPX a través de [RecordingStore].
 */
class RecordingService : Service() {

    private val session = RecordingStore.session
    private var source: GpsLocationSource? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent.getStringExtra(EXTRA_NAME).orEmpty())
            ACTION_PAUSE -> handlePause()
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> handleStop()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopLocationUpdates()
        // Si el sistema destruye el servicio con una grabación abierta, se cierra el archivo.
        session.stop()
        super.onDestroy()
    }

    private fun handleStart(requestedName: String) {
        if (!GpsLocationSource.isPreciseLocationGranted(this)) {
            fail(RecordingError.PERMISSION_DENIED)
            return
        }
        if (session.state.value.status != RecordingStatus.IDLE) {
            // Ya hay una grabación en curso: solo se mantiene el servicio en primer plano.
            enterForeground()
            return
        }
        val directory = SavedRecordings.directory(this)
        val now = System.currentTimeMillis()
        val name = requestedName.trim().ifEmpty { NameSettingsStore(this).load().genericName(now) }
        if (directory == null || session.start(directory, name, now) == null) {
            fail(RecordingError.FILE_CREATE_FAILED)
            return
        }
        if (!enterForeground()) {
            session.fail(RecordingError.PERMISSION_DENIED)
            stopSelf()
            return
        }
        startLocationUpdates()
    }

    private fun handlePause() {
        if (session.state.value.status != RecordingStatus.RECORDING) return
        stopLocationUpdates()
        session.pause()
        updateNotification()
    }

    private fun handleResume() {
        if (session.state.value.status != RecordingStatus.PAUSED) return
        session.resume()
        startLocationUpdates()
        updateNotification()
    }

    private fun handleStop() {
        stopLocationUpdates()
        session.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Falla al iniciar: el sistema exige que un servicio iniciado con `startForegroundService` pase a
     * primer plano, así que se muestra brevemente la notificación antes de detener el servicio.
     */
    private fun fail(error: RecordingError) {
        enterForeground()
        session.fail(error)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startLocationUpdates() {
        if (source == null) {
            source = GpsLocationSource(
                context = this,
                onLocation = ::onLocation,
                onProviderEnabledChanged = { },
                onPermissionLost = { fail(RecordingError.PERMISSION_DENIED) },
            )
        }
        source?.start()
    }

    private fun stopLocationUpdates() {
        source?.stop()
    }

    private fun onLocation(location: Location) {
        session.addPoint(location.toTrackPoint())
        if (session.state.value.status == RecordingStatus.IDLE) {
            // La escritura falló y la grabación se detuvo.
            stopLocationUpdates()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** Devuelve `false` si el sistema rechaza el paso a primer plano con el tipo `location`. */
    private fun enterForeground(): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
            true
        } catch (_: SecurityException) {
            false
        }

    private fun updateNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        createChannel()
        val state = session.state.value
        val paused = state.status == RecordingStatus.PAUSED
        val title = state.name ?: getString(R.string.app_name)
        val statusText = getString(
            if (paused) R.string.notification_status_paused else R.string.notification_status_recording,
        )
        val openApp = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggleAction = if (paused) {
            NotificationCompat.Action(
                0,
                getString(R.string.notification_action_resume),
                servicePendingIntent(ACTION_RESUME, REQUEST_RESUME),
            )
        } else {
            NotificationCompat.Action(
                0,
                getString(R.string.notification_action_pause),
                servicePendingIntent(ACTION_PAUSE, REQUEST_PAUSE),
            )
        }
        val stopAction = NotificationCompat.Action(
            0,
            getString(R.string.notification_action_stop),
            servicePendingIntent(ACTION_STOP, REQUEST_STOP),
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(statusText)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(toggleAction)
            .addAction(stopAction)
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, RecordingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    companion object {
        private const val ACTION_START = "com.example.ubicsender.recording.START"
        private const val ACTION_PAUSE = "com.example.ubicsender.recording.PAUSE"
        private const val ACTION_RESUME = "com.example.ubicsender.recording.RESUME"
        private const val ACTION_STOP = "com.example.ubicsender.recording.STOP"
        private const val EXTRA_NAME = "name"

        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1

        private const val REQUEST_OPEN = 0
        private const val REQUEST_PAUSE = 1
        private const val REQUEST_RESUME = 2
        private const val REQUEST_STOP = 3

        /**
         * Inicia la grabación con el nombre [name]; si está vacío, el servicio usa el nombre genérico.
         * Debe invocarse con la aplicación visible.
         */
        fun start(context: Context, name: String) {
            val intent = Intent(context, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_NAME, name)
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) = send(context, ACTION_PAUSE)

        fun resume(context: Context) = send(context, ACTION_RESUME)

        fun stop(context: Context) = send(context, ACTION_STOP)

        private fun send(context: Context, action: String) {
            context.startService(Intent(context, RecordingService::class.java).setAction(action))
        }
    }
}
