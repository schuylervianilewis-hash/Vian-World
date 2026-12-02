package com.example.core

import android.appwidget.AppWidgetHost
import android.content.Context

object AppWidgetHelper {
    const val HOST_ID = 10001
    private val lock = Any()
    private var _host: AppWidgetHost? = null
    private var listeningOwners = 0

    fun getHost(context: Context): AppWidgetHost = synchronized(lock) {
        _host ?: AppWidgetHost(context.applicationContext, HOST_ID).also { _host = it }
    }

    fun startListening(context: Context) {
        synchronized(lock) {
            val host = getHost(context)
            if (listeningOwners == 0) {
                try {
                    host.startListening()
                } catch (e: Exception) {
                    e.printStackTrace()
                    return
                }
            }
            listeningOwners++
        }
    }

    fun stopListening() {
        synchronized(lock) {
            if (listeningOwners <= 0) return
            listeningOwners--
            if (listeningOwners == 0) {
                try {
                    _host?.stopListening()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    internal fun activeListeningOwnerCount(): Int = synchronized(lock) { listeningOwners }
}
