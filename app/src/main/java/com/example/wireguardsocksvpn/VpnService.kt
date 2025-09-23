package com.example.wireguardsocksvpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.wireguardsocksvpn.socks.EmbeddedSocksServer
import com.example.wireguardsocksvpn.tun.Tun2SocksBackend
import com.example.wireguardsocksvpn.tun.GoTun2SocksBackend
import com.example.wireguardsocksvpn.wg.WireGuardServerEngine
import com.example.wireguardsocksvpn.wg.RealWireGuardServerEngine
import com.example.wireguardsocksvpn.wg.StubWireGuardServerEngine
import android.system.Os
import android.system.ErrnoException

class MyVpnService : VpnService() {
    private var tun2socksBackend: Tun2SocksBackend? = null
    private var socksServer: EmbeddedSocksServer? = null

    private var isRunning = false
    private var tun2socksState: String = "Inactive"
    private var wireguardState: String = "Inactive"
    private var wgEngine: WireGuardServerEngine? = null

    // TUN ownership: we detach the fd and hand it to the backend. Keep a copy for best-effort close.
    private var tunFd: Int = -1

    companion object {
        const val TAG = "MyVpnService"
        const val NOTIFICATION_CHANNEL_ID = "vpn_service_channel"
        const val NOTIFICATION_ID = 1

        const val ACTION_START = "com.example.wireguardsocksvpn.ACTION_START"
        const val ACTION_STOP = "com.example.wireguardsocksvpn.ACTION_STOP"
        const val ACTION_STATUS = "com.example.wireguardsocksvpn.ACTION_STATUS"
        const val ACTION_REQUEST_STATUS = "com.example.wireguardsocksvpn.ACTION_REQUEST_STATUS"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startVpn()
            ACTION_STOP -> stopVpn()
            ACTION_REQUEST_STATUS -> broadcastStatus()
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "VPN Service",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildTunInterface(): Int {
        val builder = Builder()
            .setSession("dVPN")
            .setMtu(1500)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("1.1.1.1")
            .addDnsServer("8.8.8.8")
        // You can call protect() on sockets used by backends to avoid VPN loop; see TODO in SOCKS handler.

        val pfd: ParcelFileDescriptor = builder.establish()
            ?: throw IllegalStateException("Failed to establish TUN interface")
        // Detach and transfer ownership to userspace backend
        val fd = pfd.detachFd()
        Log.d(TAG, "Established TUN, fd=$fd")
        return fd
    }

    private fun startVpn() {
        if (isRunning) {
            Log.d(TAG, "VPN is already running.")
            return
        }

        try {
            // 1) Start embedded SOCKS server (binds to 127.0.0.1)
            val socksPort = Prefs.getSocksPort(this)
            socksServer = EmbeddedSocksServer(port = socksPort)
            val localSocksPort = socksServer!!.start()

            // 2) Establish TUN and hand fd to backends
            tunFd = buildTunInterface()

            // 3) Optionally start WireGuard (if configured and available)
            val wgPriv = Prefs.getWgPrivateKey(this).trim()
            if (wgPriv.isNotEmpty()) {
                val peers = Prefs.parsePeers(Prefs.getWgPeersRaw(this)).map {
                    com.example.wireguardsocksvpn.wg.WireGuardServerEngine.Peer(it.publicKey, it.allowedIps)
                }
                val cfg = com.example.wireguardsocksvpn.wg.WireGuardServerEngine.Config(
                    privateKey = wgPriv,
                    listenPort = Prefs.getWgListenPort(this),
                    peers = peers
                )
                wgEngine = try { RealWireGuardServerEngine(this) } catch (_: Throwable) { StubWireGuardServerEngine() }
                val wgOk = wgEngine!!.start(cfg, tunFd)
                wireguardState = if (wgOk) "Active" else "Error"
                broadcastStatus()
            }

            // 4) Start tun2socks via gomobile AAR (gotun2socks)
            tun2socksBackend = GoTun2SocksBackend()
            val started = tun2socksBackend!!.start(
                tunFd = tunFd,
                socksServer = "127.0.0.1",
                socksPort = localSocksPort,
                isUdpEnabled = true,
                dnsServers = "1.1.1.1,8.8.8.8",
                callback = object : Tun2SocksBackend.Callback {
                    override fun onStarted() {
                        tun2socksState = "Active"
                        broadcastStatus()
                    }
                    override fun onStopped() {
                        tun2socksState = "Inactive"
                        broadcastStatus()
                    }
                    override fun onError(message: String) {
                        tun2socksState = "Error"
                        Log.e(TAG, "tun2socks error: $message")
                        broadcastStatus()
                    }
                }
            )

            if (!started) throw IllegalStateException("tun2socks backend failed to start")

            isRunning = true
            startForeground(NOTIFICATION_ID, createNotification().build())
            broadcastStatus()
        } catch (e: Exception) {
            Log.e(TAG, "Error starting VPN: ${e.message}", e)
            stopVpn()
        }
    }

    private fun stopVpn() {
        if (!isRunning) return
        isRunning = false

        try {
            tun2socksBackend?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping tun2socks: ${e.message}", e)
        }
        try {
            wgEngine?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping WireGuard: ${e.message}", e)
        }
        try {
            socksServer?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping SOCKS server: ${e.message}", e)
        }

        // Best-effort close of TUN fd (backend may already have closed it)
        if (tunFd > 0) {
            try { ParcelFileDescriptor.adoptFd(tunFd).close() } catch (_: Throwable) { /* ignore */ }
        }
        tunFd = -1

        tun2socksBackend = null
        wgEngine = null
        wireguardState = "Inactive"
        socksServer = null

        stopForeground(true)
        stopSelf()
        broadcastStatus()
    }

    private fun broadcastStatus() {
        val intent = Intent(ACTION_STATUS).apply {
            putExtra("connected", isRunning)
            putExtra("wireguard_status", wireguardState)
            putExtra("tun2socks_status", tun2socksState)
        }
        sendBroadcast(intent)
    }

    private fun createNotification(): NotificationCompat.Builder {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("dVPN")
            .setContentText("VPN is running")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
    }

    override fun onRevoke() {
        super.onRevoke()
        stopVpn()
    }
}
