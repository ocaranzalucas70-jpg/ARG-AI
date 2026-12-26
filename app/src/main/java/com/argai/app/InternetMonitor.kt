
package com.argai.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper

object InternetMonitor {

    enum class ConnectionType {
        WIFI,
        MOBILE,
        ETHERNET,
        OTHER,
        NONE
    }

    data class NetworkStatus(
        val connected: Boolean,
        val validated: Boolean,
        val type: ConnectionType
    )

    fun interface Listener {
        fun onNetworkChanged(status: NetworkStatus)
    }

    private var connectivityManager: ConnectivityManager? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var listener: Listener? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Comprueba el estado actual de Internet.
     */
    @Suppress("DEPRECATION")
    fun getStatus(context: Context): NetworkStatus {

        val manager = context.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

            val network = manager.activeNetwork
                ?: return NetworkStatus(
                    false,
                    false,
                    ConnectionType.NONE
                )

            val capabilities =
                manager.getNetworkCapabilities(network)
                    ?: return NetworkStatus(
                        false,
                        false,
                        ConnectionType.NONE
                    )

            val connected = capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            )

            val validated = capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_VALIDATED
            )

            val type = when {
                capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                ) -> ConnectionType.WIFI

                capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_CELLULAR
                ) -> ConnectionType.MOBILE

                capabilities.hasTransport(
                    NetworkCapabilities.TRANSPORT_ETHERNET
                ) -> ConnectionType.ETHERNET

                connected -> ConnectionType.OTHER

                else -> ConnectionType.NONE
            }

            return NetworkStatus(
                connected = connected,
                validated = validated,
                type = type
            )
        }

        val networkInfo = manager.activeNetworkInfo
        val connected = networkInfo?.isConnected == true

        val type = when (networkInfo?.type) {
            ConnectivityManager.TYPE_WIFI -> ConnectionType.WIFI
            ConnectivityManager.TYPE_MOBILE -> ConnectionType.MOBILE
            ConnectivityManager.TYPE_ETHERNET -> ConnectionType.ETHERNET
            else -> if (connected) {
                ConnectionType.OTHER
            } else {
                ConnectionType.NONE
            }
        }

        return NetworkStatus(
            connected = connected,
            validated = connected,
            type = type
        )
    }

    /**
     * Comienza a escuchar cambios de conectividad.
     */
    @Synchronized
    fun start(
        context: Context,
        networkListener: Listener
    ) {
        stop()

        val appContext = context.applicationContext

        connectivityManager = appContext.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        listener = networkListener

        val networkCallback =
            object : ConnectivityManager.NetworkCallback() {

                override fun onAvailable(network: Network) {
                    publish(appContext)
                }

                override fun onLost(network: Network) {
                    publish(appContext)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities
                ) {
                    publish(appContext)
                }
            }

        callback = networkCallback

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager?.registerDefaultNetworkCallback(
                    networkCallback
                )
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET
                    )
                    .build()

                connectivityManager?.registerNetworkCallback(
                    request,
                    networkCallback
                )
            }

            publish(appContext)

        } catch (e: Exception) {
            callback = null
            listener = null
            connectivityManager = null
        }
    }

    private fun publish(context: Context) {
        mainHandler.post {
            val status = getStatus(context)
            listener?.onNetworkChanged(status)
        }
    }

    /**
     * Detiene el monitor.
     */
    @Synchronized
    fun stop() {
        val manager = connectivityManager
        val networkCallback = callback

        if (manager != null && networkCallback != null) {
            try {
                manager.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
            }
        }

        callback = null
        connectivityManager = null
        listener = null
    }
}
