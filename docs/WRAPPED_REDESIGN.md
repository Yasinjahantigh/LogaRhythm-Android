# Nowruz Wrapped — Final Design ("تختِ جمشید · Persepolis")

This document records the final implemented design of Nowruz Wrapped in LogaRhythm, replacing the earlier dark-gradient and bold-poster iterations.

## 1. Visual Identity
- **Concept:** Minimal, architectural, museum-grade **Persepolis (تختِ جمشید)** aesthetic with Vernal Equinox night/day duality.
- **Palette (`WrappedTheme.kt`):**
  - `Obsidian` (`#141311`) & `Basalt` (`#100F0D`) — dark carved-stone chapters
  - `Travertine` (`#EFEADF`) — daylight contrast chapters (Minutes, Top 5 Artists, Top Album, Day Poster)
  - `Gold` (`#D6B36E`) / `GoldDark` (`#8F6E2E`) — Achaemenid burnished accent
  - `Lapis` (`#8FA8C6`) / `LapisDark` (`#405D7C`) — muted mineral secondary
  - `Copper` (`#C8957E`) — tertiary act dot accent
- **Typography:** Clean `Vazirmatn` (Light numerals + Medium/SemiBold labels) for Persian and `Space Grotesk` for Latin.
- **Motifs (`WrappedMotifs.kt`):**
  - Rotating 12-petal **Persepolis Lotus Rosette** (`drawPersepolisLotus`) echoing the 12 solar months.
  - Whisper-thin **stepped Achaemenid merlon** horizontal rules (`MerlonHairlineBorder`).
  - Centered 3-diamond **cuneiform-inspired dividers** (`CuneiformDiamondDivider`).
  - Minimal 24-hour **orbital astrolabe** (`drawMinimalAstrolabe`).

## 2. Deterministic Storytelling Engine (`WrappedStoryteller.kt`)
Replaces runtime AI with zero-latency, offline, privacy-preserving deterministic branching:
- **Verified Saadi Shirazi verses (`ganjoor.net`):**
  - Opening (Ghazal 313): `برآمد بادِ صبح و بویِ نوروز / به کامِ دوستان و بختِ پیروز`
  - Closing Poster (Ghazal 313): `مبارک بادت این سال و همه سال · همایون بادت این روز و همه روز`
  - Artist Loyalty Easter egg ≥40% (Ghazal 11): `روی خوش و آواز خوش دارند هر یک لذتی`
- Branches across volume tiers, repeat vs discovery ratio, dominant vs steady season, 6 hour-of-day bands, weekend vs workday peak, first-track == top-track coincidence, obsession day, album completion rate, completion/skip habits, 3-act musical evolution, and combinatorial archetype × secondary-trait portraits (FA & EN).

## 3. All 14 Chapters (`WrappedChapters.kt` + `WrappedScreen.kt`)
1. Opening (`۱۴۰۵` + Lotus + Saadi Ghazal 313)
2. First Track of the Year (exact date/time)
3. Total Minutes (Travertine daylight + diamond divider + scale & diversity)
4. 4 Seasons & Season Anthems (12 slender bars + 2×2 season anthem cards)
5. 24h Astrolabe & Peak Weekday
6. Top 5 Artists (Travertine daylight + share %)
7. Interactive Mini-Guess → Top Artist Reveal (pauses auto-advance until answered)
8. Top Song Vinyl + Obsession Day (pauses spin when muted)
9. Top 5 Songs (clickable live preview in soundtrack bar)
10. Top Album (Travertine daylight + completion %)
11. Habits & 52-Week Heatmap
12. Musical Journey in 3 Acts
13. Personality Aura + Community Rank
14. Collector Poster (live Day/Night Travertine/Basalt toggle + Share/Save + Lotus corner seal)

Plus floating bottom **SoundtrackPill** driving smooth ExoPlayer crossfades (`WrappedViewModel.playContextTrack`).
