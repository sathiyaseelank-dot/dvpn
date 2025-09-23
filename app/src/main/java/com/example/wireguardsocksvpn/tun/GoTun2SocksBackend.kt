package com.example.wireguardsocksvpn.tun

import android.util.Log

class GoTun2SocksBackend : Tun2SocksBackend {
    companion object {
        const val TAG = "GoTun2SocksBackend"
    }

    override fun start(
        tunFd: Int,
        socksServer: String,
        socksPort: Int,
        isUdpEnabled: Boolean,
        dnsServers: String,
        callback: Tun2SocksBackend.Callback
    ): Boolean {
        return try {
            // Start via gomobile bound static API (provided by app/libs/gotun2socks.aar)
            val rc = gotun2socks.Gotun2socks.start(
                tunFd.toLong(), socksServer, socksPort.toLong(), isUdpEnabled, dnsServers
            )
            val ok = (rc == 0L)
            if (ok) {
                callback.onStarted()
                true
            } else {
                val msg = "Gotun2socks.start returned error code $rc"
                Log.e(TAG, msg)
                callback.onError(msg)
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting Go tun2socks: ${e.message}")
            callback.onError(e.message ?: "Unknown error")
            false
        }
    }

    override fun stop() {
        try {
            gotun2socks.Gotun2socks.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping Go tun2socks: ${e.message}")
        }
    }

    override fun isRunning(): Boolean {
        return try {
            gotun2socks.Gotun2socks.isRunning()
        } catch (e: Exception) {
            false
        }
    }
}
