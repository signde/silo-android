package org.siloserver.silo.common.player.video

import android.media.MediaCodec
import android.os.Build
import androidx.annotation.Keep
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.ForwardingMediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.SynchronousMediaCodecAdapter
import java.nio.ByteBuffer

/** The optional JNI library is only packaged with the TV fork. */
@Keep
@UnstableApi
internal object FireTvFel {
    private val loaded by lazy {
        val supportedDevice = Build.MODEL == "AFTGAZL" || Build.DEVICE == "jarvis2"
        supportedDevice && runCatching { System.loadLibrary("silofel") }.isSuccess
    }

    fun available() = loaded && nativeAvailable()

    fun handles(format: Format): Boolean {
        val codecs = format.codecs ?: return false
        return format.drmInitData == null && format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION &&
            (codecs.startsWith("dvhe.07.") || codecs.startsWith("dvh1.07.")) && available()
    }

    external fun nativeAvailable(): Boolean
    external fun nativeCreate(width: Int, height: Int): Long
    external fun nativePrepare(handle: Long, data: ByteBuffer, offset: Int, size: Int, levels: IntArray?): Int
    external fun nativeCommit(handle: Long, pts: Long): Int
    external fun nativeFlush(handle: Long)
    external fun nativeClose(handle: Long)
}

@UnstableApi
internal class FelAdapterFactory(private val delegate: MediaCodecAdapter.Factory) : MediaCodecAdapter.Factory {
    override fun createAdapter(configuration: MediaCodecAdapter.Configuration): MediaCodecAdapter {
        if (!FireTvFel.handles(configuration.format)) return delegate.createAdapter(configuration)
        check(configuration.codecInfo.mimeType == MimeTypes.VIDEO_DOLBY_VISION)
        val adapter = SynchronousMediaCodecAdapter.Factory().createAdapter(configuration)
        try {
            return FelAdapter(adapter, FireTvFel.nativeCreate(configuration.format.width, configuration.format.height))
        } catch (failure: Throwable) {
            adapter.release()
            throw failure
        }
    }
}

@UnstableApi
private class FelAdapter(delegate: MediaCodecAdapter, private var handle: Long) : ForwardingMediaCodecAdapter(delegate) {
    @Synchronized
    override fun queueInputBuffer(index: Int, offset: Int, size: Int, presentationTimeUs: Long, flags: Int) {
        val sample = size > 0 && flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
        try {
            val bytes = if (sample) {
                FireTvFel.nativePrepare(handle, checkNotNull(getInputBuffer(index)), offset, size, null)
            } else size
            super.queueInputBuffer(index, offset, bytes, presentationTimeUs, flags)
            // Pair the enhancement frame only after the base frame entered the decoder.
            if (sample) FireTvFel.nativeCommit(handle, presentationTimeUs)
        } catch (failure: Exception) {
            FireTvFel.nativeFlush(handle)
            throw failure
        }
    }

    @Synchronized
    override fun flush() {
        super.flush()
        FireTvFel.nativeFlush(handle)
    }

    @Synchronized
    override fun release() {
        try {
            super.release()
        } finally {
            if (handle != 0L) FireTvFel.nativeClose(handle)
            handle = 0L
        }
    }
}
