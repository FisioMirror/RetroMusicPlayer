package code.name.monkey.retromusic.service.vault

import android.app.Application
import android.content.Context
import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.util.ScrobbleKeyProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class VaultSongPresentationTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        ScrobbleKeyProvider(context).clear()
    }

    @Test
    fun vaultSongUsesGenericPresentationWithoutOptIn() {
        val song = vaultSong()
        val presented = song.forExternalPresentation(context)

        assertNotEquals("Secret title", presented.title)
        assertNotEquals("Secret artist", presented.artistName)
        assertEquals("", presented.data)
        assertEquals(-1L, presented.albumId)
    }

    @Test
    fun syntheticVaultIdIsProtectedEvenWhenParcelableTypeIsLost() {
        val song = Song(
            id = VaultSong.syntheticIdFor(7),
            title = "Secret title",
            trackNumber = 1,
            year = 2024,
            duration = 1000,
            data = "/private/blob",
            dateModified = 1,
            albumId = 9,
            albumName = "Secret album",
            artistId = 2,
            artistName = "Secret artist",
            composer = "",
            albumArtist = ""
        )

        val presented = song.forExternalPresentation(context)
        assertNotEquals("Secret title", presented.title)
        assertEquals("", presented.data)
    }

    @Test
    fun publicSongKeepsItsPresentation() {
        val song = Song(
            id = 1,
            title = "Public title",
            trackNumber = 1,
            year = 2024,
            duration = 1000,
            data = "/public/song.mp3",
            dateModified = 1,
            albumId = 9,
            albumName = "Public album",
            artistId = 2,
            artistName = "Public artist",
            composer = "",
            albumArtist = ""
        )
        assertSame(song, song.forExternalPresentation(context))
    }

    private fun vaultSong() = VaultSong(
        vaultItemId = 7,
        id = VaultSong.syntheticIdFor(7),
        title = "Secret title",
        blobPath = "/private/blob",
        duration = 1000,
        dateModified = 1,
        albumName = "Secret album",
        artistName = "Secret artist"
    )
}
