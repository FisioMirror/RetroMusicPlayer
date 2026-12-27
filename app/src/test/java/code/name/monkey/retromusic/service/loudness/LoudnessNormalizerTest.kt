package code.name.monkey.retromusic.service.loudness

import code.name.monkey.retromusic.service.loudness.LoudnessNormalizer.GainInfo
import code.name.monkey.retromusic.service.loudness.LoudnessNormalizer.Mode
import code.name.monkey.retromusic.service.loudness.LoudnessNormalizer.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessNormalizerTest {

    @Test
    fun parsesCommonGainFormats() {
        assertEquals(-6.54f, LoudnessNormalizer.parseGainDb("-6.54 dB")!!, 1e-4f)
        assertEquals(1.2f, LoudnessNormalizer.parseGainDb("+1,2 dB")!!, 1e-4f)
        assertEquals(-3f, LoudnessNormalizer.parseGainDb("-3")!!, 1e-4f)
        assertNull(LoudnessNormalizer.parseGainDb("abc"))
        assertNull(LoudnessNormalizer.parseGainDb("-200 dB"))
    }

    @Test
    fun r128IsShiftedToReplayGainReference() {
        // -2560 / 256 = -10 dB relativos a -23 LUFS → -5 dB relativos a -18 LUFS
        assertEquals(-5f, LoudnessNormalizer.parseR128("-2560")!!, 1e-4f)
    }

    @Test
    fun offModeIsUnity() {
        val d = LoudnessNormalizer.decide(GainInfo(trackGainDb = -8f), Mode.OFF, false, 0f)
        assertEquals(1f, d.factor, 0f)
        assertEquals(Source.NONE, d.source)
    }

    @Test
    fun trackGainAttenuates() {
        val d = LoudnessNormalizer.decide(GainInfo(trackGainDb = -6f), Mode.TRACK, false, 0f)
        assertEquals(0.501f, d.factor, 0.002f)
        assertEquals(Source.TRACK_TAG, d.source)
    }

    @Test
    fun smartUsesAlbumOnlyInAlbumContext() {
        val info = GainInfo(trackGainDb = -6f, albumGainDb = -3f)
        assertEquals(Source.ALBUM_TAG, LoudnessNormalizer.decide(info, Mode.SMART, true, 0f).source)
        assertEquals(Source.TRACK_TAG, LoudnessNormalizer.decide(info, Mode.SMART, false, 0f).source)
        assertEquals(Source.ALBUM_TAG, LoudnessNormalizer.decide(info, Mode.ALBUM, false, 0f).source)
    }

    @Test
    fun albumModeFallsBackToTrack() {
        val d = LoudnessNormalizer.decide(GainInfo(trackGainDb = -4f), Mode.ALBUM, true, 0f)
        assertEquals(Source.TRACK_TAG, d.source)
    }

    @Test
    fun clippingIsPreventedWithPeak() {
        val d = LoudnessNormalizer.decide(
            GainInfo(trackGainDb = -1f, trackPeak = 1.2f), Mode.TRACK, false, 0f
        )
        assertEquals(1f / 1.2f, d.factor, 1e-4f)
        assertTrue(d.clippingLimited)
    }

    @Test
    fun positiveGainNeverExceedsUnity() {
        val d = LoudnessNormalizer.decide(GainInfo(trackGainDb = 5f), Mode.TRACK, false, 0f)
        assertEquals(1f, d.factor, 0f)
    }

    @Test
    fun measuredLufsIsFallback() {
        // -10 LUFS medido → -8 dB para llegar a -18 LUFS
        val d = LoudnessNormalizer.decide(GainInfo(measuredLufs = -10f), Mode.TRACK, false, 0f)
        assertEquals(Source.MEASURED_LUFS, d.source)
        assertEquals(-8f, d.appliedGainDb, 1e-4f)
    }

    @Test
    fun untaggedTracksUseUntaggedPreamp() {
        val d = LoudnessNormalizer.decide(GainInfo.EMPTY, Mode.TRACK, false, 0f, untaggedPreampDb = -6f)
        assertEquals(0.501f, d.factor, 0.002f)
    }

    @Test
    fun albumContextNeedsNeighbourFromSameAlbum() {
        assertTrue(LoudnessNormalizer.isAlbumContext(5, 5, 9))
        assertTrue(LoudnessNormalizer.isAlbumContext(5, null, 5))
        assertFalse(LoudnessNormalizer.isAlbumContext(5, 3, 9))
        assertFalse(LoudnessNormalizer.isAlbumContext(-1, -1, -1))
    }
}
