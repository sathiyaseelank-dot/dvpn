package com.example.wireguardsocksvpn.tun

interface Tun2SocksBackend {
    fun start(
        tunFd: Int,
        socksServer: String = "127.0.0.1",
        socksPort: Int = 1080,
        isUdpEnabled: Boolean = true,
        dnsServers: String = "8.8.8.8,8.8.4.4",
        callback: Callback
    ): Boolean

    fun stop()

    fun isRunning(): Boolean

    interface Callback {
        fun onStarted()
        fun onStopped()
        fun onError(message: String)
    }
}
