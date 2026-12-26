package org.fossify.messages.services

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import org.fossify.messages.extensions.config

/**
 * Hold volume up for 2 seconds to hear the latest text.
 *
 * It only watches the volume up key, and only while a text that hasn't been read aloud yet
 * arrived in the last 2 minutes; otherwise the key works as usual. A short press still raises the volume.
 */
class VolumeKeyService : AccessibilityService() {

    companion object {
        private const val HOLD_MS = 2000L
        private const val MESSAGE_FRESH_MS = 2 * 60 * 1000L // the key reads for 2 minutes after a text
    }

    private val handler = Handler(Looper.getMainLooper())
    private var holding = false
    private var fired = false

    private val readNow = Runnable {
        fired = true
        val config = config
        val sender = config.readAloudLastSender
        val body = config.readAloudLastBody
        config.readAloudLastTime = 0L // read once
        config.readAloudLastSender = ""
        config.readAloudLastBody = ""
        val intent = Intent(this, ReadAloudService::class.java).apply {
            action = ReadAloudService.ACTION_SPEAK
            putExtra(ReadAloudService.EXTRA_SENDER, sender)
            putExtra(ReadAloudService.EXTRA_BODY, body)
        }
        try {
            startForegroundService(intent)
        } catch (_: Exception) {
        }
    }

    private fun hasFreshMessage(): Boolean {
        val config = config
        if (!config.readAloudVolumeHold) return false
        val time = config.readAloudLastTime
        return time > 0 && System.currentTimeMillis() - time < MESSAGE_FRESH_MS
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) return holding // swallow auto-repeats while we're timing
                if (!hasFreshMessage()) return false
                holding = true
                fired = false
                handler.postDelayed(readNow, HOLD_MS)
                return true
            }
            KeyEvent.ACTION_UP -> {
                if (!holding) return false
                holding = false
                handler.removeCallbacks(readNow)
                if (!fired) {
                    // A short press: raise the volume as the key normally would.
                    val audio = getSystemService(AUDIO_SERVICE) as AudioManager
                    audio.adjustSuggestedStreamVolume(
                        AudioManager.ADJUST_RAISE,
                        AudioManager.USE_DEFAULT_STREAM_TYPE,
                        AudioManager.FLAG_SHOW_UI
                    )
                }
                return true
            }
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        handler.removeCallbacks(readNow)
        holding = false
    }
}
