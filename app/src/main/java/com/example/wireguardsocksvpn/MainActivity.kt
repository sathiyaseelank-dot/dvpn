package com.example.wireguardsocksvpn

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.*

// ... (keep the imports and class declaration)

class MainActivity : AppCompatActivity() {
    private lateinit var btnConnect: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvLog: TextView

    private val vpnIntent: Intent by lazy {
        Intent(this, VpnService::class.java)
    }

    // Create a BroadcastReceiver to get updates from the VPN service
    private val vpnUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "VPN_STATUS_UPDATE" -> {
                    val isConnected = intent.getBooleanExtra("isConnected", false)
                    val message = intent.getStringExtra("message")
                    message?.let { logMessage(it) }
                    updateUi(isConnected)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        btnConnect = findViewById(R.id.btnConnect)
        tvStatus = findViewById(R.id.tvStatus)
        tvLog = findViewById(R.id.tvLog)

        btnConnect.setOnClickListener {
            if (isVpnActive()) {
                stopVpn()
            } else {
                startVpn()
            }
        }

        updateUi(false)

        // Register the broadcast receiver
        val filter = IntentFilter().apply {
            addAction("VPN_STATUS_UPDATE")
        }
        registerReceiver(vpnUpdateReceiver, filter)
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(vpnUpdateReceiver)
    }

    private fun isVpnActive(): Boolean {
        val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return connectivityManager.activeNetwork?.let { network ->
            connectivityManager.getNetworkCapabilities(network)?.hasTransport(
                NetworkCapabilities.TRANSPORT_VPN
            ) ?: false
        } ?: false
    }

    private fun startVpn() {
        logMessage("Requesting VPN connection...")
        val intent = android.net.VpnService.prepare(this)
        if (intent != null) {
            startActivityForResult(intent, 0)
        } else {
            onActivityResult(0, RESULT_OK, null)
        }
    }

    private fun stopVpn() {
        logMessage("Stopping VPN...")
        stopService(vpnIntent)
        updateUi(false)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK) {
            logMessage("VPN permission granted, starting service...")
            startService(vpnIntent)
        } else {
            logMessage("VPN permission denied")
        }
    }

    private fun updateUi(isConnected: Boolean) {
        runOnUiThread {
            if (isConnected) {
                btnConnect.text = "Stop VPN"
                tvStatus.text = "Status: Connected (WireGuard)"
            } else {
                btnConnect.text = "Start VPN"
                tvStatus.text = "Status: Disconnected"
            }
        }
    }

    private fun logMessage(message: String) {
        runOnUiThread {
            Log.d("VPN", message)
            tvLog.text = "${tvLog.text}\n$message"
            // Auto-scroll to bottom
            val scrollView = findViewById<ScrollView>(R.id.svLog)
            scrollView?.post {
                scrollView.fullScroll(ScrollView.FOCUS_DOWN)
            }
        }
    }
}