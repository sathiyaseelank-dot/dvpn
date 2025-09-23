package com.example.wireguardsocksvpn.tun

import com.example.wireguardsocksvpn.Tun2SocksController

class JniTun2SocksBackend : Tun2SocksBackend {
    private val controller = Tun2SocksController()

    override fun start(
        tunFd: Int,
        socksServer: String,
        socksPort: Int,
        isUdpEnabled: Boolean,
        dnsServers: String,
        callback: Tun2SocksBackend.Callback
    ): Boolean {
        return controller.start(tunFd, socksServer, socksPort, isUdpEnabled, dnsServers, callback)
    }

    override fun stop() {
        controller.stop()
    }

    override fun isRunning(): Boolean {
        return controller.isRunning()
    }
}
