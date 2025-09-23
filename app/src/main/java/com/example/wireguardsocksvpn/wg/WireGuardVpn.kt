/*
package com.example.wireguardsocksvpn.wg

import android.content.Context
import android.util.Log
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.InetNetwork
import java.lang.Exception

class WireGuardVpn(
    private val context: Context,
    private val vpnService: com.example.wireguardsocksvpn.VpnService,
    private val wireGuardConfig: WireGuardConfig
) : Tunnel {
    private var backend: Backend = GoBackend(context)
    private var currentTunnel: Tunnel? = null

    companion object {
        const val TAG = "WireGuardVpn"
    }

    override fun getName(): String {
        return wireGuardConfig.name
    }

    override fun onStateChange(newState: Tunnel.State) {
        Log.d(TAG, "Tunnel state changed to: ${'}newState")
        vpnService.onWireGuardStateChanged(newState)
    }

    fun start(): Tunnel.State {
        return try {
            val config = Config.Builder()
                .setInterface(wireGuardConfig.getInterface())
                .addPeer(wireGuardConfig.getPeer())
                .build()

            currentTunnel = backend.apply(vpnService, config)
            currentTunnel?.onStateChange(currentTunnel!!.getState())
            currentTunnel!!.getState()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start WireGuard tunnel: ${'}{e.message}")
            Tunnel.State.DOWN
        }
    }

    fun stop() {
        currentTunnel?.let {
            backend.setState(it, Tunnel.State.DOWN, null)
        }
        currentTunnel = null
    }

    fun getTunnelState(): Tunnel.State {
        return currentTunnel?.getState() ?: Tunnel.State.DOWN
    }
}
*/
