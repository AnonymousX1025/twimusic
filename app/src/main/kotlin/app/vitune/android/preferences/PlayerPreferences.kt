package app.vitune.android.preferences

import android.media.audiofx.PresetReverb
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.vitune.android.GlobalPreferencesHolder
import app.vitune.android.R

object PlayerPreferences : GlobalPreferencesHolder() {
    val isInvincibilityEnabledProperty = boolean(false)
    var isInvincibilityEnabled by isInvincibilityEnabledProperty
    val trackLoopEnabledProperty = boolean(false)
    var trackLoopEnabled by trackLoopEnabledProperty
    val queueLoopEnabledProperty = boolean(true)
    var queueLoopEnabled by queueLoopEnabledProperty
    val skipSilenceProperty = boolean(false)
    var skipSilence by skipSilenceProperty
    val volumeNormalizationProperty = boolean(false)
    var volumeNormalization by volumeNormalizationProperty
    val volumeNormalizationBaseGainProperty = float(5.00f)
    var volumeNormalizationBaseGain by volumeNormalizationBaseGainProperty
    val bassBoostProperty = boolean(false)
    var bassBoost by bassBoostProperty
    val bassBoostLevelProperty = int(5)
    var bassBoostLevel by bassBoostLevelProperty
    val reverbProperty = enum(Reverb.None)
    var reverb by reverbProperty
    val resumePlaybackWhenDeviceConnectedProperty = boolean(false)
    var resumePlaybackWhenDeviceConnected by resumePlaybackWhenDeviceConnectedProperty
    val speedProperty = float(1f)
    var speed by speedProperty
    val pitchProperty = float(1f)
    var pitch by pitchProperty
    var minimumSilence by long(2_000_000L)
    var persistentQueue by boolean(true)
    var stopWhenClosed by boolean(false)
    var stopOnMinimumVolume by boolean(true)
    val crossfadeEnabledProperty = boolean(false)
    var crossfadeEnabled by crossfadeEnabledProperty
    val crossfadeDurationProperty = float(5.0f)
    var crossfadeDuration by crossfadeDurationProperty
    val crossfadeGaplessProperty = boolean(true)
    var crossfadeGapless by crossfadeGaplessProperty

    var isShowingLyrics by boolean(false)
    var isShowingSynchronizedLyrics by boolean(true)

    var isShowingPrevButtonCollapsed by boolean(false)
    var horizontalSwipeToClose by boolean(false)
    var horizontalSwipeToRemoveItem by boolean(false)

    var playerLayout by enum(PlayerLayout.Expressive)
    var seekBarStyle by enum(SeekBarStyle.TaperedWave)
    var wavySeekBarQuality by enum(WavySeekBarQuality.Great)
    var taperedWaveFrequency by enum(TaperedWaveFrequency.Normal)
    var taperedWaveLength by enum(TaperedWaveLength.Normal)
    var showSeekBarOnTop by boolean(false)
    var showLike by boolean(false)
    var showRemaining by boolean(false)
    var lyricsKeepScreenAwake by boolean(false)
    var lyricsShowSystemBars by boolean(true)
    var lyricsTextPosition by enum(LyricsTextPosition.Left)
    var playerBackgroundStyle by enum(PlayerBackgroundStyle.LavaLamp)
    var lyricsAnimationStyle by enum(LyricsAnimationStyle.Accompanist)
    var lyricsLocation by enum(LyricsLocation.Top)
    var lyricsLineBlur by boolean(true)
    var lyricsOptimizedAndroid12 by boolean(true)
    var lyricsShine by boolean(true)
    var lyricsFade by boolean(true)
    var lyricsGlow by boolean(true)
    var lyricsBounce by boolean(true)
    var lyricsPlayerLine by boolean(true)
    var lyricsPlayerLineBlur by boolean(true)
    var lyricsPlayerLineOptimisedBlur by boolean(true)
    var lyricsUseAppFont by boolean(true)
    var lyricsBouncyScroll by boolean(true)
    var lyricsShowTranslation by boolean(true)
    var lyricsShowRomanization by boolean(true)
    var lyricsAutoTranslate by boolean(true)
    var hideLyricsFullscreenButton by boolean(true)
    var hideLyricsFullscreenButtonInLandscape by boolean(false)
    var showLyricsFullscreenButton: Boolean
        get() = !hideLyricsFullscreenButton
        set(value) { hideLyricsFullscreenButton = !value }
    var enableCanvas by boolean(true)
    var canvasLoadOnlyWifi by boolean(false)

    enum class CanvasStyle(val displayName: @Composable () -> String) {
        Cover(displayName = { stringResource(R.string.canvas_style_cover) }),
        Wide(displayName = { stringResource(R.string.canvas_style_wide) }),
        FullscreenArtwork(displayName = { stringResource(R.string.canvas_style_fullscreen_artwork) })
    }
    var canvasStyle by enum(CanvasStyle.FullscreenArtwork)
    // Wide / Bleed only: also show covers that have no canvas in the canvas style
    var canvasStyleForStaticCovers by boolean(false)
    var pauseCanvasWithSong by boolean(true)
    var hideStatusBarOnCanvas by boolean(false)
    var showStatusBarGradient by boolean(true)
    var coverMorphTransitions by boolean(true)
    var showQueueSwipeIndicator by boolean(true)

    /** Comma-separated list of active bottom-bar button keys (enum names). */
    const val DEFAULT_PLAYER_BOTTOM_BAR_ACTIONS = "Lyrics,Repeat,MoreOptions"
    var playerBottomBarActions by string(DEFAULT_PLAYER_BOTTOM_BAR_ACTIONS)

    enum class PlayerBottomAction(
        @DrawableRes val icon: Int,
        @DrawableRes val activeIcon: Int = icon,
        val displayName: @Composable () -> String,
    ) {
        Lyrics(
            icon = R.drawable.lyrics,
            displayName = { stringResource(R.string.lyrics) }
        ),
        Repeat(
            icon = R.drawable.infinite,
            displayName = { stringResource(R.string.player_bottom_bar_repeat) }
        ),
        Queue(
            icon = R.drawable.playlist,
            displayName = { stringResource(R.string.player_bottom_bar_queue) }
        ),
        Shuffle(
            icon = R.drawable.shuffle,
            displayName = { stringResource(R.string.shuffle) }
        ),
        Like(
            icon = R.drawable.heart_outline,
            activeIcon = R.drawable.heart,
            displayName = { stringResource(R.string.like) }
        ),
        SleepTimer(
            icon = R.drawable.alarm,
            displayName = { stringResource(R.string.sleep_timer) }
        ),
        AudioSettings(
            icon = R.drawable.speed,
            displayName = { stringResource(R.string.player_bottom_bar_audio_settings) }
        ),
        Equalizer(
            icon = R.drawable.equalizer,
            displayName = { stringResource(R.string.equalizer) }
        ),
        Radio(
            icon = R.drawable.radio,
            displayName = { stringResource(R.string.player_bottom_bar_radio) }
        ),
        Share(
            icon = R.drawable.share_social,
            displayName = { stringResource(R.string.player_bottom_bar_share) }
        ),
        PreCache(
            icon = R.drawable.download,
            displayName = { stringResource(R.string.player_bottom_bar_pre_cache) }
        ),
        StatsForNerds(
            icon = R.drawable.information,
            displayName = { stringResource(R.string.player_bottom_bar_stats_for_nerds) }
        ),
        VolumeBoost(
            icon = R.drawable.volume_up,
            displayName = { stringResource(R.string.volume_boost) }
        ),
        CanvasToggle(
            icon = R.drawable.film,
            displayName = { stringResource(R.string.player_bottom_bar_canvas_toggle) }
        ),
        MoreOptions(
            icon = R.drawable.ellipsis_horizontal,
            displayName = { stringResource(R.string.more) }
        );
    }

    fun parsePlayerBottomActions(raw: String = playerBottomBarActions): List<PlayerBottomAction> =
        raw.split(',')
            .mapNotNull { key -> PlayerBottomAction.entries.find { it.name == key.trim() } }
            .distinct()

    var skipOnError by boolean(false)
    var handleAudioFocus by boolean(true)

    var pauseCache by boolean(false)
    var audioQuality by enum(app.vitune.core.data.enums.AudioQuality.AUTO)

    val sponsorBlockEnabledProperty = boolean(false)
    var sponsorBlockEnabled by sponsorBlockEnabledProperty

    enum class PlayerLayout(val displayName: @Composable () -> String) {
        Classic(displayName = { stringResource(R.string.classic_player_layout_name) }),
        Modern(displayName = { stringResource(R.string.modern_player_layout_name) }),
        Expressive(displayName = { stringResource(R.string.expressive_player_layout_name) })
    }

    enum class SeekBarStyle(val displayName: @Composable () -> String) {
        Static(displayName = { stringResource(R.string.static_seek_bar_name) }),
        Wavy(displayName = { stringResource(R.string.wavy_seek_bar_name) }),
        Squiggly(displayName = { "Squiggly" }),
        TaperedWave(displayName = { stringResource(R.string.tapered_seek_bar_name) })
    }

    @Suppress("unused")
    enum class WavySeekBarQuality(
        val quality: Float,
        val displayName: @Composable () -> String
    ) {
        Poor(quality = 50f, displayName = { stringResource(R.string.seek_bar_quality_poor) }),
        Low(quality = 25f, displayName = { stringResource(R.string.seek_bar_quality_low) }),
        Medium(quality = 15f, displayName = { stringResource(R.string.seek_bar_quality_medium) }),
        High(quality = 5f, displayName = { stringResource(R.string.seek_bar_quality_high) }),
        Great(quality = 1f, displayName = { stringResource(R.string.seek_bar_quality_great) }),
        Subpixel(
            quality = 0.5f,
            displayName = { stringResource(R.string.seek_bar_quality_subpixel) }
        )
    }

    enum class TaperedWaveFrequency(
        val multiplier: Float,
        val displayName: @Composable () -> String
    ) {
        Low(multiplier = 1.5f, displayName = { stringResource(R.string.tapered_frequency_low) }),
        Normal(multiplier = 2.5f, displayName = { stringResource(R.string.tapered_frequency_normal) }),
        High(multiplier = 3.5f, displayName = { stringResource(R.string.tapered_frequency_high) }),
        VeryHigh(multiplier = 5.0f, displayName = { stringResource(R.string.tapered_frequency_very_high) })
    }

    enum class TaperedWaveLength(
        val cycles: Float,
        val minDp: Float,
        val displayName: @Composable () -> String
    ) {
        Short(cycles = 3.5f, minDp = 70f, displayName = { stringResource(R.string.tapered_length_short) }),
        Normal(cycles = 5.0f, minDp = 100f, displayName = { stringResource(R.string.tapered_length_normal) }),
        Long(cycles = 7.5f, minDp = 150f, displayName = { stringResource(R.string.tapered_length_long) }),
        VeryLong(cycles = 10.0f, minDp = 200f, displayName = { stringResource(R.string.tapered_length_very_long) }),
        Full(cycles = Float.POSITIVE_INFINITY, minDp = 0f, displayName = { stringResource(R.string.tapered_length_full) })
    }

    @Suppress("unused")
    enum class Reverb(
        val preset: Short,
        val displayName: @Composable () -> String
    ) {
        None(
            preset = PresetReverb.PRESET_NONE,
            displayName = { stringResource(R.string.none) }
        ),
        SmallRoom(
            preset = PresetReverb.PRESET_SMALLROOM,
            displayName = { stringResource(R.string.reverb_small_room) }
        ),
        MediumRoom(
            preset = PresetReverb.PRESET_MEDIUMROOM,
            displayName = { stringResource(R.string.reverb_medium_room) }
        ),
        LargeRoom(
            preset = PresetReverb.PRESET_LARGEROOM,
            displayName = { stringResource(R.string.reverb_large_room) }
        ),
        MediumHall(
            preset = PresetReverb.PRESET_MEDIUMHALL,
            displayName = { stringResource(R.string.reverb_medium_hall) }
        ),
        LargeHall(
            preset = PresetReverb.PRESET_LARGEHALL,
            displayName = { stringResource(R.string.reverb_large_hall) }
        ),
        Plate(
            preset = PresetReverb.PRESET_PLATE,
            displayName = { stringResource(R.string.reverb_plate) }
        )
    }

    enum class LyricsTextPosition {
        Left,
        Center,
        Right
    }

    enum class PlayerBackgroundStyle(val displayName: @Composable () -> String) {
        Blur(displayName = { stringResource(R.string.background_blur) }),
        Liquid(displayName = { stringResource(R.string.background_liquid) }),
        LavaLamp(displayName = { stringResource(R.string.background_lava_lamp) }),
        Gradient(displayName = { stringResource(R.string.background_gradient) }),
        Solid(displayName = { stringResource(R.string.background_solid) })
    }

    enum class LyricsLocation(val displayName: @Composable () -> String) {
        Top(displayName = { stringResource(R.string.lyrics_location_top) }),
        Center(displayName = { stringResource(R.string.lyrics_location_center) })
    }

    enum class LyricsAnimationStyle(val displayName: @Composable () -> String) {
        Accompanist(displayName = { stringResource(R.string.lyrics_style_accompanist) }),
        Classic(displayName = { stringResource(R.string.lyrics_style_classic) })
    }
}
