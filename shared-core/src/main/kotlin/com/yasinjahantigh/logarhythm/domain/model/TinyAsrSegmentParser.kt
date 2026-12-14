package com.yasinjahantigh.logarhythm.domain.model

import org.json.JSONArray

/**
 * Parses the JSON array the tinyasr native engine returns into typed [NativeSegment]s.
 *
 * The C API (`tinyasr_file_next`, API version 8) yields one JSON array per processed piece:
 * `[{"text":"...","start":0.0,"end":1.5}, ...]`, where `start`/`end` are seconds. Pieces must
 * be concatenated, which is why the parser appends to an existing list.
 *
 * Malformed entries are skipped rather than failing the whole transcription: a single bad
 * segment must not discard the rest of the song.
 */
object TinyAsrSegmentParser {

    /**
     * Appends the segments found in [json] to [target] and returns [target].
     *
     * Returns [target] unchanged when [json] is blank or is not a JSON array (the native
     * bridge uses a plain message to report load failures).
     */
    fun parse(json: String, target: MutableList<NativeSegment> = ArrayList()): MutableList<NativeSegment> {
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) return target
        val array = JSONArray(trimmed)
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val text = obj.optString("text").trim()
            if (text.isEmpty()) continue
            val start = obj.optDouble("start", -1.0)
            val end = obj.optDouble("end", -1.0)
            if (start < 0.0 || end < start) continue
            target.add(NativeSegment(text, start, end))
        }
        return target
    }

    /** Convenience wrapper returning the parsed segments as a list. */
    fun parseAll(json: String): List<NativeSegment> = parse(json, ArrayList())
}
