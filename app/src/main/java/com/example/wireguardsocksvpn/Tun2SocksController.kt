package com.example.wireguardsocksvpn

import android.util.Log
import com.example.wireguardsocksvpn.tun.Tun2SocksBackend

class Tun2SocksController : Tun2SocksBackend {
    companion object {
        const val TAG = "Tun2SocksController"

        init {
            System.loadLibrary("tun2socks_jni")
        }
    }

    private var callback: Tun2SocksBackend.Callback? = null

    override fun start(
        tunFd: Int,
        socksServer: String,
        socksPort: Int,
        isUdpEnabled: Boolean,
        dnsServers: String,
        callback: Tun2SocksBackend.Callback
    ): Boolean {
        this.callback = callback
        return try {
            val result = nativeStart(tunFd, socksServer, socksPort, isUdpEnabled, dnsServers)
            if (result == 0) {
                callback.onStarted()
                true
            } else {
                callback.onError("Failed to start tun2socks, error code: $result")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting tun2socks: ${e.message}")
            callback.onError(e.message ?: "Unknown error")
            false
        }
    }

    override fun stop() {
        try {
            nativeStop()
            callback?.onStopped()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping tun2socks: ${e.message}")
            callback?.onError(e.message ?: "Unknown error")
        }
    }

    override fun isRunning(): Boolean {
        return nativeIsRunning()
    }

    private external fun nativeStart(
        tunFd: Int,
        socksServer: String,
        socksPort: Int,
        isUdpEnabled: Boolean,
        dnsServers: String
    ): Int

    private external fun nativeStop()

    private external fun nativeIsRunning(): Boolean
}