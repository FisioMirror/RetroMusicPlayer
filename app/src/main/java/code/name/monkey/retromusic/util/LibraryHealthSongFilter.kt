package code.name.monkey.retromusic.util

import android.content.Context
import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.service.vault.isVaultContent
import java.io.File

internal fun filterPublicLibraryHealthSongs(
    songs: List<Song>,
    context: Context
): List<Song> = songs.filterNot { song ->
    try {
        song.isVaultContent(context) || isPrivateOrUnverifiable(context, song.data)
    } catch (_: Exception) {
        true
    }
}

private fun isPrivateOrUnverifiable(context: Context, path: String): Boolean {
    if (path.isBlank()) return true
    return try {
        val root = File(context.applicationContext.filesDir, "vault").canonicalFile
        val candidate = File(path).canonicalFile
        candidate.path.startsWith(root.path + File.separator)
    } catch (_: Exception) {
        true
    }
}
