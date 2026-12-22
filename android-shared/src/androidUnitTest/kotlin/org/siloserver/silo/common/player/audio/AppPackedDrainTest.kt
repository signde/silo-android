package org.siloserver.silo.common.player.audio

import android.media.AudioFormat
import android.media.AudioTrack
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutputProvider.OutputConfig
import androidx.media3.test.utils.FakeClock
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioTrack
import org.siloserver.silo.common.player.audio.iec61937.Iec61937Carrier
import org.siloserver.silo.common.player.audio.iec61937.ReferenceVectors
import org.siloserver.silo.common.player.audio.iec61937.TrueHdMatPacker
import java.nio.ByteBuffer
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], shadows = [ShortWriteTrack::class])
class AppPackedDrainTest {
    @Test
    fun retriesShortWritesWithoutRepackingOrLeakingTheTailAcrossASeek() {
        val input = ReferenceVectors.read("truehd_48k.thd")
        val size = ((input[0].toInt() and 15) * 256 + (input[1].toInt() and 255)) * 2
        val clock = FakeClock(1000L)
        val output = AppPackedAudioOutput(
            config = OutputConfig.Builder()
                .setEncoding(C.ENCODING_DOLBY_TRUEHD)
                .setSampleRate(48_000)
                .setAudioSessionId(7)
                .build(),
            packer = TrueHdMatPacker(),
            initialCarrier = Iec61937Carrier(192_000, 8),
            clock = clock,
            audioTrackFactory = { config, _, _ ->
                AudioTrack.Builder().setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(config.sampleRate).setChannelMask(config.channelMask).build(),
                ).setBufferSizeInBytes(config.bufferSize).build()
            },
        )
        try {
            ShortWriteTrack.bytes = 0
            assertTrue(output.write(ByteBuffer.wrap(input, 0, size), 1, 0))
            assertFalse(output.drainToEndOfStream())
            assertEquals(30720, ShortWriteTrack.bytes)
            assertTrue(output.drainToEndOfStream())
            assertTrue(output.drainToEndOfStream())
            assertEquals(61440, ShortWriteTrack.bytes)
            output.flush()
            assertTrue(output.write(ByteBuffer.wrap(input, 0, size), 1, 0))
            assertFalse(output.drainToEndOfStream())
            output.flush()
            assertTrue(output.drainToEndOfStream())
            assertEquals(92160, ShortWriteTrack.bytes)
        } finally {
            output.release()
        }
    }
}

@Implements(AudioTrack::class)
class ShortWriteTrack : ShadowAudioTrack() {
    @Implementation
    fun write(buffer: ByteBuffer, sizeInBytes: Int, writeMode: Int): Int {
        val count = minOf(sizeInBytes, 30720)
        buffer.position(buffer.position() + count)
        bytes += count
        return count
    }

    companion object {
        var bytes = 0
    }
}
