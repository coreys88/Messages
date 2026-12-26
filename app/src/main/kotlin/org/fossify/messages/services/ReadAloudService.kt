package org.fossify.messages.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.KeyEvent
import android.widget.Toast
import org.fossify.messages.R
import org.fossify.messages.extensions.config

/**
 * Reads messages aloud with the phone's offline text-to-speech voice.
 *
 * - [ACTION_SPEAK]: the "Read aloud" button on a message notification (works from the lock screen).
 * - [ACTION_ARM]: after a new message, while headphones or a car are connected and no music is
 *   playing, the play/pause button reads the message for [ARM_MINUTES] minutes.
 */
class ReadAloudService : Service() {

    companion object {
        const val ACTION_SPEAK = "org.fossify.messages.READ_ALOUD"
        const val ACTION_ARM = "org.fossify.messages.READ_ALOUD_ARM"
        const val EXTRA_SENDER = "read_aloud_sender"
        const val EXTRA_BODY = "read_aloud_body"
        private const val CHANNEL_ID = "read_aloud"
        private const val NOTIFICATION_ID = 7213
        private const val ARM_MINUTES = 10L

        /** Called for each new message: gets the headset button ready if the setting is on. */
        fun onMessageReceived(context: Context, sender: String, body: String) {
            val config = context.config
            if (config.readAloudVolumeHold) {
                config.readAloudLastSender = sender
                config.readAloudLastBody = body
                config.readAloudLastTime = System.currentTimeMillis()
            }
            if (!config.readAloudHeadsetButton) return
            val audio = context.getSystemService(AUDIO_SERVICE) as AudioManager
            if (audio.isMusicActive || !hasHeadsetOrCar(audio)) return
            val intent = Intent(context, ReadAloudService::class.java).apply {
                action = ACTION_ARM
                putExtra(EXTRA_SENDER, sender)
                putExtra(EXTRA_BODY, body)
            }
            try {
                context.startForegroundService(intent)
            } catch (_: Exception) {
                // Android refused to start it from the background; the notification button still works.
            }
        }

        private fun hasHeadsetOrCar(audio: AudioManager) =
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type in setOf(
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                )
            }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingText: String? = null
    private var session: MediaSession? = null
    private var armedText: String? = null
    private var focusRequest: AudioFocusRequest? = null
    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val stopArmed = Runnable { if (!isSpeaking()) stopSelf() else armedText = null }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        val sender = intent?.getStringExtra(EXTRA_SENDER).orEmpty()
        val body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        val text = spokenText(sender, body)
        when (intent?.action) {
            ACTION_SPEAK -> speak(text)
            ACTION_ARM -> arm(text)
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun spokenText(sender: String, body: String) =
        if (sender.isBlank()) body else getString(R.string.read_aloud_spoken, sender, body)

    private fun goForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.read_aloud), NotificationManager.IMPORTANCE_MIN)
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_messenger)
            .setContentTitle(getString(R.string.read_aloud))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // --- Speaking ---

    private fun speak(text: String) {
        if (text.isBlank()) { finishIfIdle(); return }
        val engine = tts
        if (engine != null && ttsReady) {
            say(engine, text)
            return
        }
        pendingText = text
        if (engine != null) return // still starting up
        handler.removeCallbacks(giveUp)
        handler.postDelayed(giveUp, 60_000)
        // Android may answer before the constructor returns, so handle the answer on the next loop.
        tts = TextToSpeech(applicationContext) { status -> handler.post { onTtsReady(status) } }
    }

    /** Never stay stuck: if the voice hasn't started within a minute, stop (a long message still finishes). */
    private val giveUp: Runnable = object : Runnable {
        override fun run() {
            if (tts?.isSpeaking == true) {
                handler.postDelayed(this, 60_000)
                return
            }
            pendingText = null
            armedText = null
            stopSelf()
        }
    }

    private fun onTtsReady(status: Int) {
        run {
            val t = tts ?: return
            if (status != TextToSpeech.SUCCESS || t.engines.isEmpty()) {
                Toast.makeText(this, R.string.read_aloud_no_voice, Toast.LENGTH_LONG).show()
                pendingText = null
                stopSelf()
                return
            }
            ttsReady = true
            t.setAudioAttributes(speechAttributes)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) = handler.post { doneSpeaking() }.let { }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = handler.post { doneSpeaking() }.let { }
            })
            pendingText?.let { say(t, it) }
            pendingText = null
        }
    }

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private fun say(engine: TextToSpeech, text: String) {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(speechAttributes)
            .build()
        focusRequest = request
        audio.requestAudioFocus(request)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "message")
    }

    private fun isSpeaking() = tts?.isSpeaking == true || pendingText != null

    private fun doneSpeaking() {
        focusRequest?.let { audio.abandonAudioFocusRequest(it) }
        focusRequest = null
        finishIfIdle()
    }

    private fun finishIfIdle() {
        if (armedText == null && !isSpeaking()) {
            handler.removeCallbacks(giveUp)
            stopSelf()
        }
    }

    // --- Headset / car play button ---

    private fun arm(text: String) {
        armedText = text
        val s = session ?: MediaSession(this, "ReadAloud").also { session = it }
        s.setCallback(object : MediaSession.Callback() {
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                if (event?.action == KeyEvent.ACTION_UP) onPlayPressed()
                return true
            }

            override fun onPlay() = onPlayPressed()
            override fun onPause() = onPlayPressed()
        })
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE)
                .setState(PlaybackState.STATE_PAUSED, 0, 1f)
                .build()
        )
        s.isActive = true
        // Android sends the play button to the app that played sound last, so play a moment of silence.
        playSilence()
        handler.removeCallbacks(stopArmed)
        handler.postDelayed(stopArmed, ARM_MINUTES * 60_000)
    }

    private fun onPlayPressed() {
        val text = armedText ?: return
        armedText = null
        handler.removeCallbacks(stopArmed)
        speak(text)
    }

    private fun playSilence() {
        try {
            val rate = 8000
            val samples = ShortArray(rate / 4) // a quarter second
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            handler.postDelayed({ track.release() }, 1000)
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        focusRequest?.let { audio.abandonAudioFocusRequest(it) }
        session?.release()
        session = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
