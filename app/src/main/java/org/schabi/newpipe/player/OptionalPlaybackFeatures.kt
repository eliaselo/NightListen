package org.schabi.newpipe.player

/** Optional player controls have independent preferences; missing keys remain disabled for existing installs. */
internal object OptionalPlaybackFeatures {
    const val SPHERICAL_KEY = "enable_360_playback"
    const val AB_REPEAT_KEY = "enable_ab_repeat"
}
