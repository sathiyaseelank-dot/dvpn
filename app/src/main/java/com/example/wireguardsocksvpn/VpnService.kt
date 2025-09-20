package com.example.wireguardsocksvpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.FileInputStream
import java.io.FileOutputStream

class MyVpnService : VpnService() {
    private var vpnThread: Thread? = null
    private var isRunning = false
    private var vpnInterface: ParcelFileDescriptor? = null
    private lateinit var wireGuardHelper: WireGuardHelper

    companion object {
        const val TAG = "WireGuardSocksVpn"
        const val VPN_ADDRESS = "10.8.0.1"
        const val VPN_ROUTE = "0.0.0.0/0"
        const val NOTIFICATION_CHANNEL_ID = "vpn_channel"
        const val NOTIFICATION_ID = 1

        // WireGuard configuration - you'll need to replace these with your actual server details
        const val WG_SERVER_IP = "192.168.1.103"
        const val WG_SERVER_PORT = 51820
        const val WG_PUBLIC_KEY = "k1T1hK5BNJ4eU7gbYCU1KsqiSOjyF2d7G4fGHPpiqmo="
        const val WG_PRIVATE_KEY = "YE0x9k4BxfrmtF9wLW4XfAL46zSYjUQkH5wbHMw5yXs="
        const val WG_PRESHARED_KEY = "your_preshared_key" // Optional
    }

    override fun onCreate() {
        super.onCreate()
        wireGuardHelper = WireGuardHelper(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundService()
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "VPN Service",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundService() {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("WireGuard + SOCKS VPN")
            .setContentText("VPN is running")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .build()

        startForeground(NOTIFICATION_ID, notification)
        startVpn()
    }

    private fun startVpn() {
        // First set up the VPN interface
        val builder = Builder()
        builder.setSession("WireGuard+SOCKS VPN")
        builder.addAddress(VPN_ADDRESS, 24)
        builder.addRoute(VPN_ROUTE, 0)
        builder.setMtu(1500)

        vpnInterface = builder.establish()

        // Now set up WireGuard
        val wgSuccess = wireGuardHelper.startWireGuard(
            WG_SERVER_IP,
            WG_SERVER_PORT,
            WG_PUBLIC_KEY,
            WG_PRIVATE_KEY,
            WG_PRESHARED_KEY
        )

        if (!wgSuccess) {
            Log.e(TAG, "Failed to start WireGuard. Stopping VPN.")
            stopSelf()
            return
        }

        vpnThread = Thread(Runnable {
            isRunning = true

            val vpnInput = FileInputStream(vpnInterface!!.fileDescriptor)
            val vpnOutput = FileOutputStream(vpnInterface!!.fileDescriptor)

            val buffer = ByteArray(32767)

            while (isRunning) {
                try {
                    val length = vpnInput.read(buffer)
                    if (length > 0) {
                        // For now, just log packet info
                        logPacketInfo(buffer, length)

                        // In the next step, we'll forward these packets through WireGuard
                        // For now, we'll just simulate by writing them back
                        vpnOutput.write(buffer, 0, length)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in VPN thread: ${e.message}")
                    if (isRunning) {
                        // Restart the thread if it crashes unexpectedly
                        Thread.sleep(1000)
                    }
                }
            }
        })

        vpnThread!!.start()
        Log.d(TAG, "VPN started successfully with WireGuard")
    }

    private fun stopVpn() {
        isRunning = false
        vpnThread?.interrupt()
        vpnInterface?.close()
        wireGuardHelper.stopWireGuard()
        Log.d(TAG, "VPN stopped")
    }

    private fun logPacketInfo(packet: ByteArray, length: Int) {
        if (length < 20) return

        val version = (packet[0].toInt() and 0xF0) shr 4

        if (version == 4) {
            val protocol = packet[9].toInt() and 0xFF
            val srcAddr = "${packet[12].toInt() and 0xFF}.${packet[13].toInt() and 0xFF}." +
                    "${packet[14].toInt() and 0xFF}.${packet[15].toInt() and 0xFF}"
            val dstAddr = "${packet[16].toInt() and 0xFF}.${packet[17].toInt() and 0xFF}." +
                    "${packet[18].toInt() and 0xFF}.${packet[19].toInt() and 0xFF}"

            Log.d(TAG, "IPv4 Packet: $srcAddr -> $dstAddr, Protocol: $protocol, Length: $length")
        } else if (version == 6) {
            Log.d(TAG, "IPv6 Packet, Length: $length")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopVpn()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }
}