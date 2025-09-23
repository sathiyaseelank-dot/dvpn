package com.example.wireguardsocksvpn.wg

import android.net.VpnService
import android.util.Log
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

class RealWireGuardServerEngine(private val vpnService: VpnService) : WireGuardServerEngine {
    companion object { private const val TAG = "WGServerReal" }

    private var serverInstance: Any? = null
    private var pkg: String? = null

    private fun resolvePackage(): String? {
        val cands = listOf("gotun2socks", "wireguardmobile")
        for (p in cands) {
            try {
                Class.forName("$p.WireGuardServer")
                return p
            } catch (_: ClassNotFoundException) {}
        }
        return null
    }

    override fun start(config: WireGuardServerEngine.Config, tunFd: Int): Boolean {
        try {
            val pkgName = resolvePackage() ?: run {
                Log.e(TAG, "WireGuardServer class not found in expected packages")
                return false
            }
            pkg = pkgName
            val clsServer = Class.forName("$pkgName.WireGuardServer")
            val server = clsServer.getDeclaredConstructor().newInstance()

            // Protector proxy
            val protectorIface = Class.forName("$pkgName.Protector")
            val protectorProxy = Proxy.newProxyInstance(
                protectorIface.classLoader,
                arrayOf(protectorIface),
                InvocationHandler { _, method: Method, args: Array<out Any>? ->
                    if (method.name == "Protect" && args != null && args.isNotEmpty()) {
                        val fd = (args[0] as Number).toInt()
                        vpnService.protect(fd)
                    } else false
                }
            )
            clsServer.getMethod("SetProtector", protectorIface).invoke(server, protectorProxy)

            // Callback proxy (lifecycle only)
            val cbIface = Class.forName("$pkgName.Callback")
            val cbProxy = Proxy.newProxyInstance(
                cbIface.classLoader,
                arrayOf(cbIface),
                InvocationHandler { _, method: Method, args: Array<out Any>? ->
                    when (method.name) {
                        "OnStarted" -> Log.d(TAG, "WireGuard started")
                        "OnStopped" -> Log.d(TAG, "WireGuard stopped")
                        "OnError" -> Log.e(TAG, "WireGuard error: ${args?.getOrNull(0)}")
                    }
                    null
                }
            )
            clsServer.getMethod("SetCallback", cbIface).invoke(server, cbProxy)

            // Build empty peers list for now (you can extend to map config.peers via reflection setters)
            val peersList = java.util.ArrayList<Any>()

            val ok = clsServer.getMethod(
                "Start",
                String::class.java,
                Int::class.javaPrimitiveType,
                java.util.List::class.java,
                Int::class.javaPrimitiveType
            ).invoke(server, config.privateKey, config.listenPort, peersList, tunFd) as Boolean

            if (ok) {
                serverInstance = server
            }
            return ok
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start WireGuard via reflection: ${e.message}", e)
            return false
        }
    }

    override fun stop() {
        try {
            serverInstance?.let { srv ->
                val cls = srv.javaClass
                cls.getMethod("Stop").invoke(srv)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop WireGuard: ${e.message}", e)
        } finally {
            serverInstance = null
        }
    }

    override fun isRunning(): Boolean {
        return try {
            serverInstance?.let { srv ->
                val cls = srv.javaClass
                return cls.getMethod("IsRunning").invoke(srv) as Boolean
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}