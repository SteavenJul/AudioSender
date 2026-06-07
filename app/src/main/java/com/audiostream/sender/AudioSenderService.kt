package com.audiostream.sender

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket

class AudioSenderService : Service() {
    companion object {
        private const val TAG = "AudioSender"
        private const val PORT = 9999
        private const val CHANNEL_ID = "sender_channel"
        private const val NOTIF_ID = 1
        const val SAMPLE_RATE = 44100
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_STEREO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    private var isRunning = false
    private var serverSocket: ServerSocket? = null
    private var audioRecord: AudioRecord? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildNotification())
        isRunning = true
        startServer()
        return START_STICKY
    }

    private fun startServer() {
        Thread {
            try {
                serverSocket = ServerSocket(PORT)
                Log.d(TAG, "Server started on port $PORT")
                while (isRunning) {
                    val client = serverSocket!!.accept()
                    Log.d(TAG, "Receiver connected: ${client.inetAddress}")
                    handleClient(client)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Server error: ${e.message}")
            }
        }.start()
    }

    private fun handleClient(socket: Socket) {
        Thread {
            try {
                socket.tcpNoDelay = true
                socket.setSendBufferSize(8192)
                val out = DataOutputStream(socket.getOutputStream())
                val bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT) * 2
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, bufferSize
                )
                val buffer = ByteArray(bufferSize)
                audioRecord?.startRecording()
                while (isRunning && socket.isConnected) {
                    val bytesRead = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (bytesRead > 0) {
                        out.writeInt(bytesRead)
                        out.write(buffer, 0, bytesRead)
                        out.flush()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Client error: ${e.message}")
            } finally {
                audioRecord?.stop()
                audioRecord?.release()
                socket.close()
            }
        }.start()
    }

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Audio Sender", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Audio Sender Active")
            .setContentText("Streaming to Oppo A52...")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        audioRecord?.stop()
        audioRecord?.release()
        serverSocket?.close()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
