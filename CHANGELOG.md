# Changelog

All notable releases of **TwiMusic** are documented in this file.

## [Unreleased]

### Added
- **Crossfade**: Ported Metrolist's dual-player crossfade engine with quintic smootherstep gain curves, configurable 1–15s duration, and optional gapless same-album playback under **Settings → Player**.
- **Queue Lyrics Preloading**: Added configurable upcoming queue lyrics preloading (0–10 tracks, default 1) under **Settings → Lyrics**, with a 75% progress trigger option when preloading 1 track and a Wi-Fi-only toggle (enabled by default).

### Fixed
- **Lyrics**: Added per-word romanization sync for word-synced Japanese lyrics using contextual Kuromoji tokenization mapped onto individual `KaraokeSyllable` timings.
- **Player**: Fixed double-tapping Wide/Fullscreen artwork opening and immediately closing lyrics instead of liking the track.
- **Pre-cache / Downloads**: Fixed pre-caching/downloading songs not saving cover art and lyrics offline; added optional toggles (**Save cover art when caching** and **Save lyrics when caching**, both enabled by default) under **Settings → Cache**.

## [1.3.6.2] - 2026-12-02

### Added
- **Incognito Mode & Quick Toggle**:
  - Added an Incognito mode option and a Navigation Rail quick-toggle setting under **Settings → Database** that disables search history, YouTube Music playback reporting, and local database history/playtime persistence.
  - Always displays the Navigation Rail quick toggle while Incognito mode is active (hiding again when tapped to disable if the persistent toggle is off).
  - Automatically disables Discord Rich Presence and switches the app color palette to monochrome when manually enabled with nothing playing, with toggles for both under **Settings → Database**.
  - Added an **Enable incognito in room** option (enabled by default) in **Listen Together** settings.
  - Long-pressing quick toggles (Listen Together, Incognito, Discord RPC) in the Navigation Rail opens their respective settings section.
- **Lyrics Translation, Romanization & Credits**:
  - Restored and enabled translated (`{tr:...}`, `x-translation`, `LyricsPlus`, and Google Translate auto-translation) and transliterated/romanized (`{roman:...}`, `x-roman`, Japanese/Korean/Chinese/Cyrillic/Hindi/Punjabi) lyrics across Accompanist and Classic modes, placing whole-line romanization directly below the main lyrics with softened contrast.
  - Added lyrics writer and provider credits footer at the bottom of the lyrics view (Metrolist style).
- **Pull-to-Refresh**: Added pull-down-to-refresh across refreshable screens (`Home`, `Discover`, `Artist`, `Album`, `Playlist`, `Moods`, `New Releases`, `Piped Playlists`, and `Search Results`), using Material 3 Expressive `LoadingIndicator` in Expressive mode and standard Material 3 `Indicator` in Classic mode.
- **App Icon & Notifications**: Replaced the Headphones app icon (foreground, background, and monochrome) and updated player/service notifications to use the selected app icon's monochrome themed drawable.

### Fixed
- **Lyrics**:
  - Fixed lyrics getting stuck on a deactivated first line when toggling the lyrics overlay rapidly.
  - Fixed active lyrics drifting progressively upward during overlapping active and background vocal lines by returning `0f` settled height for hidden top-level accompaniment lines and preserving the active follow anchor across post-scroll height collapses.
  - Fixed crashes on cached Japanese lyrics by keeping Kuromoji dictionary/tokenizer classes in release builds and guarding romanization/translation failures.
  - Reduced GPU/CPU frame drops on Exynos, Mali, Adreno, and MediaTek hardware by quantizing live `BlurEffect` and `LyricsReveal` blur steps, widening legacy pre-blur tile buckets, skipping blur on transparent lines, and fast-pathing cached text rasters.
- **Dynamic Colors**: Detected black-and-white / monochrome cover art in dynamic Material You extraction so grayscale artwork uses a true monochrome palette instead of tinting red.
- **Settings**:
  - Fixed duplicate back button in **Settings → Listen Together** while keeping it when opened from the quick-access button.
  - Added missing `Cover morph transitions` entry to Settings Search and fixed the search field cursor overlapping the placeholder text.
- **MIUI Android 10**: Disabled OS Force Dark override so the Play/Pause button label stays crisp and dark against bright accent buttons instead of turning white or blending into the button background.
- **Bleed Canvas Style**: Matched Bleed's canvas requirements to Wide/Fullscreen so square animated artwork plays inside the square cover box when "Canvas style for covers without canvas" is disabled.
- **Listen Together**:
  - Disabled touch interaction on the `Squiggly` and `TaperedWave` seekbars, swipe-to-skip gestures, and queue edits/reordering for room participants while keeping the seekbar visible.
  - Reduced false micro-seek stutters when host and participants play in sync by debouncing ping drift reports and loosening periodic playback sync tolerances.
  - Kept the foreground service, OkHttp WebSocket pings, pong watchdog, network-change recovery, and unlimited active-session background reconnects alive so rooms no longer drop silently in the background.

## [1.3.6.1] - 2026-11-29

### Fixed
- **YouTube Login & Sync**:
  - Fixed crashing when clicking log in and when using Google Autofill on the login page.
  - Fixed getting stuck on "Finalizing sign in..." and the back button crash.
  - Fixed WebView login syncing 0 playlists and stopped the `"Synced 0 playlists"` toast from showing on every app launch.
  - Fixed the YouTube account card layout in Sync settings across Material 3 Expressive and Classic themes.
- **Background Color Unload Bug**: Fixed app palette colors unloading after sitting in the background for a few minutes.
- **Home / Quick Picks**: Fixed `"Because you listened to ..."` replacing Related albums, Similar artists, and Recommended playlists; it now stays below them.
- **Listen Together**:
  - Participants (non-hosts) now receive Mute/Unmute instead of Play/Pause, disabled Next/Previous buttons, and locked playback controls across the seekbar, lyrics screen, and notification media player.
  - Required changing the default `"Android"` username before hosting or joining, with a clear prompt.
  - Fixed white text on bright background on `"Approve"` buttons in Material 3 Expressive mode.
- **Performance & Release Builds**:
  - Skipped drawing the blurred player background while collapsed, pre-warmed preferences off the main thread, memoized home sections, and removed Coil debug logging.
  - Stripped debug/info/warn logs from release builds so only error/fatal logs remain.

### Added / Changed
- Added **Cover morph transitions** toggle in Player settings (on by default).
- Added a **Queue swipe-up indicator** on the player bottom bar (on by default) and hid the Queue button from the default bottom bar.

## [1.3.6] - 2026-11-27

### Added / Changed
- Complete Material 3 Expressive redesign with visual overhauls and performance upgrades across the app.

## [1.3.5] - 2026-11-21

### Added / Changed
- Added **Listen Together** synchronized listening rooms (ported from Metrolist / `metroserver`).
- Added **Discord Rich Presence** integration and configuration.
- Various stability and UI improvements.

## [1.3.4.2] - 2026-11-15

### Fixed
- Minor hotfixes following v1.3.4.1.

## [1.3.4.1] - 2026-11-15

### Fixed
- Minor bug fixes.

## [1.3.4] - 2026-11-15

### Added / Fixed
- Quality-of-life improvements and bug fixes.

## [1.3.3] - 2026-11-14

### Added
- Lyrics now follow the selected app font.
- Added **Google Sans Flex** font option.

## [1.3.2] - 2026-11-14

### Added / Fixed
- Added separate release APKs for `arm64-v8a`, `armeabi-v7a`, and `universal`.
- Fixed lyrics blur rendering for older Android devices.

## [1.3.1] - 2026-11-13

### Fixed
- Fixed lyrics line blur behavior and added an Android 11 blur fallback.
- Performance optimizations and bug fixes.

## [1.3.0] - 2026-11-12

### Added
- Added `lrc.red` lyrics provider.
- Reworked lyrics experience with Accompanist Apple Music-style synced lyrics UI and performance optimizations.

## [1.2.9] - 2026-11-11

### Changed / Fixed
- Made the headphones icon the default app icon.
- Fixed the bug causing lyrics rendering/animations to glitch out.

## [1.2.8] - 2026-11-10

### Added / Fixed
- Added the Twiggy app icon.
- Fixed a bug where tapping lyrics did not unblur them.

## [1.2.7] - 2026-11-09

### Fixed
- Initial release hotfix addressing app versioning.

[Unreleased]: https://github.com/twixxty/twimusic/compare/v1.3.6.1...HEAD
[1.3.6.1]: https://github.com/twixxty/twimusic/compare/v1.3.6...v1.3.6.1
[1.3.6]: https://github.com/twixxty/twimusic/compare/v1.3.5...v1.3.6
[1.3.5]: https://github.com/twixxty/twimusic/compare/v1.3.4.2...v1.3.5
[1.3.4.2]: https://github.com/twixxty/twimusic/compare/v1.3.4.1...v1.3.4.2
[1.3.4.1]: https://github.com/twixxty/twimusic/compare/v1.3.4...v1.3.4.1
[1.3.4]: https://github.com/twixxty/twimusic/compare/v1.3.3...v1.3.4
[1.3.3]: https://github.com/twixxty/twimusic/compare/v1.3.2...v1.3.3
[1.3.2]: https://github.com/twixxty/twimusic/compare/v1.3.1...v1.3.2
[1.3.1]: https://github.com/twixxty/twimusic/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/twixxty/twimusic/compare/v1.2.9...v1.3.0
[1.2.9]: https://github.com/twixxty/twimusic/compare/v1.2.8...v1.2.9
[1.2.8]: https://github.com/twixxty/twimusic/compare/v1.2.7...v1.2.8
[1.2.7]: https://github.com/twixxty/twimusic/commits/v1.2.7
