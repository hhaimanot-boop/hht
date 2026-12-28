package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.RemoteDirectoryFetcher
import com.example.data.SettingsRepository
import com.example.data.StationDatabase
import com.example.data.StationRepository
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ZemaApplication : Application() {

    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var streamHttpClient: OkHttpClient
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var stationRepository: StationRepository
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        // General API / directory refresh client (generous for weak 2G/3G networks)
        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        // Dedicated weak-network resilient streaming client:
        // - 12s connect timeout survives slow mobile DNS/TLS handshakes
        // - 30s read timeout survives congested HLS/Icecast delays
        // - 20s HTTP/2 ping keeps mobile carrier NAT sockets alive
        // - infinite callTimeout for continuous radio/TV listening
        streamHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val db = StationDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        stationRepository = StationRepository(
            dao = db.stationDao(),
            settingsRepository = settingsRepository,
            remoteFetcher = RemoteDirectoryFetcher(okHttpClient),
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "zema_playback_channel"
    }
}
