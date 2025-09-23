package com.example.wireguardsocksvpn

import android.content.Context
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class WireGuardHelper(private val context: Context) {
    private var vpnInterface: ParcelFileDescriptor? = null

    companion object {
        const val TAG = "WireGuardHelper"
    }

    // Stubbed no-op initializers so the project builds without external WireGuard deps.
    fun initializeWireGuard(): Boolean {
        Log.d(TAG, "initializeWireGuard(): no-op stub")
        return true
    }

    private var process: Process? = null

    fun startWireGuard(
        serverIp: String,
        serverPort: Int,
        publicKey: String,
        privateKey: String,
        presharedKey: String? = null
    ): Boolean {
        val config = """
            [Interface]
            PrivateKey = $privateKey
            Address = 10.8.0.2/24
            DNS = 8.8.8.8
            
            [Peer]
            PublicKey = $publicKey
            Endpoint = $serverIp:$serverPort
            AllowedIPs = 0.0.0.0/0
            """.trimIndent()

        val configFile = File(context.cacheDir, "wg0.conf")
        configFile.writeText(config)

        val command = listOf(
            "${context.applicationInfo.nativeLibraryDir}/wireguard-go",
            "wg0",
            "-f",
            "--config",
            configFile.absolutePath
        )

        return try {
            val processBuilder = ProcessBuilder(command)
            process = processBuilder.start()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start wireguard-go: ${e.message}")
            false
        }
    }

    fun stopWireGuard(): Boolean {
        process?.destroy()
        process = null
        return true
    }

    /**
     * Create our own TUN interface via VpnService for experimentation/testing.
     */
    fun createVpnInterface(vpnServiceInstance: VpnService): ParcelFileDescriptor? {
        return try {
            vpnServiceInstance.Builder()
                .setSession("WireGuard Tunnel")
                .addAddress("10.8.0.2", 24)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("8.8.8.8")
                .setMtu(1500)
                .establish()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create VPN interface: ${e.message}")
            null
        }
    }

    fun setupTunnelWithCustomInterface(vpnServiceInstance: VpnService): Boolean {
        vpnInterface = createVpnInterface(vpnServiceInstance)
        if (vpnInterface == null) {
            Log.e(TAG, "Failed to create VPN interface")
            return false
        }
        return true
    }

    fun getVpnInput(): FileInputStream? =
        vpnInterface?.let { pfd: ParcelFileDescriptor -> FileInputStream(pfd.fileDescriptor) }

    fun getVpnOutput(): FileOutputStream? =
        vpnInterface?.let { pfd: ParcelFileDescriptor -> FileOutputStream(pfd.fileDescriptor) }

    fun closeVpnInterface() {
        vpnInterface?.close()
        vpnInterface = null
    }
}
