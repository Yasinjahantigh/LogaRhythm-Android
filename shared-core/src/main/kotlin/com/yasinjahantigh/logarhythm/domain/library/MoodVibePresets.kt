package com.yasinjahantigh.logarhythm.domain.library

/**
 * Curated presets and strict tag-matching vocabulary for user-facing Mood & Vibe tags.
 * Community tags from external databases (e.g., MusicBrainz) are mapped strictly by exact
 * tag match — never guessed via local audio/text heuristics.
 */
object MoodVibePresets {

    val MOODS: List<String> = listOf(
        "Happy",
        "Sad",
        "Chill",
        "Energetic",
        "Melancholic",
        "Romantic",
        "Dark",
        "Uplifting",
        "Peaceful",
        "Nostalgic",
        "Angry",
        "Dreamy"
    )

    val VIBES: List<String> = listOf(
        "Late Night",
        "Workout",
        "Focus",
        "Road Trip",
        "Party",
        "Rainy Day",
        "Study",
        "Morning",
        "Acoustic",
        "Throwback",
        "Lo-Fi",
        "Driving"
    )

    private val MOOD_SYNONYMS: Map<String, String> = mapOf(
        "happy" to "Happy",
        "joyful" to "Happy",
        "cheerful" to "Happy",
        "upbeat" to "Uplifting",
        "uplifting" to "Uplifting",
        "euphoric" to "Uplifting",
        "sad" to "Sad",
        "depressing" to "Sad",
        "heartbreak" to "Sad",
        "melancholic" to "Melancholic",
        "melancholy" to "Melancholic",
        "bittersweet" to "Melancholic",
        "chill" to "Chill",
        "chillout" to "Chill",
        "mellow" to "Chill",
        "relaxed" to "Chill",
        "energetic" to "Energetic",
        "intense" to "Energetic",
        "hype" to "Energetic",
        "romantic" to "Romantic",
        "sensual" to "Romantic",
        "love" to "Romantic",
        "dark" to "Dark",
        "moody" to "Dark",
        "gloomy" to "Dark",
        "brooding" to "Dark",
        "peaceful" to "Peaceful",
        "calm" to "Peaceful",
        "ambient" to "Peaceful",
        "serene" to "Peaceful",
        "nostalgic" to "Nostalgic",
        "angry" to "Angry",
        "aggressive" to "Angry",
        "rage" to "Angry",
        "dreamy" to "Dreamy",
        "ethereal" to "Dreamy",
        "atmospheric" to "Dreamy"
    )

    private val VIBE_SYNONYMS: Map<String, String> = mapOf(
        "late night" to "Late Night",
        "night" to "Late Night",
        "midnight" to "Late Night",
        "afterhours" to "Late Night",
        "workout" to "Workout",
        "gym" to "Workout",
        "running" to "Workout",
        "focus" to "Focus",
        "concentration" to "Focus",
        "road trip" to "Road Trip",
        "roadtrip" to "Road Trip",
        "party" to "Party",
        "club" to "Party",
        "dance" to "Party",
        "rainy day" to "Rainy Day",
        "rainy" to "Rainy Day",
        "study" to "Study",
        "morning" to "Morning",
        "acoustic" to "Acoustic",
        "unplugged" to "Acoustic",
        "throwback" to "Throwback",
        "retro" to "Throwback",
        "lo-fi" to "Lo-Fi",
        "lofi" to "Lo-Fi",
        "driving" to "Driving"
    )

    fun extractFromCommunityTags(rawTags: Iterable<String>): Pair<String?, String?> {
        var matchedMood: String? = null
        var matchedVibe: String? = null
        for (raw in rawTags) {
            val norm = raw.trim().lowercase()
            if (matchedMood == null) matchedMood = MOOD_SYNONYMS[norm]
            if (matchedVibe == null) matchedVibe = VIBE_SYNONYMS[norm]
            if (matchedMood != null && matchedVibe != null) break
        }
        return matchedMood to matchedVibe
    }
}
