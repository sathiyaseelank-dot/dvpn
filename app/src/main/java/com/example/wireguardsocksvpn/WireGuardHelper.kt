package com.example.wireguardsocksvpn

import android.content.Context
import android.util.Log
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.InetEndpoint
import com.wireguard.config.InetNetwork
import com.wireguard.config.Interface
import com.wireguard.config.Peer
import java.net.InetAddress

class WireGuardHelper(private val context: Context) {
    private var backend: Backend? = null
    private var tunnel: MyTunnel? = null

    companion object {
        const val TAG = "WireGuardHelper"
    }

    inner class MyTunnel(name: String) : Tunnel {
        override fun getName(): String = name
        override fun onStateChange(newState: Tunnel.State) {
            Log.d(TAG, "Tunnel state changed to: $newState")
        }
    }

    fun initializeWireGuard(): Boolean {
        return try {
            backend = GoBackend(context)
            tunnel = MyTunnel("wg0")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WireGuard: ${e.message}")
            false
        }
    }

    fun startWireGuard(serverIp: String, serverPort: Int, publicKey: String, privateKey: String, presharedKey: String? = null): Boolean {
        if (backend == null || tunnel == null) {
            if (!initializeWireGuard()) {
                return false
            }
        }

        return try {
            // Create interface configuration
            val interfaceBuilder = Interface.Builder()
                .addAddress(InetNetwork.parse("10.8.0.2/24"))
                .parsePrivateKey(privateKey)
                .addDnsServer(InetAddress.getByName("8.8.8.8"))

            // Create peer configuration
            val peerBuilder = Peer.Builder()
                .parsePublicKey(publicKey)
                .addAllowedIp(InetNetwork.parse("0.0.0.0/0"))
                .addAllowedIp(InetNetwork.parse("::/0"))
                .setEndpoint(InetEndpoint.parse("$serverIp:$serverPort"))



            val config = Config.Builder()
                .setInterface(interfaceBuilder.build())
                .addPeer(peerBuilder.build())
                .build()

            // Set up the tunnel
            backend!!.setState(tunnel!!, Tunnel.State.UP, config)
            Log.d(TAG, "WireGuard tunnel established successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start WireGuard: ${e.message}")
            false
        }
    }

    fun stopWireGuard(): Boolean {
        return try {
            if (backend != null && tunnel != null) {
                backend!!.setState(tunnel!!, Tunnel.State.DOWN, null)
            }
            Log.d(TAG, "WireGuard tunnel stopped")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop WireGuard: ${e.message}")
            false
        }
    }

    fun getTunnelFileDescriptor(): Int? {
        return try {
            if (backend is GoBackend) {
                (backend as GoBackend).getTunnelFileDescriptor(tunnel!!)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get tunnel file descriptor: ${e.message}")
            null
        }
    }
}