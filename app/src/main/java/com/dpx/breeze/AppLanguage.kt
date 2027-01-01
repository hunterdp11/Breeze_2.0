package com.dpx.breeze

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

internal object AppLanguage {
    private const val BREEZE_AUTHORSHIP = "Breeze App Language / DpX9"

    val tags = listOf("", "en", "hi", "as", "brx", "bn", "es", "fr", "pt", "de", "id")
    @Volatile lateinit var strings: Resources
        private set

    fun bind(context: Context) {
        strings = wrap(context.applicationContext).resources
    }

    fun selected(context: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return if (locales.isEmpty) "" else locales[0].language
        }
        return context.getSharedPreferences("interface", Context.MODE_PRIVATE)
            .getString("language", "").orEmpty()
    }

    fun name(tag: String): String {
        if (tag == "brx") return "बड़ो"
        if (tag.isEmpty()) return uiText(R.string.ui_system_default)
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
    }

    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = selected(base)
        if (tag.isEmpty()) return base
        return base.createConfigurationContext(Configuration().apply {
            setLocales(LocaleList.forLanguageTags(tag))
        })
    }

    fun select(context: Context, tag: String) {
        if (tag !in tags || selected(context) == tag) return
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(tag)
        } else {
            context.getSharedPreferences("interface", Context.MODE_PRIVATE)
                .edit().putString("language", tag).apply()
            bind(context)
        }
    }
}

internal fun uiText(@StringRes id: Int): String = AppLanguage.strings.getString(id)

internal fun uiText(@StringRes id: Int, vararg args: Any?): String =
    AppLanguage.strings.getString(id, *args)

// Resolve fixed choices at display time. Sort keys, genre IDs and provider
// queries stay in their original form, even across language changes.
internal fun uiLabel(key: String): String = when (key.replace('\n', ' ')) {
    "10-band studio equalizer, bass shaping, and clarity tuning built directly in." -> uiText(R.string.ui_10_band_studio_equalizer_bass_shaping_and_clarity_tuning_bui)
    "90s Bollywood" -> uiText(R.string.ui_90s_bollywood)
    "90s Vibes" -> uiText(R.string.ui_90s_vibes)
    "A little music for the way back." -> uiText(R.string.ui_a_little_music_for_the_way_back)
    "A quiet song for a quiet street." -> uiText(R.string.ui_a_quiet_song_for_a_quiet_street)
    "A slow song to end the day." -> uiText(R.string.ui_a_slow_song_to_end_the_day)
    "ACOUSTICS" -> uiText(R.string.ui_acoustics)
    "Acoustic" -> uiText(R.string.ui_acoustic)
    "Acoustic Unplugged" -> uiText(R.string.ui_acoustic_unplugged)
    "All" -> uiText(R.string.ui_all)
    "Alphabetical by playlist title" -> uiText(R.string.ui_alphabetical_by_playlist_title)
    "Alphabetical by song title" -> uiText(R.string.ui_alphabetical_by_song_title)
    "Artist" -> uiText(R.string.ui_artist_alt)
    "Artist (A to Z)" -> uiText(R.string.ui_artist_a_to_z)
    "Artist A–Z" -> uiText(R.string.ui_artist_a_z)
    "Artists" -> uiText(R.string.ui_artists)
    "Auto" -> uiText(R.string.ui_auto)
    "Balance quality and data use" -> uiText(R.string.ui_balance_quality_and_data_use)
    "Balanced" -> uiText(R.string.ui_balanced)
    "Bass" -> uiText(R.string.ui_bass)
    "Bollywood" -> uiText(R.string.ui_bollywood)
    "Chill Vibes" -> uiText(R.string.ui_chill_vibes)
    "Classical" -> uiText(R.string.ui_classical)
    "Coffee and a favorite song?" -> uiText(R.string.ui_coffee_and_a_favorite_song)
    "Crafted for fast, uninterrupted playback with an uncluttered studio interface." -> uiText(R.string.ui_crafted_for_fast_uninterrupted_playback_with_an_uncluttered_)
    "Dark" -> uiText(R.string.ui_dark)
    "Dark surfaces with softer contrast" -> uiText(R.string.ui_dark_surfaces_with_softer_contrast)
    "Data Saver" -> uiText(R.string.ui_data_saver)
    "Date Added (Newest First)" -> uiText(R.string.ui_date_added_newest_first)
    "Date Added (Oldest First)" -> uiText(R.string.ui_date_added_oldest_first)
    "Date Created (Newest)" -> uiText(R.string.ui_date_created_newest)
    "Date Created (Oldest)" -> uiText(R.string.ui_date_created_oldest)
    "Deep vocals, spacious echo" -> uiText(R.string.ui_deep_vocals_spacious_echo)
    "Discover related artists, fresh mixes, and deep cuts learned from what you play." -> uiText(R.string.ui_discover_related_artists_fresh_mixes_and_deep_cuts_learned_f)
    "Duration (Longest First)" -> uiText(R.string.ui_duration_longest_first)
    "Duration (Shortest First)" -> uiText(R.string.ui_duration_shortest_first)
    "Earliest additions first" -> uiText(R.string.ui_earliest_additions_first)
    "Earliest collections first" -> uiText(R.string.ui_earliest_collections_first)
    "Electronic" -> uiText(R.string.ui_electronic)
    "Extended cuts and longest tracks first" -> uiText(R.string.ui_extended_cuts_and_longest_tracks_first)
    "Fast beats, higher pitch" -> uiText(R.string.ui_fast_beats_higher_pitch)
    "Find a new favorite today." -> uiText(R.string.ui_find_a_new_favorite_today)
    "Focus Flow" -> uiText(R.string.ui_focus_flow)
    "Follow every verse and word cleanly, with fluid scrolling and optional translation." -> uiText(R.string.ui_follow_every_verse_and_word_cleanly_with_fluid_scrolling_and)
    "Forgotten Favorites" -> uiText(R.string.ui_forgotten_favorites)
    "Good afternoon" -> uiText(R.string.ui_good_afternoon)
    "Good evening" -> uiText(R.string.ui_good_evening)
    "Good morning" -> uiText(R.string.ui_good_morning)
    "Group tracks alphabetically by artist" -> uiText(R.string.ui_group_tracks_alphabetically_by_artist)
    "Gym Pulse" -> uiText(R.string.ui_gym_pulse)
    "Headphones on, lights low." -> uiText(R.string.ui_headphones_on_lights_low)
    "High Fidelity" -> uiText(R.string.ui_high_fidelity)
    "Hindi classics" -> uiText(R.string.ui_hindi_classics)
    "Hip-hop" -> uiText(R.string.ui_hip_hop)
    "Hollywood" -> uiText(R.string.ui_hollywood)
    "Home" -> uiText(R.string.ui_home)
    "Host public or private stages where friends stay locked to the exact second." -> uiText(R.string.ui_host_public_or_private_stages_where_friends_stay_locked_to_t)
    "How about a whole album?" -> uiText(R.string.ui_how_about_a_whole_album)
    "Independent Android developer" -> uiText(R.string.ui_independent_android_developer)
    "Indie" -> uiText(R.string.ui_indie)
    "Jazz" -> uiText(R.string.ui_jazz)
    "K-pop" -> uiText(R.string.ui_k_pop)
    "LIVE ROOMS" -> uiText(R.string.ui_live_rooms_alt)
    "Largest collections at the top" -> uiText(R.string.ui_largest_collections_at_the_top)
    "Late Night" -> uiText(R.string.ui_late_night)
    "Late night" -> uiText(R.string.ui_late_night_alt)
    "Latin" -> uiText(R.string.ui_latin)
    "Library" -> uiText(R.string.ui_library)
    "Light" -> uiText(R.string.ui_light)
    "Light backgrounds and dark text" -> uiText(R.string.ui_light_backgrounds_and_dark_text)
    "Listen together, in real time" -> uiText(R.string.ui_listen_together_in_real_time_alt)
    "Listening signature" -> uiText(R.string.ui_listening_signature)
    "Listening time" -> uiText(R.string.ui_listening_time)
    "Lo-fi chill" -> uiText(R.string.ui_lo_fi_chill)
    "Lofi Chill" -> uiText(R.string.ui_lofi_chill)
    "Longest" -> uiText(R.string.ui_longest)
    "Loops first" -> uiText(R.string.ui_loops_first)
    "Lyrics that move in time" -> uiText(R.string.ui_lyrics_that_move_in_time)
    "Match system display settings" -> uiText(R.string.ui_match_system_display_settings)
    "Mids" -> uiText(R.string.ui_mids)
    "Morning Coffee" -> uiText(R.string.ui_morning_coffee)
    "Most Tracks" -> uiText(R.string.ui_most_tracks)
    "Most recently added at the top" -> uiText(R.string.ui_most_recently_added_at_the_top)
    "Name" -> uiText(R.string.ui_name)
    "Name (A to Z)" -> uiText(R.string.ui_name_a_to_z)
    "Name (Z to A)" -> uiText(R.string.ui_name_z_to_a)
    "Name A–Z" -> uiText(R.string.ui_name_a_z)
    "Name Z–A" -> uiText(R.string.ui_name_z_a)
    "Natural speed and pitch" -> uiText(R.string.ui_natural_speed_and_pitch)
    "New Hits" -> uiText(R.string.ui_new_hits)
    "Newest" -> uiText(R.string.ui_newest)
    "Old Gold" -> uiText(R.string.ui_old_gold)
    "Oldest" -> uiText(R.string.ui_oldest)
    "On Repeat" -> uiText(R.string.ui_on_repeat)
    "One more song before sleep?" -> uiText(R.string.ui_one_more_song_before_sleep)
    "One more song?" -> uiText(R.string.ui_one_more_song)
    "Original" -> uiText(R.string.ui_original)
    "Pick a song to wake up to." -> uiText(R.string.ui_pick_a_song_to_wake_up_to)
    "Play the song you hummed today." -> uiText(R.string.ui_play_the_song_you_hummed_today)
    "Playlists" -> uiText(R.string.ui_playlists)
    "Pop" -> uiText(R.string.ui_pop)
    "Prioritize audio quality" -> uiText(R.string.ui_prioritize_audio_quality)
    "Private" -> uiText(R.string.ui_private)
    "Public" -> uiText(R.string.ui_public)
    "Punjabi" -> uiText(R.string.ui_punjabi)
    "Pure music, zero clutter" -> uiText(R.string.ui_pure_music_zero_clutter)
    "Pure red" -> uiText(R.string.ui_pure_red)
    "Quick listens and interludes first" -> uiText(R.string.ui_quick_listens_and_interludes_first)
    "Recently created collections first" -> uiText(R.string.ui_recently_created_collections_first)
    "Recently played" -> uiText(R.string.ui_recently_played)
    "Recently saved" -> uiText(R.string.ui_recently_saved)
    "Recommended For You" -> uiText(R.string.ui_recommended_for_you)
    "Recommended around your ear" -> uiText(R.string.ui_recommended_around_your_ear)
    "Rediscovery" -> uiText(R.string.ui_rediscovery)
    "Reverse alphabetical by title" -> uiText(R.string.ui_reverse_alphabetical_by_title)
    "Revisit a record you love." -> uiText(R.string.ui_revisit_a_record_you_love)
    "Roadtrip" -> uiText(R.string.ui_roadtrip)
    "Rock" -> uiText(R.string.ui_rock)
    "SOUNDSTAGE" -> uiText(R.string.ui_soundstage)
    "Save the best for last." -> uiText(R.string.ui_save_the_best_for_last)
    "Saved order" -> uiText(R.string.ui_saved_order)
    "Settings" -> uiText(R.string.ui_settings)
    "Shortest" -> uiText(R.string.ui_shortest)
    "Slowed + Reverb" -> uiText(R.string.ui_slowed_reverb)
    "Something bright for the road?" -> uiText(R.string.ui_something_bright_for_the_road)
    "Something for the ride home?" -> uiText(R.string.ui_something_for_the_ride_home)
    "Song Count (Most First)" -> uiText(R.string.ui_song_count_most_first)
    "Songs" -> uiText(R.string.ui_songs)
    "Sound Pass" -> uiText(R.string.ui_sound_pass)
    "Start with an old favorite." -> uiText(R.string.ui_start_with_an_old_favorite)
    "Still up?" -> uiText(R.string.ui_still_up)
    "TASTE RADAR" -> uiText(R.string.ui_taste_radar)
    "TIME-SYNCED" -> uiText(R.string.ui_time_synced)
    "Tailored to your headphones" -> uiText(R.string.ui_tailored_to_your_headphones)
    "Take a three-minute break." -> uiText(R.string.ui_take_a_three_minute_break)
    "Tamil" -> uiText(R.string.ui_tamil)
    "Telugu" -> uiText(R.string.ui_telugu)
    "The day's yours again." -> uiText(R.string.ui_the_day_s_yours_again)
    "The whole night is yours." -> uiText(R.string.ui_the_whole_night_is_yours)
    "Time for a change of pace?" -> uiText(R.string.ui_time_for_a_change_of_pace)
    "Time for the B-sides." -> uiText(R.string.ui_time_for_the_b_sides)
    "Title (A to Z)" -> uiText(R.string.ui_title_a_to_z)
    "Title (Z to A)" -> uiText(R.string.ui_title_z_to_a)
    "Title A–Z" -> uiText(R.string.ui_title_a_z)
    "Title Z–A" -> uiText(R.string.ui_title_z_a)
    "Top artists" -> uiText(R.string.ui_top_artists)
    "Top songs" -> uiText(R.string.ui_top_songs)
    "Track & time" -> uiText(R.string.ui_track_time)
    "Treble" -> uiText(R.string.ui_treble)
    "True black backgrounds" -> uiText(R.string.ui_true_black_backgrounds)
    "Unplugged" -> uiText(R.string.ui_unplugged)
    "Use less mobile data" -> uiText(R.string.ui_use_less_mobile_data)
    "Warm, softened highs" -> uiText(R.string.ui_warm_softened_highs)
    "What have you had on repeat?" -> uiText(R.string.ui_what_have_you_had_on_repeat)
    "What should close out the day?" -> uiText(R.string.ui_what_should_close_out_the_day)
    "What should we play first?" -> uiText(R.string.ui_what_should_we_play_first)
    "What sounds good at this hour?" -> uiText(R.string.ui_what_sounds_good_at_this_hour)
    "What's on for tonight?" -> uiText(R.string.ui_what_s_on_for_tonight)
    "Your Daily Mix" -> uiText(R.string.ui_your_daily_mix)
    "A daily-seeded reshuffle of your listening history and deeper library cuts—designed to bring back great tracks you might otherwise overlook." -> uiText(R.string.ui_a_daily_seeded_reshuffle_of_your_listening_history_and_deep)
    "Choose songs" -> uiText(R.string.ui_choose_songs)
    "Create a playlist" -> uiText(R.string.ui_create_a_playlist)
    "Crisp brushed silver & steel slate" -> uiText(R.string.ui_crisp_brushed_silver_steel_slate)
    "Crystal aqua & glacial electric glow" -> uiText(R.string.ui_crystal_aqua_glacial_electric_glow)
    "DISCOVERY MIX" -> uiText(R.string.ui_discovery_mix)
    "Electric sapphire & ocean radiance" -> uiText(R.string.ui_electric_sapphire_ocean_radiance)
    "Genre" -> uiText(R.string.ui_genre)
    "HEAVY ROTATION" -> uiText(R.string.ui_heavy_rotation)
    "High" -> uiText(R.string.ui_high)
    "Like songs or build history to unlock gems" -> uiText(R.string.ui_like_songs_or_build_history_to_unlock_gems)
    "Liked Songs" -> uiText(R.string.ui_liked_songs_alt)
    "Listen to more music to craft your daily mix" -> uiText(R.string.ui_listen_to_more_music_to_craft_your_daily_mix)
    "Live-ranked from your most played tracks with 2 or more plays. Sorted by total play count with recency as a tie-breaker." -> uiText(R.string.ui_live_ranked_from_your_most_played_tracks_with_2_or_more_pla)
    "Low" -> uiText(R.string.ui_low)
    "Luminous mint & rich jade energy" -> uiText(R.string.ui_luminous_mint_rich_jade_energy)
    "Lush magenta & vibrant berry bloom" -> uiText(R.string.ui_lush_magenta_vibrant_berry_bloom)
    "Medium" -> uiText(R.string.ui_medium)
    "Minutes" -> uiText(R.string.ui_minutes_alt_alt)
    "Music" -> uiText(R.string.ui_music)
    "New releases" -> uiText(R.string.ui_new_releases)
    "No track selected" -> uiText(R.string.ui_no_track_selected)
    "Pinned Favorites" -> uiText(R.string.ui_pinned_favorites)
    "Radiant coral & vivid warm amber" -> uiText(R.string.ui_radiant_coral_vivid_warm_amber)
    "Recently Played" -> uiText(R.string.ui_recently_played_alt)
    "Rediscovery Mix" -> uiText(R.string.ui_rediscovery_mix)
    "Remove download?" -> uiText(R.string.ui_remove_download_alt)
    "Remove from downloads?" -> uiText(R.string.ui_remove_from_downloads)
    "Replay" -> uiText(R.string.ui_replay)
    "Replay songs 2+ times to build heavy rotation" -> uiText(R.string.ui_replay_songs_2_times_to_build_heavy_rotation)
    "Saturated orchid & neon plum shimmer" -> uiText(R.string.ui_saturated_orchid_neon_plum_shimmer)
    "Select tracks" -> uiText(R.string.ui_select_tracks)
    "Share" -> uiText(R.string.ui_share)
    "Surfaces liked songs and past favorites you have not replayed recently (over 14 days), while filtering out your current top 8 heavy-rotation tracks." -> uiText(R.string.ui_surfaces_liked_songs_and_past_favorites_you_have_not_replay)
    "Synced just now" -> uiText(R.string.ui_synced_just_now)
    "TIME CAPSULE" -> uiText(R.string.ui_time_capsule)
    "Try a different search" -> uiText(R.string.ui_try_a_different_search)
    "Vivid ultraviolet & crisp iris depth" -> uiText(R.string.ui_vivid_ultraviolet_crisp_iris_depth)
    "Warm saffron & gleaming sunburst gold" -> uiText(R.string.ui_warm_saffron_gleaming_sunburst_gold)
    "Your host" -> uiText(R.string.ui_your_host)
    else -> key
}
