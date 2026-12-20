package io.github.carnager.pocketlink

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.core.content.ContextCompat

/** Companion owns the TV connection. Only a prompt kind and lifetime cross this binding. */
internal class LoungeBinding(private val context: Context) : ServiceConnection {
    private val alerts = LoungeAlerts(context)
    private var bound = false
    private var receiver: Messenger? = null

    private val main = Handler(Looper.getMainLooper())
    private val service = Intent().setClassName("app.lounge.companion", "app.lounge.companion.PocketlinkService")
    private val retry = Runnable { connect() }
    private var running = false
    private var delayMs = 1000L

    // An update can drop the binding before the replacement service is available.
    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.data?.schemeSpecificPart != "app.lounge.companion" || !running) return
            delayMs = 1000L
            connect()
        }
    }

    fun start() {
        if (running) return
        running = true
        val filter = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply {
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, packages, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        connect()
    }

    private fun connect() {
        disconnect()
        if (!running || context.packageManager.resolveService(service, 0) == null) return
        bound = try {
            context.bindService(service, this, Context.BIND_AUTO_CREATE)
        } catch (_: SecurityException) { false }
        if (!bound) {
            // Android still tracks a failed bind attempt.
            try { context.unbindService(this) } catch (_: IllegalArgumentException) { }
            retryLater()
        } else {
            main.postDelayed(retry, 15000L)
        }
    }

    private fun retryLater() {
        main.removeCallbacks(retry)
        if (!running) return
        main.postDelayed(retry, delayMs)
        delayMs = (delayMs * 2).coerceAtMost(60000L)
    }

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        if (!running || !bound) return
        main.removeCallbacks(retry)
        val target = Messenger(binder)
        val listener = Messenger(Handler(Looper.getMainLooper()) { message ->
            if (bound && receiver == target) alerts.show(message.what, message.arg1)
            true
        })
        receiver = target
        try {
            target.send(Message.obtain().apply { what = 1; replyTo = listener })
            delayMs = 1000L
        } catch (_: RemoteException) {
            disconnect()
            retryLater()
        }
    }

    override fun onServiceDisconnected(name: ComponentName) {
        receiver = null
        alerts.clear()
        retryLater()
    }

    override fun onBindingDied(name: ComponentName) {
        disconnect()
        retryLater()
    }

    fun stop() {
        if (!running) return
        running = false
        context.unregisterReceiver(packages)
        disconnect()
    }

    private fun disconnect() {
        main.removeCallbacks(retry)
        if (bound) context.unbindService(this)
        bound = false
        receiver = null
        alerts.clear()
    }
}
