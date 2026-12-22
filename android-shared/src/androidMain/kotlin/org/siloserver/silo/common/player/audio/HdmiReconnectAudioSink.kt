@file:OptIn(markerClass = [UnstableApi::class])

package org.siloserver.silo.common.player.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import android.util.Log
import java.nio.ByteBuffer

/** Retain queued audio while Fire OS reconnects HDMI during decoder startup. */
internal class HdmiReconnectAudioSink(
    sink: AudioSink,
    private val context: Context,
    private val outputProvider: CubeAudioOutputProvider? = null,
) : ForwardingAudioSink(sink) {
    @Volatile private var connected = true
    private var waitingSince = -1L
    private var deadTrackAt = -1L
    private var registered = true
    private var initializationFailureSince = -1L
    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                if (intent?.action == AudioManager.ACTION_HDMI_AUDIO_PLUG) {
                    connected = intent.getIntExtra(AudioManager.EXTRA_AUDIO_PLUG_STATE, 0) == 1
                }
            }
        }

    init {
        val sticky =
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(AudioManager.ACTION_HDMI_AUDIO_PLUG),
                ContextCompat.RECEIVER_EXPORTED,
            )
        if (sticky != null) receiver.onReceive(context, sticky)
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        if (deadTrackAt >= 0 && SystemClock.elapsedRealtime() - deadTrackAt < 750) return false
        if (!connected) {
            val now = SystemClock.elapsedRealtime()
            if (waitingSince == -1L) {
                waitingSince = now
                Log.i("SiloFEL", "Holding audio while HDMI reconnects")
            }
            if (now - waitingSince < 5000) return false
        } else if (waitingSince != -1L) {
            Log.i("SiloFEL", "HDMI reconnected; submitting queued audio")
            waitingSince = -1L
        }
        val initialPosition = buffer.position()
        return try {
            super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount).also { handled ->
                if (handled) initializationFailureSince = -1L
            }
        } catch (error: AudioSink.WriteException) {
            // Fire OS can invalidate the direct track before delivering HDMI_AUDIO_PLUG.
            val now = SystemClock.elapsedRealtime()
            val lossless = error.format.sampleMimeType in setOf(MimeTypes.AUDIO_TRUEHD, MimeTypes.AUDIO_DTS_HD)
            if (!lossless || error.errorCode != android.media.AudioTrack.ERROR_DEAD_OBJECT ||
                (deadTrackAt >= 0 && now - deadTrackAt < 5000)
            ) throw error
            deadTrackAt = now
            super.flush()
            buffer.position(initialPosition)
            Log.i("SiloFEL", "Reopening lossless output after HDMI invalidated AudioTrack")
            false
        } catch (error: AudioSink.InitializationException) {
            val mimeType = error.format.sampleMimeType
            if (mimeType != MimeTypes.AUDIO_TRUEHD && mimeType != MimeTypes.AUDIO_DTS_HD) throw error
            val now = SystemClock.elapsedRealtime()
            if (initializationFailureSince == -1L) {
                initializationFailureSince = now
                Log.i("SiloFEL", "Waiting for the previous lossless audio output to close")
            }
            if (now - initializationFailureSince >= 5000) throw error
            // Fire OS may keep the old direct output reserved after AudioTrack.release().
            // Retain this buffer until the fresh session can open, without restarting playback.
            false
        }
    }

    override fun flush() {
        initializationFailureSince = -1L
        if (outputProvider == null) {
            super.flush()
        } else {
            outputProvider.flushForSeek { super.flush() }
        }
    }

    override fun reset() {
        deadTrackAt = -1L
        initializationFailureSince = -1L
        waitingSince = -1L
        outputProvider?.releaseSavedOutput()
        super.reset()
    }

    override fun release() {
        try {
            super.release()
        } finally {
            if (registered) {
                context.unregisterReceiver(receiver)
                registered = false
            }
        }
    }
}
