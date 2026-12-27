package code.name.monkey.retromusic.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleCleanerTest {
    @Test
    fun removesKnownTrailingAndBracketedNoise() {
        assertEquals(
            "Canción real",
            TitleCleaner.clean("Canción real (Official Video)")
        )
        assertEquals(
            "Canción real",
            TitleCleaner.clean("Canción real [320K]")
        )
        assertEquals(
            "Canción real",
            TitleCleaner.clean("Canción real HD")
        )
    }

    @Test
    fun preservesLegitimateParenthesesAndEmptyInput() {
        assertEquals("", TitleCleaner.clean(""))
        assertEquals(
            "Canción (en vivo)",
            TitleCleaner.clean("Canción (en vivo)")
        )
    }

    @Test
    fun removesMultipleNestedMarkersIteratively() {
        assertEquals(
            "Tema",
            TitleCleaner.clean("Tema (Official Video) [HD]")
        )
        assertEquals(
            "Tema",
            TitleCleaner.clean("Tema [Lyric Video] (Official Audio) [4K]")
        )
    }

    @Test
    fun removesDashAndPipeSeparatedNoiseCaseInsensitive() {
        assertEquals("Tema", TitleCleaner.clean("Tema - Official Video"))
        assertEquals("Tema", TitleCleaner.clean("Tema | Lyric Video"))
        assertEquals("Tema", TitleCleaner.clean("Tema – videoclip oficial"))
        assertEquals("Tema", TitleCleaner.clean("Tema (OFFICIAL MUSIC VIDEO)"))
    }

    @Test
    fun removesTechnicalSuffixesOnlyWhenUnambiguous() {
        assertEquals("Tema", TitleCleaner.clean("Tema 320kbps"))
        assertEquals("Tema", TitleCleaner.clean("Tema 128 kbps"))
        assertEquals("Tema", TitleCleaner.clean("Tema 320K"))
        assertEquals("Tema", TitleCleaner.clean("Tema HQ"))
        // Sin separador ni paréntesis, palabras legítimas se conservan.
        assertEquals("Mi Audio", TitleCleaner.clean("Mi Audio"))
        assertEquals("La Letra", TitleCleaner.clean("La Letra"))
        assertEquals("Tema (Remix)", TitleCleaner.clean("Tema (Remix)"))
    }

    @Test
    fun collapsesSpacesAndTrimsDanglingSeparators() {
        assertEquals("Tema real", TitleCleaner.clean("  Tema   real  HD  "))
        assertEquals("Tema", TitleCleaner.clean("Tema - "))
        assertEquals("Tema", TitleCleaner.clean("Tema |"))
    }

    @Test
    fun neverReturnsBlankWhenTitleIsOnlyANoiseMarker() {
        assertEquals("(Official Video)", TitleCleaner.clean("(Official Video)"))
        assertEquals("HD", TitleCleaner.clean("HD"))
        assertEquals("", TitleCleaner.clean("   "))
    }
}
