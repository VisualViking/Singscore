package com.visualviking.singscore

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ScoreNote(
    val letter: Char,
    val accidental: Int = 0,
    val upperOctave: Boolean = false
) {
    val displayName: String
        get() = letter.toString() + when (accidental) {
            1 -> "♯"
            -1 -> "♭"
            else -> ""
        }

    val pitchClass: Int
        get() = (when (letter.uppercaseChar()) {
            'C' -> 0
            'D' -> 2
            'E' -> 4
            'F' -> 5
            'G' -> 7
            'A' -> 9
            else -> 11
        } + accidental + 12) % 12
}

data class SongScore(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val key: String,
    val timeSignature: String,
    val noteEntry: String
) {
    val notes: List<ScoreNote>
        get() = NoteEntryParser.parse(noteEntry)
}

object NoteEntryParser {
    private val tokenPattern = Regex("(?i)^([a-g])([#b♯♭]?)$")

    /**
     * Notes are separated by spaces, commas, semicolons, or line breaks.
     * Uppercase letters are the upper octave; lowercase letters are the lower octave.
     * Accidentals may be entered as #/b or ♯/♭.
     */
    fun parse(input: String): List<ScoreNote> {
        return input.trim()
            .split(Regex("[\\s,;]+"))
            .mapNotNull { token ->
                val match = tokenPattern.matchEntire(token) ?: return@mapNotNull null
                val letter = match.groupValues[1][0]
                val accidental = when (match.groupValues[2]) {
                    "#", "♯" -> 1
                    "b", "♭" -> -1
                    else -> 0
                }
                ScoreNote(
                    letter = letter,
                    accidental = accidental,
                    upperOctave = letter.isUpperCase()
                )
            }
    }

    fun invalidTokens(input: String): List<String> {
        return input.trim()
            .split(Regex("[\\s,;]+"))
            .filter { it.isNotBlank() && !tokenPattern.matches(it) }
    }
}

class SongScoreStorage(context: Context) {
    private val preferences = context.getSharedPreferences("singscore_songs", Context.MODE_PRIVATE)

    fun load(): List<SongScore> {
        return runCatching {
            val array = JSONArray(preferences.getString("songs", "[]") ?: "[]")
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                SongScore(
                    id = item.optString("id", UUID.randomUUID().toString()),
                    title = item.optString("title"),
                    key = item.optString("key", "C"),
                    timeSignature = item.optString("timeSignature", "4/4"),
                    noteEntry = item.optString("noteEntry")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(song: SongScore) {
        val songs = load().filterNot { it.id == song.id } + song
        val array = JSONArray()
        songs.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("key", item.key)
                    .put("timeSignature", item.timeSignature)
                    .put("noteEntry", item.noteEntry)
            )
        }
        preferences.edit().putString("songs", array.toString()).apply()
    }

    fun delete(id: String) {
        val array = JSONArray()
        load().filterNot { it.id == id }.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("key", item.key)
                    .put("timeSignature", item.timeSignature)
                    .put("noteEntry", item.noteEntry)
            )
        }
        preferences.edit().putString("songs", array.toString()).apply()
    }
}
