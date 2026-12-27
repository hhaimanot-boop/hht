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

        // General API / directory refresh client
        okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        // Dedicated continuous live-streaming client:
        // - 8s connect timeout so dead mirrors fail promptly
        // - 20s read timeout so slow live servers do not drop mid-stream
        // - infinite callTimeout for continuous radio/TV playback
        streamHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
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
