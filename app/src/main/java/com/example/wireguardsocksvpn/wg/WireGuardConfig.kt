/*
package com.example.wireguardsocksvpn.wg

import com.wireguard.config.Attribute
import com.wireguard.config.InetEndpoint
import com.wireguard.config.InetNetwork
import com.wireguard.config.Peer
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair

class WireGuardConfig(
    val name: String,
    val privateKey: String,
    val addresses: List<String>,
    val dnsServers: List<String>,
    val publicKey: String,
    val endpoint: String,
    val allowedIps: List<String>,
    val presharedKey: String? = null
) {
    fun getInterface(): com.wireguard.config.Interface {
        val builder = com.wireguard.config.Interface.Builder()
            .setKeyPair(KeyPair(Key.fromBase64(privateKey)))

        addresses.forEach {
            builder.addAddress(InetNetwork.parse(it))
        }

        dnsServers.forEach {
            builder.addDnsServer(it)
        }

        return builder.build()
    }

    fun getPeer(): Peer {
        val builder = Peer.Builder()
            .setPublicKey(Key.fromBase64(publicKey))
            .setEndpoint(InetEndpoint.parse(endpoint))

        allowedIps.forEach {
            builder.addAllowedIp(InetNetwork.parse(it))
        }

        presharedKey?.let {
            builder.setPresharedKey(Key.fromBase64(it))
        }

        return builder.build()
    }
}
*/
