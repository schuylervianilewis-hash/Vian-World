package com.example.core

import android.appwidget.AppWidgetHost
import android.content.Context

/**
 * Process-local AppWidgetHost ownership. The host listens only while at least one selected
 * page has acquired it; independent page consumers cannot stop one another's widget updates.
 */
object AppWidgetHelper {
    const val HOST_ID = 10001
    private val lock = Any()
    private val activeConsumers = linkedSetOf<String>()
    private var isListening = false
    private var _host: AppWidgetHost? = null

    @Synchronized
    fun getHost(context: Context): AppWidgetHost {
        if (_host == null) _host = AppWidgetHost(context.applicationContext, HOST_ID)
        return _host!!
    }

    fun acquireListening(context: Context, consumerTag: String) {
        if (consumerTag.isBlank()) return
        synchronized(lock) {
            activeConsumers.add(consumerTag)
            if (!isListening && activeConsumers.isNotEmpty()) {
                try {
                    getHost(context).startListening()
                    isListening = true
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun releaseListening(consumerTag: String) {
        if (consumerTag.isBlank()) return
        synchronized(lock) {
            activeConsumers.remove(consumerTag)
            if (activeConsumers.isEmpty() && isListening) {
                try {
                    _host?.stopListening()
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isListening = false
                }
            }
        }
    }

    /** Legacy token retained for older callers; page-owned consumers remain independent. */
    fun startListening(context: Context) = acquireListening(context, "legacy")
    fun stopListening() = releaseListening("legacy")
}
