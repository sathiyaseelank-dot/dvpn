package com.example.wireguardsocksvpn.wg

import android.util.Log

class StubWireGuardServerEngine : WireGuardServerEngine {
    companion object { private const val TAG = "WGServerStub" }
    private var running = false

    override fun start(config: WireGuardServerEngine.Config, tunFd: Int): Boolean {
        Log.d(TAG, "start(): listenPort=${config.listenPort}, peers=${config.peers.size}, tunFd=$tunFd")
        running = true
        return true
    }

    override fun stop() { running = false }
    override fun isRunning(): Boolean = running
}
