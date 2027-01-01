package com.dpx.breeze

import com.dpx.breeze.audio.PlaybackVibe
import android.content.ComponentName
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dpx.breeze.service.buildMedia3Item
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.imageLoader
import coil.request.ImageRequest
import com.dpx.breeze.audio.BreezeEqualizerEngine
import com.dpx.breeze.data.AudioDownloadManager
import com.dpx.breeze.data.AuthCancelledException
import com.dpx.breeze.data.AuthRepository
import kotlinx.coroutines.flow.drop
import com.dpx.breeze.data.CloudSyncRepository
import com.dpx.breeze.data.DownloadStatus
import com.dpx.breeze.data.ImportedPlaylistPreview
import com.dpx.breeze.data.LrcParser
import com.dpx.breeze.data.MusicLanguage
import com.dpx.breeze.data.ArtistDirectory
import com.dpx.breeze.data.ArtistProfileResult
import com.dpx.breeze.data.ReleasePage
import com.dpx.breeze.data.LanguageFeed
import com.dpx.breeze.data.DiscoveryShelf
import com.dpx.breeze.data.HomeDiscovery
import com.dpx.breeze.data.LyricLine
import com.dpx.breeze.data.LyricsData
import com.dpx.breeze.data.ListeningRoomRepository
import com.dpx.breeze.data.LyricsRepository
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.LocalBackup
import com.dpx.breeze.data.BackupProblem
import com.dpx.breeze.data.BackupState
import com.dpx.breeze.data.PlaylistImportFetchResult
import com.dpx.breeze.data.PlaylistImportRepository
import com.dpx.breeze.data.SharedPlaylistResult
import com.dpx.breeze.data.SmartPlaylist
import com.dpx.breeze.data.SmartPlaylistEngine
import com.dpx.breeze.data.SmartPlaylistType
import com.dpx.breeze.data.SyncRoom
import com.dpx.breeze.data.TrackMetadata
import com.dpx.breeze.data.UpNextEngine
import com.dpx.breeze.data.RadioQueue
import com.dpx.breeze.data.BreezeFlow
import com.dpx.breeze.data.FlowListen
import com.dpx.breeze.data.FlowEvent
import kotlinx.coroutines.flow.first
import com.dpx.breeze.data.UpdateDownloadPhase
import com.dpx.breeze.data.UpdateRepository
import com.dpx.breeze.data.UserLibraryStore
import com.dpx.breeze.data.UserPlaylist
import com.dpx.breeze.data.WrappedEngine
import com.dpx.breeze.data.WrappedPeriodStats
import com.dpx.breeze.data.WrappedScope
import com.dpx.breeze.data.YouTubeRepository
import com.dpx.breeze.data.YtmArtistItem
import com.dpx.breeze.data.MusicTaste
import com.dpx.breeze.data.CollaborationRepository
import com.dpx.breeze.data.CollaborationFeed
import com.dpx.breeze.data.CollaborationProblem
import com.dpx.breeze.data.collaborationError
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import com.dpx.breeze.data.SharedMove
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.dpx.breeze.data.AudioMoment
import com.dpx.breeze.data.homeRefreshDue
import kotlinx.coroutines.CancellationException
import com.dpx.breeze.data.YtmPlaylistItem
import com.dpx.breeze.service.MediaService
import com.dpx.breeze.service.PlaybackCommandBridge
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

data class PlaylistShareUiState(
    val playlist: UserPlaylist? = null,
    val isPublishing: Boolean = false,
    val result: SharedPlaylistResult? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: YouTubeRepository,
    private val store: UserLibraryStore,
    private val upNextEngine: UpNextEngine,
    private val lyricsRepository: LyricsRepository,
    private val authRepository: AuthRepository,
    private val cloudSync: CloudSyncRepository,
    private val collaborations: CollaborationRepository,
    private val playlistImportProvider: dagger.Lazy<PlaylistImportRepository>,
    val equalizerEngine: BreezeEqualizerEngine,
    val downloadManager: AudioDownloadManager,
    val listeningRoomRepo: ListeningRoomRepository,
    val updateRepository: UpdateRepository,
    private val previewSources: dagger.Lazy<androidx.media3.datasource.DataSource.Factory>,
    private val playbackBridge: PlaybackCommandBridge
) : ViewModel() {

    private val playlistImportRepository get() = playlistImportProvider.get()

    enum class PlaylistImportStatus {
        IDLE, FETCHING, PREVIEW, IMPORTING, SUCCESS, ERROR
    }

    data class PlaylistImportUiState(
        val status: PlaylistImportStatus = PlaylistImportStatus.IDLE,
        val inputUrl: String = "",
        val preview: ImportedPlaylistPreview? = null,
        val fetchedCount: Int = 0,
        val totalCount: Int = 0,
        val stageLabel: String = "",
        val errorMessage: String? = null
    )

    private val _currentMediaItem = MutableStateFlow<MediaItem?>(null)
    val currentMediaItem = _currentMediaItem.asStateFlow()

    private val _musicLanguage = MutableStateFlow(store.musicLanguage())
    val musicLanguage = _musicLanguage.asStateFlow()
    private val _categories = MutableStateFlow<Map<String, List<MediaItem>>>(emptyMap())
    val categories = _categories.asStateFlow()

    private val _listenAgain = MutableStateFlow<List<MediaItem>>(emptyList())
    val listenAgain = _listenAgain.asStateFlow()

    val likedSongs = store.likedSongs

    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    private val collaborationFeed = MutableStateFlow(CollaborationFeed())
    private val pendingMoves = MutableStateFlow<Map<String, List<SharedMove>>>(emptyMap())
    private val editLock = Mutex()
    val playlists = combine(_playlists, collaborationFeed, pendingMoves) { personal, shared, moves ->
        personal + shared.playlists.map { playlist ->
            val queued = moves[playlist.id]
            if (queued == null) playlist else {
                val songs = playlist.songs.toMutableList()
                queued.forEach { it.applyTo(songs) }
                playlist.copy(songs = songs)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val collaborationStatus = collaborationFeed.asStateFlow()

    private val _totalSongsListened = MutableStateFlow(store.getTotalSongsListened())
    val totalSongsListened = _totalSongsListened.asStateFlow()

    private val _totalListeningMs = MutableStateFlow(store.getTotalListeningMs())
    val totalListeningMs = _totalListeningMs.asStateFlow()

    private val _playlistGridView = MutableStateFlow(store.getPlaylistGridView())
    val playlistGridView = _playlistGridView.asStateFlow()

    fun setPlaylistGridView(grid: Boolean) {
        _playlistGridView.value = grid
        store.setPlaylistGridView(grid)
    }

    private val _themeMode = MutableStateFlow(store.getThemeMode())
    val themeMode = _themeMode.asStateFlow()

    private val _accentId = MutableStateFlow(store.getAccentId())
    val accentId = _accentId.asStateFlow()

    private val _audioQuality = MutableStateFlow(store.getAudioQuality())
    val audioQuality = _audioQuality.asStateFlow()

    data class ModeSwitchSignal(
        val id: Long,
        val isBatterySaverToggle: Boolean,
        val themeMode: String,
        val batterySaver: Boolean,
        val glassTarget: Boolean? = null
    )

    private var modeSwitchSeq = 0L
    private val _modeSwitchSignal = MutableStateFlow<ModeSwitchSignal?>(null)
    val modeSwitchSignal = _modeSwitchSignal.asStateFlow()

    private val _glassEnabled = MutableStateFlow(store.isGlassEnabled())
    val glassEnabled = _glassEnabled.asStateFlow()

    fun setGlassEnabled(enabled: Boolean) {
        if (_batterySaver.value || enabled == _glassEnabled.value) return
        store.setGlassEnabled(enabled)
        _modeSwitchSignal.value = ModeSwitchSignal(
            id = ++modeSwitchSeq,
            isBatterySaverToggle = false,
            themeMode = _themeMode.value,
            batterySaver = false,
            glassTarget = enabled
        )
        _glassEnabled.value = enabled
    }

    private val _batterySaver = MutableStateFlow(store.isBatterySaver())
    val batterySaver = _batterySaver.asStateFlow()

    private val _lyricsEnabled = MutableStateFlow(store.isLyricsEnabled())
    val lyricsEnabled = _lyricsEnabled.asStateFlow()

    private val areLyricsAvailable: Boolean
        get() = _lyricsEnabled.value && !_batterySaver.value

    val equalizerState = equalizerEngine.state
    val playbackVibe = playbackBridge.vibe

    fun selectVibe(mode: PlaybackVibe) {
        if (isGuestListeningRoomActive() || playbackVibe.value == mode) return
        playbackBridge.selectVibe(mode)
        if (isRoomHost.value) publishRoomPlayback()
    }

    private fun publishRoomPlayback() {
        listeningRoomRepo.broadcastHostState(
            song = _currentMediaItem.value,
            isPlaying = _isPlaying.value,
            positionMs = getLivePlaybackPositionMs(),
            vibe = playbackVibe.value,
            force = true
        )
    }

    private val savedMoments by lazy { MutableStateFlow(store.readMoments()) }
    val moments by lazy { savedMoments.asStateFlow() }
    val momentLoop = playbackBridge.momentLoop
    fun stopMomentLoop() = playbackBridge.setMomentLoop(null)

    internal fun momentPreview(moment: AudioMoment) = com.dpx.breeze.audio.MomentPreview(
        context, moment, previewSources,
        resolve = { retry ->
            val song = moment.track
            downloadManager.getLocalUriIfExists(song.id) ?: repository.getAudioUrl(
                videoId = song.id, quality = audioQuality.value, title = song.title, artist = song.artist,
                durationMs = song.duration, forceRefresh = retry
            )?.url
        },
        takePlayback = {
            val controller = player
            val token = playbackNonce
            val deadline = sleepDeadline.value
            if (currentRoom.value != null || isResolvingStream) null
            else if (controller?.isPlaying == true) {
                shouldAutoPlayWhenReady = false
                controller.pause()
                val restore: () -> Unit = {
                    if (player === controller && token == playbackNonce && currentRoom.value == null &&
                        !controller.playWhenReady && (deadline == 0L || deadline > android.os.SystemClock.elapsedRealtime())
                    ) controller.play()
                }
                restore
            } else if (controller?.playWhenReady == true) null else ({})
        }
    )

    fun saveMoment(moment: AudioMoment) {
        val updated = listOf(moment) + savedMoments.value.filterNot { it.id == moment.id }
        store.writeMoments(updated)
        savedMoments.value = updated
        if (momentLoop.value?.id == moment.id) stopMomentLoop()
        Toast.makeText(context, uiText(R.string.ui_saved_to_breeze_moments), Toast.LENGTH_SHORT).show()
    }

    fun deleteMoments(ids: Set<String>) {
        if (ids.isEmpty()) return
        val updated = savedMoments.value.filterNot { it.id in ids }
        store.writeMoments(updated)
        savedMoments.value = updated
        if (momentLoop.value?.id in ids) stopMomentLoop()
    }

    fun saveMomentPlaylist(name: String, entries: List<AudioMoment>) {
        val order = entries.mapIndexed { index, moment -> moment.id to index }.toMap()
        val updated = savedMoments.value.map { moment ->
            val index = order[moment.id]
            val positions = when {
                index == null -> moment.playlistPositions - name
                else -> moment.playlistPositions + (name to index)
            }
            moment.copy(playlistPositions = positions)
        }
        store.writeMoments(updated)
        savedMoments.value = updated
    }

    fun downloadMoments(entries: List<AudioMoment>) {
        val count = downloadManager.downloadTracks(entries.map { it.track })
        val message = when (count) {
            0 -> "Already offline or queued"
            1 -> "Downloading 1 track for offline playback"
            else -> "Downloading $count tracks for offline playback"
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // Separate queue occurrences can refer to different sections of the very same recording.
    private val timedQueue = java.util.IdentityHashMap<MediaItem, AudioMoment>()

    fun playMoments(entries: List<AudioMoment>) {
        if (entries.isEmpty()) return
        if (currentRoom.value != null) {
            Toast.makeText(context, uiText(R.string.ui_leave_the_live_room_to_play_moments), Toast.LENGTH_SHORT).show()
            return
        }
        leaveFlow()
        radioJob?.cancel()
        isRadioMode = false
        timedQueue.clear()
        queue.clear()
        for (moment in entries) {
            val track = TrackMetadata.sanitizeItem(moment.track)
            queue.add(track)
            timedQueue[track] = moment
        }
        playQueueItemAt(0)
    }

    fun playMoment(moment: AudioMoment) {
        if (currentRoom.value != null) {
            Toast.makeText(context, uiText(R.string.ui_leave_the_live_room_to_play_a_moment), Toast.LENGTH_SHORT).show()
            return
        }
        if (timedQueue.isNotEmpty() || !seekLoadedMoment(moment)) {
            playAtPosition(moment.track, null, moment.startMs)
        }
        playbackBridge.setMomentLoop(moment)
    }

    private fun seekLoadedMoment(moment: AudioMoment): Boolean {
        val controller = player ?: return false
        if (resumePending || isResolvingStream || controller.playerError != null ||
            controller.playbackState == Player.STATE_IDLE ||
            controller.currentMediaItem?.mediaId != moment.track.id || activeExpectedMediaId != moment.track.id
        ) return false
        stopMomentLoop()
        seekToMs(moment.startMs)
        shouldAutoPlayWhenReady = true
        _isManuallyPaused.value = false
        controller.play()
        return true
    }

    private fun armQueuedMoment(moment: AudioMoment, token: Long) {
        playbackBridge.setMomentLoop(moment) {
            if (token == playbackNonce) advanceToNextTrack(isUserSkip = false)
        }
    }

    private fun checkMomentSeek(position: Long) {
        val loop = momentLoop.value ?: return
        if (position < loop.startMs || position >= (loop.endMs ?: return)) stopMomentLoop()
    }

    val sleepDeadline = playbackBridge.sleepDeadline
    fun setSleepTimer(minutes: Int) = playbackBridge.setSleepTimer(minutes)
    private val _isEqualizerOpen = MutableStateFlow(false)
    val isEqualizerOpen = _isEqualizerOpen.asStateFlow()

    val downloadedTracks = downloadManager.downloadedTracks
    val downloadedIds = downloadManager.downloadedIds
    val activeDownloadTasks = downloadManager.activeTasks
    val totalDownloadStorageBytes = downloadManager.totalStorageBytes

    private val _isImportPlaylistOpen = MutableStateFlow(false)
    val isImportPlaylistOpen = _isImportPlaylistOpen.asStateFlow()

    private val _importState = MutableStateFlow(PlaylistImportUiState())
    val importState = _importState.asStateFlow()

    private var importFetchJob: Job? = null

    private val _sharePlaylistState = MutableStateFlow(PlaylistShareUiState())
    val sharePlaylistState = _sharePlaylistState.asStateFlow()
    private var sharePlaylistJob: Job? = null

    private val follows = MutableStateFlow(store.followedArtists())
    val followedArtists = follows.asStateFlow()

    private val _activeArtistName = MutableStateFlow<String?>(null)
    val activeArtistName = _activeArtistName.asStateFlow()

    private val _isArtistLoading = MutableStateFlow(false)
    val isArtistLoading = _isArtistLoading.asStateFlow()

    private var artistJob: Job? = null

    private val _activeRemotePlaylist = MutableStateFlow<YtmPlaylistItem?>(null)
    val activeRemotePlaylist = _activeRemotePlaylist.asStateFlow()

    private val _remotePlaylistTracks = MutableStateFlow<List<MediaItem>>(emptyList())
    val remotePlaylistTracks = _remotePlaylistTracks.asStateFlow()

    private val _isRemotePlaylistLoading = MutableStateFlow(false)
    val isRemotePlaylistLoading = _isRemotePlaylistLoading.asStateFlow()

    private var remotePlaylistJob: Job? = null

    val userProfile = authRepository.userProfile
    val isSyncing = cloudSync.isSyncing
    val isAuthBusy = authRepository.isAuthBusy
    enum class SignInStage { SIGNING_IN, SYNCING, READY, PENDING }
    private val _signInStage = MutableStateFlow<SignInStage?>(null)
    val signInStage = _signInStage.asStateFlow()
    val lastSyncedAt = cloudSync.lastSyncedAt
    val officialUpdatesEnabled = updateRepository.enabled
    val updateState = updateRepository.state
    private val _isUpdateCheckSheetOpen = MutableStateFlow(false)
    val isUpdateCheckSheetOpen = _isUpdateCheckSheetOpen.asStateFlow()

    val lobbyRooms = listeningRoomRepo.rooms
    val isLobbyLoading = listeningRoomRepo.isLobbyLoading
    val currentRoom = listeningRoomRepo.currentRoom
    val isRoomHost = listeningRoomRepo.isHost
    val roomClosedNotice = listeningRoomRepo.roomClosedNotice

    private val _isRoomStageOpen = MutableStateFlow(false)
    val isRoomStageOpen = _isRoomStageOpen.asStateFlow()

    private val _isRoomBusy = MutableStateFlow(false)
    val isRoomBusy = _isRoomBusy.asStateFlow()

    private val _roomErrorMessage = MutableStateFlow<String?>(null)
    val roomErrorMessage = _roomErrorMessage.asStateFlow()

    private val _activeMood = MutableStateFlow("all")
    val activeMood = _activeMood.asStateFlow()
    private val _loadingMood = MutableStateFlow<String?>(null)
    val loadingMood = _loadingMood.asStateFlow()
    private var moodLoadJob: Job? = null

    private val _discoverMixTitle = MutableStateFlow("Similar Vibes & Discovery")
    val discoverMixTitle = _discoverMixTitle.asStateFlow()

    private val _isFeedLoading = MutableStateFlow(true)
    val isFeedLoading = _isFeedLoading.asStateFlow()

    @Volatile
    private var cachedYtmHomeShelves: Map<String, List<MediaItem>>? = null

    @Volatile
    private var cachedYtmHomeAtMs: Long = 0L

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults = _searchResults.asStateFlow()

    private val _searchArtists = MutableStateFlow<List<YtmArtistItem>>(emptyList())
    val searchArtists = _searchArtists.asStateFlow()

    private val _searchPlaylists = MutableStateFlow<List<YtmPlaylistItem>>(emptyList())
    val searchPlaylists = _searchPlaylists.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches = _recentSearches.asStateFlow()

    private val _lastSearchedQuery = MutableStateFlow("")
    val lastSearchedQuery = _lastSearchedQuery.asStateFlow()

    private val _activeTab = MutableStateFlow(0)
    val activeTab = _activeTab.asStateFlow()

    private val _greetingQuoteIndex = MutableStateFlow(
        (Calendar.getInstance().get(Calendar.DAY_OF_MONTH) * 7 +
            Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) % 5
    )
    val greetingQuoteIndex = _greetingQuoteIndex.asStateFlow()

    @Volatile private var rediscoverySalt = 0
    private val _smartPlaylists = MutableStateFlow<List<SmartPlaylist>>(emptyList())
    val smartPlaylists = _smartPlaylists.asStateFlow()

    private val _hiddenSmartTracksCount = MutableStateFlow(0)
    val hiddenSmartTracksCount = _hiddenSmartTracksCount.asStateFlow()

    private val _pinnedIds = MutableStateFlow<Set<String>>(emptySet())
    val pinnedIds = _pinnedIds.asStateFlow()

    private val _pinnedSongs = MutableStateFlow<List<MediaItem>>(emptyList())
    val pinnedSongs = _pinnedSongs.asStateFlow()

    private val _notInterestedIds = MutableStateFlow<Set<String>>(emptySet())
    val notInterestedIds = _notInterestedIds.asStateFlow()

    // Detail pages keep their opening order while the live shelves continue ranking plays.
    private val _activeSmartPlaylist = MutableStateFlow<SmartPlaylist?>(null)
    val activeSmartPlaylist = _activeSmartPlaylist.asStateFlow()
    private val _listenAgainDetail = MutableStateFlow<List<MediaItem>>(emptyList())
    val listenAgainDetail = _listenAgainDetail.asStateFlow()

    private val _isListenAgainOpen = MutableStateFlow(false)
    val isListenAgainOpen = _isListenAgainOpen.asStateFlow()

    private val _isPlayerOpen = MutableStateFlow(false)
    val isPlayerOpen = _isPlayerOpen.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering = _isBuffering.asStateFlow()

    private val _isManuallyPaused = MutableStateFlow(true)
    val isManuallyPaused = _isManuallyPaused.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs = _durationMs.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress = _progress.asStateFlow()

    private val _nextUpItem = MutableStateFlow<MediaItem?>(null)
    val nextUpItem = _nextUpItem.asStateFlow()

    private val _queueItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val queueItems = _queueItems.asStateFlow()

    private val _currentQueueIndex = MutableStateFlow(-1)
    val currentQueueIndex = _currentQueueIndex.asStateFlow()

    private val _isQueueOpen = MutableStateFlow(false)
    val isQueueOpen = _isQueueOpen.asStateFlow()

    private val _isShuffleEnabled = MutableStateFlow(false)
    val isShuffleEnabled = _isShuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(0)
    val repeatMode = _repeatMode.asStateFlow()

    private val _lyricsData = MutableStateFlow<LyricsData?>(null)
    val lyricsData = _lyricsData.asStateFlow()

    private val _lyricLines = MutableStateFlow<List<LyricLine>>(emptyList())
    val lyricLines = _lyricLines.asStateFlow()

    private val _isLyricsLoading = MutableStateFlow(false)
    val isLyricsLoading = _isLyricsLoading.asStateFlow()

    private val _isLyricsOpen = MutableStateFlow(false)
    val isLyricsOpen = _isLyricsOpen.asStateFlow()

    private val _isWrappedOpen = MutableStateFlow(false)
    val isWrappedOpen = _isWrappedOpen.asStateFlow()

    private val _showOnboarding = MutableStateFlow(!store.hasCompletedOnboarding())
    val showOnboarding = _showOnboarding.asStateFlow()

    private val _wrappedScope = MutableStateFlow(WrappedScope.YEARLY)
    val wrappedScope = _wrappedScope.asStateFlow()

    private val _wrappedStats = MutableStateFlow<WrappedPeriodStats?>(null)
    val wrappedStats = _wrappedStats.asStateFlow()

    private val _wrappedHasCareerData = MutableStateFlow(false)
    val wrappedHasCareerData = _wrappedHasCareerData.asStateFlow()

    private val _showLyricsTranslation = MutableStateFlow(false)
    val showLyricsTranslation = _showLyricsTranslation.asStateFlow()

    private val _isTranslatingLyrics = MutableStateFlow(false)
    val isTranslatingLyrics = _isTranslatingLyrics.asStateFlow()

    private var player: MediaController? = null
    private var playJob: Job? = null
    private var progressJob: Job? = null
    private var radioJob: Job? = null
    private val flowListen = FlowListen()
    private var feedbackJob: Job? = null
    private var flowStart: Job? = null
    private val _flowActive = MutableStateFlow(false)
    val flowActive = _flowActive.asStateFlow()
    private val _flowStarting = MutableStateFlow(false)
    val flowStarting = _flowStarting.asStateFlow()
    private val _loadingRadio = MutableStateFlow(false)
    val loadingRadio = _loadingRadio.asStateFlow()
    fun canExtendQueue() = RadioQueue.canExtend(currentRoom.value != null, isRoomHost.value, timedQueue.isNotEmpty())
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null
    private var translationJob: Job? = null
    private var prefetchNextJob: Job? = null
    private var queueArtworkJob: Job? = null
    private var warmedArtwork = emptySet<String>()
    private val queue = mutableListOf<MediaItem>()
    private var currentIndex: Int = -1
    private var isRadioMode: Boolean = true
    private var retriedCurrentItem = false
    private var retryCountForCurrentItem = 0
    private var currentStreamSource: String? = null
    private val failedStreamSources = LinkedHashSet<String>()
    @Volatile
    private var shouldAutoPlayWhenReady = false
    @Volatile
    private var playbackNonce = 0L
    private var resumePending = false
    @Volatile
    private var activeExpectedMediaId: String? = null
    @Volatile
    private var isResolvingStream = false
    @Volatile
    private var suppressPauseReset = false
    private var pendingControllerPlay: ((MediaController) -> Unit)? = null
    private var lastTickMs: Long = 0L
    private val sessionHistoryIds = LinkedHashSet<String>()
    private val autoplayRecentIds = LinkedHashSet<String>()
    private val autoplayRecentKeys = LinkedHashSet<String>()
    private val homeKeys = listOf("quick_picks", "for_you", "discover_mix")
    private val personalKeys = homeKeys.toSet()
    private var homeJob: Job? = null
    private var tasteRevision = 0
    private val shelfRequests = mutableMapOf<String, Long>()
    private var nextShelfRequest = 0L
    private val activeQueries = ConcurrentHashMap<String, String>()

    // Curated home feed query pools (single-track artist/song queries)
    private val categoryQueryPool: Map<String, List<String>> = mapOf(
        "new_releases" to listOf(
            "latest Bollywood new songs",
            "new Hindi romantic songs",
            "new English pop singles",
            "latest Punjabi new hits",
            "new official music releases"
        ),
        "trending_hits" to listOf(
            "trending songs official music audio",
            "billboard hot single track official audio",
            "global viral hits audio",
            "top 40 radio hits audio"
        ),
        "chill" to listOf(
            "Atif Aslam songs",
            "Rahat Fateh Ali Khan songs",
            "acoustic songs 2024",
            "lofi chill songs"
        ),
        "pop_hits" to listOf(
            "feel good indie pop songs",
            "Taylor Swift popular songs",
            "Dua Lipa popular songs",
            "Bruno Mars hits"
        ),
        "bollywood" to listOf(
            "Arijit Singh hits",
            "Shreya Ghoshal best songs",
            "Sonu Nigam hit songs",
            "A.R. Rahman classics",
            "Pritam Bollywood hits"
        ),
        "bollywood_90s" to listOf(
            "Kumar Sanu 90s hits",
            "Udit Narayan Alka Yagnik 90s songs",
            "90s Bollywood romantic classics",
            "A.R. Rahman 90s Hindi hits"
        ),
        "punjabi" to listOf(
            "Diljit Dosanjh top songs",
            "Karan Aujla hits",
            "Sidhu Moosewala popular songs",
            "Punjabi pop viral tracks"
        ),
        "hiphop" to listOf(
            "Drake popular songs",
            "Travis Scott songs",
            "AP Dhillon new songs",
            "Sidhu Moosewala songs"
        ),
        "rnb_soul" to listOf(
            "SZA popular songs",
            "The Weeknd popular songs",
            "smooth neo soul grooves",
            "contemporary rnb hits audio"
        ),
        "rock" to listOf(
            "Imagine Dragons songs",
            "Coldplay best songs",
            "classic rock anthems",
            "Linkin Park popular songs"
        ),
        "electronic" to listOf(
            "Alan Walker songs",
            "edm festival club tracks",
            "electro dance banger single"
        ),
        "nostalgia_90s" to listOf(
            "2000s pop rock hit songs",
            "90s classic rock anthems",
            "nostalgic millennial anthems",
            "evergreen 90s vintage hits"
        ),
        "retro_classics" to listOf(
            "Kishore Kumar evergreen classics",
            "Mohammed Rafi Lata Mangeshkar hits",
            "retro classic golden oldies songs"
        ),
        "acoustic" to listOf(
            "acoustic guitar unplugged session",
            "soulful unplugged song official",
            "raw piano vocal ballad",
            "indie folk acoustic songs"
        ),
        "indie" to listOf(
            "rising indie bedroom pop hits",
            "undiscovered indie single gems",
            "indie rock breakthrough songs",
            "dream pop indie tracks"
        )
    )

    private val curatedQuickPickFallbacks = listOf(
        "Arijit Singh hits",
        "Pritam Bollywood hits",
        "Diljit Dosanjh top songs",
        "The Weeknd popular songs",
        "Ed Sheeran top hits",
        "Dua Lipa songs",
        "Coldplay best tracks",
        "Drake popular songs",
        "Karan Aujla hits",
        "AP Dhillon new songs",
        "Shreya Ghoshal best songs",
        "Atif Aslam romantic songs",
        "Taylor Swift popular songs",
        "Bruno Mars hits",
        "Prateek Kuhad acoustic songs",
        "lofi chill beats songs",
        "viral indie pop songs",
        "trending global hits 2024"
    )

    private val firstController = kotlinx.coroutines.CompletableDeferred<Unit>()
    private var controllerRequested = false

    // Keep service creation separate from the first Home layout. A slow or
    // unavailable controller must never hold up setup or cancel the connection.
    internal suspend fun prepareSetupPlayback() {
        preparePlayback()
        kotlinx.coroutines.withTimeoutOrNull(150L) { firstController.await() }
    }

    init {
        viewModelScope.launch {
            likedSongs.drop(1).collect { refreshSmartPlaylists() }
        }
        viewModelScope.launch {
            var roomId: String? = null
            var personalVibe: PlaybackVibe? = null
            currentRoom.collect { room ->
                val entering = roomId != room?.id
                roomId = room?.id
                if (room == null || isRoomHost.value) {
                    personalVibe?.let(playbackBridge::selectVibe)
                    personalVibe = null
                }
                if (room == null) return@collect
                if (entering) {
                    leaveFlow()
                    playbackBridge.resumeEnabled = false
                    stopMomentLoop()
                    if (isRoomHost.value) {
                        if (queue.size == 1) isRadioMode = true
                        refillRadio()
                        if (room.state?.vibe != playbackVibe.value) publishRoomPlayback()
                    } else {
                        radioJob?.cancel()
                        prefetchNextJob?.cancel()
                    }
                }
                if (!isRoomHost.value) {
                    if (personalVibe == null) personalVibe = playbackVibe.value
                    playbackBridge.selectVibe(room.state?.vibe ?: PlaybackVibe.ORIGINAL)
                }
            }
        }
        playbackBridge.register(
            onSkipNext = { advanceToNextTrack(isUserSkip = true) },
            onSkipPrevious = { skipToPrevious() },
            selection = {
                if (currentRoom.value != null || isResolvingStream) null
                else _currentMediaItem.value?.let { it to _positionMs.value }
                    ?: _listenAgain.value.firstOrNull()?.let { it to 0L }
            },
            onRetry = { id, position ->
                val track = _currentMediaItem.value
                if (track?.id == id && !isGuestListeningRoomActive()) {
                    if (isResolvingStream) {
                        shouldAutoPlayWhenReady = true
                        _isManuallyPaused.value = false
                    } else {
                        repository.invalidateStream(id)
                        startPlayback(track, forceRefresh = false, startPositionMs = position)
                    }
                }
            },
            onSleep = {
                shouldAutoPlayWhenReady = false
                _isManuallyPaused.value = true
                if (isGuestListeningRoomActive()) leaveLiveRoom()
                player?.pause()
            }
        )
        viewModelScope.launch(Dispatchers.Default) {
            refreshStoreBackedFlows()
        }
        if (!_showOnboarding.value) {
            store.lastPlayback()?.let { (track, position) -> restorePlayback(track, position) }
        }
        if (!_showOnboarding.value) preparePlayback()
        observeCloudLifecycle()
        viewModelScope.launch {
            userProfile.collectLatest { profile ->
                collaborationFeed.value = CollaborationFeed()
                pendingMoves.value = emptyMap()
                if (profile != null) collaborations.observe(profile.uid)
                    .catch { emit(CollaborationFeed(error = collaborationError(it))) }
                    .collect { feed ->
                        if (userProfile.value?.uid == profile.uid) collaborationFeed.value = feed
                    }
            }
        }
        wireListeningRoomCallbacks()
        if (!_showOnboarding.value) {
            homeJob = if (_musicLanguage.value != MusicLanguage.PERSONAL) {
                loadLanguageFeed(_musicLanguage.value, false)
            } else viewModelScope.launch {
                val cached = withContext(Dispatchers.IO) { store.readHomeShelves()
                    .mapValues { (_, songs) -> songs.filter(TrackMetadata::isFeedSong) }
                    .filterValues { it.isNotEmpty() }
                }
                _categories.value = cached
                if (cached.isNotEmpty()) _isFeedLoading.value = false
                val due = cached.isEmpty() || homeRefreshDue(store.getLastHomeFeedRefreshAtMs(_musicLanguage.value), System.currentTimeMillis())
                val missing = homeKeys.filterNot { it in cached }
                if (due || missing.isNotEmpty()) {
                    homeJob = loadCategories(if (due) homeKeys else missing, forceRotate = due, fullRefresh = due)
                }
            }
        }
        startHomeFeed24hRefreshLoop()
        startOtaUpdateLoop()
    }

    private fun startHomeFeed24hRefreshLoop() {
        viewModelScope.launch {
            while (isActive) {
                val lastAt = store.getLastHomeFeedRefreshAtMs(_musicLanguage.value)
                val now = System.currentTimeMillis()
                val waitMs = if (homeRefreshDue(lastAt, now)) 300_000L
                    else (HOME_FEED_REFRESH_INTERVAL_MS - (now - lastAt)).coerceAtLeast(1000L)
                delay(waitMs)
                refreshFeedIf24hElapsed()
            }
        }
    }

    fun refreshFeedIf24hElapsed() {
        if (_showOnboarding.value || homeJob?.isActive == true) return
        if (homeRefreshDue(store.getLastHomeFeedRefreshAtMs(_musicLanguage.value), System.currentTimeMillis())) refreshHome()
    }

    private fun startOtaUpdateLoop() {
        if (!officialUpdatesEnabled) return
        viewModelScope.launch {
            delay(1_800L)
            if (!_batterySaver.value) {
                updateRepository.checkForUpdates(force = false)
            }
            while (isActive) {
                delay(20 * 60_000L)
                if (!_batterySaver.value) {
                    updateRepository.checkForUpdates(force = false)
                }
            }
        }
    }

    fun openUpdateCheckSheet() {
        if (!officialUpdatesEnabled) return
        if (updateState.value.isOptionalAvailable) {
            updateRepository.reopenOptionalUpdate()
            return
        }
        _isUpdateCheckSheetOpen.value = true
        retryManualUpdateCheck()
    }

    fun retryManualUpdateCheck() {
        if (!officialUpdatesEnabled) return
        if (updateState.value.isChecking) return
        viewModelScope.launch {
            updateRepository.checkForUpdates(force = true)
        }
    }

    fun closeUpdateCheckSheet() {
        _isUpdateCheckSheetOpen.value = false
    }

    fun dismissOptionalUpdate() {
        updateRepository.dismissOptionalUpdate()
    }

    fun startAppUpdate() {
        if (!officialUpdatesEnabled) return
        val url = updateState.value.downloadUrl
        if (url.isNullOrBlank()) {
            Toast.makeText(context, uiText(R.string.ui_release_download_link_is_not_available_yet), Toast.LENGTH_SHORT).show()
            return
        }
        viewModelScope.launch {
            updateRepository.startUpdate(url)
        }
    }

    fun retryPendingUpdateInstall() {
        updateRepository.retryPendingApkInstall()
    }

    fun onAppResumedForUpdate() {
        if (updateState.value.downloadPhase == UpdateDownloadPhase.NEEDS_PERMISSION &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            context.packageManager.canRequestPackageInstalls()
        ) {
            updateRepository.retryPendingApkInstall()
        }
        refreshFeedIf24hElapsed()
    }

    private fun observeCloudLifecycle() {
        viewModelScope.launch {
            cloudSync.cloudAppliedEvents.collect {
                refreshStoreBackedFlows()
                if (!_showOnboarding.value && homeJob?.isActive != true) {
                    loadCategories(personalKeys.toList())
                }
            }
        }
        viewModelScope.launch {
            authRepository.accountDeletedEvents.collect {
                stopPlayback()
                refreshStoreBackedFlows()
            }
        }
    }

    private val localBackup by lazy { LocalBackup(context, store) }
    private val backupStatus = MutableStateFlow(BackupState())
    val backupState = backupStatus.asStateFlow()
    private var pendingBackup: LocalBackup.Snapshot? = null

    fun dismissBackup() {
        if (backupStatus.value.busy != null) return
        pendingBackup = null
        backupStatus.value = BackupState()
    }

    private fun backupTask(label: String, failure: String, task: suspend () -> BackupState) {
        if (backupStatus.value.busy != null) return
        backupStatus.value = BackupState(busy = label)
        viewModelScope.launch {
            backupStatus.value = try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pendingBackup = null
                BackupState(message = (e as? BackupProblem)?.message ?: failure, error = true)
            }
        }
    }

    fun exportBackup(uri: android.net.Uri) = backupTask(
        "Saving backup", "Could not save the backup. Check free space and choose a writable folder."
    ) {
        checkpointPlayback()
        flushListeningTick(continuing = player?.isPlaying == true)
        listeningWrite?.join()
        val info = withContext(Dispatchers.IO) {
            cloudSync.withLibraryLock {
                equalizerEngine.flushForBackup()
                localBackup.export(uri, downloadedTracks.value.map { it.item })
            }
        }
        BackupState(message = "Backup saved with " + info.playlists + " playlists and " + info.likes + " liked songs.")
    }

    fun previewBackup(uri: android.net.Uri) = backupTask(
        "Checking file", "Could not read this file. Choose a complete Breeze JSON backup."
    ) {
        val backup = withContext(Dispatchers.IO) { localBackup.read(uri) }
        pendingBackup = backup
        BackupState(preview = backup.preview)
    }

    fun restoreBackup(download: Boolean) {
        val backup = pendingBackup ?: return
        backupTask("Restoring library", "Could not finish restoring. Check your library and try again.") {
            pendingBackup = null
            cloudSync.withLibraryLock {
                if (currentRoom.value != null) throw BackupProblem("Leave your live room before restoring.")
                checkpointPlayback()
                stopPlayback(clearSaved = false)
                listeningWrite?.join()
                try {
                    withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                        synchronized(store) {
                            equalizerEngine.restorePreferences { localBackup.replace(backup) }
                            libraryRevision++
                        }
                        savedMoments.value = store.readMoments()
                        _playlistGridView.value = store.getPlaylistGridView()
                        _wrappedStats.value = null
                        refreshStoreBackedFlows()
                    }
                } finally {
                    store.lastPlayback()?.let { (track, position) -> restorePlayback(track, position) }
                }
            }
            tasteRevision++
            sessionHistoryIds.clear()
            _categories.value = _categories.value - personalKeys
            refreshHome()
            val result = if (download) {
                runCatching { downloadManager.downloadTracks(backup.downloads) }
                    .fold({ " Queued $it downloads." }, { " Downloads could not start." })
            } else ""
            BackupState(message = "Library and settings restored.$result")
        }
    }

    private fun refreshStoreBackedFlows() {
        follows.value = store.followedArtists()
        _listenAgain.value = store.getHistory()
        store.refreshLikes()
        _playlists.value = store.getPlaylists()
        _totalSongsListened.value = store.getTotalSongsListened()
        _totalListeningMs.value = store.getTotalListeningMs()
        _themeMode.value = store.getThemeMode()
        _accentId.value = store.getAccentId()
        _audioQuality.value = store.getAudioQuality()
        _glassEnabled.value = store.isGlassEnabled()
        _batterySaver.value = store.isBatterySaver()
        _lyricsEnabled.value = store.isLyricsEnabled()
        if (!areLyricsAvailable) {
            clearActiveLyrics()
        }
        if (_batterySaver.value) {
            leaveLiveRoom(endHosted = false)
            listeningRoomRepo.stopLobbyListener()
        }
        _recentSearches.value = store.getRecentSearches()
        _pinnedIds.value = store.getPinnedTrackIds()
        _pinnedSongs.value = store.getPinnedSongs()
        _notInterestedIds.value = store.getNotInterestedIds()
        refreshSmartPlaylists()
        if (!_batterySaver.value && _listenAgain.value.isNotEmpty()) {
            repository.prefetchBatch(_listenAgain.value, _audioQuality.value, maxCount = 2)
        }
    }

    private var smartRefresh: Job? = null
    private var publishedMixSalt = rediscoverySalt

    @Synchronized
    private fun refreshSmartPlaylists(afterPlayback: Boolean = false) {
        smartRefresh?.cancel()
        val salt = rediscoverySalt
        smartRefresh = viewModelScope.launch(Dispatchers.Default) {
            // Coalesce rapid skips while still recording each play immediately.
            if (afterPlayback) delay(1300L)
            val hidden = store.getSmartPlaylistBlacklistSet().size
            val mixes = SmartPlaylistEngine.buildAll(store, salt)
            if (isActive) {
                val edited = hidden != _hiddenSmartTracksCount.value
                val remixed = salt != publishedMixSalt
                publishedMixSalt = salt
                _hiddenSmartTracksCount.value = hidden
                _smartPlaylists.value = mixes
                // Explicit hide, restore, and reshuffle actions still take effect immediately.
                val open = _activeSmartPlaylist.value
                if (open != null && (edited || (remixed && open.type == SmartPlaylistType.REDISCOVERY_MIX))) {
                    _activeSmartPlaylist.compareAndSet(open, mixes.firstOrNull { it.type == open.type })
                }
            }
        }
    }

    fun openSmartPlaylist(type: SmartPlaylistType) {
        // Use the snapshot already refreshed on history, likes and library changes.
        _isListenAgainOpen.value = false
        _activeSmartPlaylist.value = _smartPlaylists.value.firstOrNull { it.type == type }
    }

    fun closeSmartPlaylist() {
        _activeSmartPlaylist.value = null
    }

    fun openListenAgainDetail() {
        _activeSmartPlaylist.value = null
        _listenAgainDetail.value = _listenAgain.value
        _isListenAgainOpen.value = true
    }

    fun closeListenAgainDetail() {
        _isListenAgainOpen.value = false
    }

    fun reshuffleRediscoveryMix() {
        rediscoverySalt += 1
        refreshSmartPlaylists()
    }

    fun hideTrackFromSmartPlaylists(song: MediaItem) {
        store.hideFromSmartPlaylists(song.id)
        refreshSmartPlaylists()
        cloudSync.schedulePush()
        Toast.makeText(context, "Hidden \"${song.title}\" from Smart Playlists", Toast.LENGTH_SHORT).show()
    }

    fun restoreHiddenSmartTracks() {
        store.restoreSmartPlaylistBlacklist()
        refreshSmartPlaylists()
        cloudSync.schedulePush()
        Toast.makeText(context, uiText(R.string.ui_restored_hidden_smart_playlist_tracks), Toast.LENGTH_SHORT).show()
    }

    fun playSmartPlaylist(
        tracks: List<MediaItem>,
        startIndex: Int = 0,
        shuffle: Boolean = false
    ) {
        if (tracks.isEmpty()) return
        val ordered = if (shuffle) {
            _isShuffleEnabled.value = true
            tracks.shuffled()
        } else {
            _isShuffleEnabled.value = false
            val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
            if (safeIdx == 0) tracks else tracks.subList(safeIdx, tracks.size) + tracks.subList(0, safeIdx)
        }
        playMedia(ordered.first(), ordered)
    }

    internal suspend fun freshPlaylist(sources: List<List<MediaItem>>): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val known = playlists.value.asSequence().flatMap { it.songs.asSequence() } +
                likedSongs.value + pinnedSongs.value + listenAgain.value
            com.dpx.breeze.data.PlaylistMixer.discover(
                sources, known, store.getNotInterestedIds() + store.getSmartPlaylistBlacklistSet(),
                radio = { repository.getUpNextRadio(it.id, it.title, it.artist) },
                catalog = repository::popularArtistSongs
            )
        }

    fun saveSmartPlaylistToLibrary(name: String, tracks: List<MediaItem>) {
        if (name.isBlank() || tracks.isEmpty()) return
        createPlaylist(name, tracks)
        Toast.makeText(context, uiText(R.string.ui_saved_x1_to_playlists, name), Toast.LENGTH_SHORT).show()
    }

    fun playNext(song: MediaItem) {
        val clean = TrackMetadata.sanitizeItem(song)
        if (_currentMediaItem.value == null || queue.isEmpty() || currentIndex !in queue.indices) {
            playMedia(clean)
            return
        }
        // Remove any upcoming duplicate first so Play Next moves it cleanly right after current track
        val upcomingStart = currentIndex + 1
        if (upcomingStart < queue.size) {
            for (i in queue.lastIndex downTo upcomingStart) {
                if (queue[i].id == clean.id) queue.removeAt(i)
            }
        }
        val insertAt = (currentIndex + 1).coerceAtMost(queue.size)
        queue.add(insertAt, clean)
        syncNextUpPreview()
        Toast.makeText(context, uiText(R.string.ui_playing_next_x1, clean.title), Toast.LENGTH_SHORT).show()
    }

    fun addToQueueEnd(song: MediaItem) {
        val clean = TrackMetadata.sanitizeItem(song)
        if (_currentMediaItem.value == null || queue.isEmpty() || currentIndex !in queue.indices) {
            playMedia(clean)
            return
        }
        if (queue.none { it.id == clean.id }) {
            queue.add(clean)
            syncNextUpPreview()
        }
        Toast.makeText(context, uiText(R.string.ui_added_x1_to_queue, clean.title), Toast.LENGTH_SHORT).show()
    }

    fun enqueuePlaylist(playlist: UserPlaylist) {
        val cleanTracks = playlist.songs.map { TrackMetadata.sanitizeItem(it) }.filter { it.id.isNotBlank() }
        if (cleanTracks.isEmpty()) return
        if (_currentMediaItem.value == null || queue.isEmpty() || currentIndex !in queue.indices) {
            playSmartPlaylist(cleanTracks, startIndex = 0, shuffle = false)
            return
        }
        var addedCount = 0
        for (track in cleanTracks) {
            if (queue.none { it.id == track.id }) {
                queue.add(track)
                addedCount++
            }
        }
        if (addedCount > 0) {
            syncNextUpPreview()
        }
        val msg = if (addedCount > 0) {
            "Added $addedCount ${if (addedCount == 1) "track" else "tracks"} from \"${playlist.name}\" to queue"
        } else {
            "Tracks from \"${playlist.name}\" are already in queue"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun startTrackRadio(song: MediaItem) {
        playMedia(song, contextQueue = null)
        Toast.makeText(context, uiText(R.string.ui_starting_radio_from_x1, song.title), Toast.LENGTH_SHORT).show()
    }

    fun togglePinTrack(song: MediaItem) {
        val (nowPinned, updatedIds) = store.togglePinTrack(TrackMetadata.sanitizeItem(song))
        _pinnedIds.value = updatedIds
        _pinnedSongs.value = store.getPinnedSongs()
        cloudSync.schedulePush()
        Toast.makeText(
            context,
            if (nowPinned) "Pinned to Home: ${song.title}" else uiText(R.string.ui_unpinned_from_home),
            Toast.LENGTH_SHORT
        ).show()
    }

    class RemovalRequest(val title: String, val message: String, internal val remove: () -> Unit)

    private val _pendingRemoval = MutableStateFlow<RemovalRequest?>(null)
    val pendingRemoval = _pendingRemoval.asStateFlow()

    fun resolveRemoval(request: RemovalRequest, confirmed: Boolean) {
        if (_pendingRemoval.compareAndSet(request, null) && confirmed) request.remove()
    }

    fun removeFromHistory(song: MediaItem) {
        _pendingRemoval.value = RemovalRequest("Remove from history?", "Remove \""+song.title+"\" from Listen Again and history?") {
            removeHistoryEntry(song.id)
        }
    }

    private fun removeHistoryEntry(videoId: String) {
        _listenAgain.value = store.removeFromHistory(videoId)
        _listenAgainDetail.value = _listenAgainDetail.value.filterNot { it.id == videoId }
        refreshSmartPlaylists()
        cloudSync.schedulePush()
        Toast.makeText(context, uiText(R.string.ui_removed_from_history), Toast.LENGTH_SHORT).show()
    }

    suspend fun hiddenTrackDetails(ids: Set<String>) = withContext(Dispatchers.IO) {
        store.hiddenTrackDetails(ids)
    }

    fun restoreNotInterested(ids: Set<String>) {
        if (ids.isEmpty()) return
        _notInterestedIds.value = store.restoreNotInterested(ids)
        refreshSmartPlaylists()
        cloudSync.schedulePush()
        refreshHome()
    }

    fun markNotInterested(song: MediaItem) {
        val updated = store.markNotInterested(song)
        _notInterestedIds.value = updated
        // Filter out from loaded home categories & upcoming queue immediately
        _categories.value = _categories.value.mapValues { (_, list) ->
            list.filterNot { it.id in updated }
        }
        val curId = _currentMediaItem.value?.id
        if (currentIndex >= 0) {
            var changed = false
            for (i in queue.lastIndex downTo (currentIndex + 1)) {
                if (queue[i].id == song.id) {
                    queue.removeAt(i)
                    changed = true
                }
            }
            if (changed) syncNextUpPreview()
        }
        refreshSmartPlaylists()
        cloudSync.schedulePush()
        if (song.id == curId) {
            Toast.makeText(context, uiText(R.string.ui_skipped_marked_not_interested), Toast.LENGTH_SHORT).show()
            advanceToNextTrack(isUserSkip = true)
        } else {
            Toast.makeText(context, uiText(R.string.ui_hidden_from_feed_upcoming_queue), Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleDownloadTrack(song: MediaItem) {
        val task = activeDownloadTasks.value[song.id]
        when {
            downloadManager.isDownloaded(song.id) -> removeDownload(song.id)
            task != null && task.status != DownloadStatus.FAILED -> downloadManager.cancelTracks(listOf(song))
            else -> downloadManager.downloadTrack(song)
        }
    }

    fun downloadCollection(label: String, tracks: List<MediaItem>) {
        if (tracks.isEmpty()) return
        val uniqueTracks = tracks.distinctBy { it.id }
        val activeMap = downloadManager.activeTasks.value
        val dlIds = downloadManager.downloadedIds.value
        val anyMissingOrFailed = uniqueTracks.any { t ->
            val st = activeMap[t.id]?.status
            t.id !in dlIds && (st == null || st == DownloadStatus.FAILED)
        }
        if (anyMissingOrFailed) {
            val queuedCount = downloadManager.downloadTracks(uniqueTracks)
            if (queuedCount > 0) {
                Toast.makeText(
                    context,
                    "Downloading $queuedCount ${if (queuedCount == 1) "track" else "tracks"} from $label",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        val anyRunning = uniqueTracks.any { t ->
            val st = activeMap[t.id]?.status
            st == DownloadStatus.QUEUED || st == DownloadStatus.DOWNLOADING
        }
        if (anyRunning) {
            downloadManager.cancelTracks(uniqueTracks)
            Toast.makeText(context, "Paused downloads for $label", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(context, "All ${uniqueTracks.size} tracks in $label are offline", Toast.LENGTH_SHORT).show()
    }

    fun openImportPlaylist(initialUrl: String = "") {
        if (_isImportPlaylistOpen.value) return
        importFetchJob?.cancel()
        _importState.value = PlaylistImportUiState(inputUrl = initialUrl)
        _isImportPlaylistOpen.value = true
        if (initialUrl.isNotBlank()) {
            fetchImportPlaylist(initialUrl)
        }
    }

    fun closeImportPlaylist() {
        importFetchJob?.cancel()
        _isImportPlaylistOpen.value = false
    }

    fun resetImportPlaylist() {
        importFetchJob?.cancel()
        _importState.value = PlaylistImportUiState()
    }

    fun updateImportInput(url: String) {
        _importState.value = _importState.value.copy(inputUrl = url, errorMessage = null)
    }

    fun fetchImportPlaylist(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        importFetchJob?.cancel()
        _importState.value = PlaylistImportUiState(
            status = PlaylistImportStatus.FETCHING,
            inputUrl = trimmed,
            stageLabel = "Inspecting link..."
        )
        importFetchJob = viewModelScope.launch {
            val result = playlistImportRepository.fetchPlaylistPreview(trimmed) { fetched, total, label ->
                _importState.value = _importState.value.copy(
                    fetchedCount = fetched,
                    totalCount = total,
                    stageLabel = label
                )
            }
            when (result) {
                is PlaylistImportFetchResult.Success -> {
                    _importState.value = _importState.value.copy(
                        status = PlaylistImportStatus.PREVIEW,
                        preview = result.preview,
                        fetchedCount = result.preview.songs.size,
                        totalCount = result.preview.songs.size,
                        errorMessage = null
                    )
                }
                is PlaylistImportFetchResult.Error -> {
                    _importState.value = _importState.value.copy(
                        status = PlaylistImportStatus.ERROR,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun confirmImportPlaylist(
        customName: String,
        selectedTracks: List<MediaItem>
    ) {
        val preview = _importState.value.preview ?: return
        val tracksToSave = selectedTracks.ifEmpty { preview.songs }
        val finalName = customName.trim().ifBlank { preview.name }
        _importState.value = _importState.value.copy(status = PlaylistImportStatus.IMPORTING)
        _playlists.value = store.createImportedPlaylist(
            name = finalName,
            songs = tracksToSave,
            sourceUrl = preview.sourceUrl
        )
        cloudSync.schedulePush()
        _importState.value = _importState.value.copy(status = PlaylistImportStatus.SUCCESS)
        Toast.makeText(
            context,
            "Imported \"$finalName\" (${tracksToSave.size} tracks)",
            Toast.LENGTH_SHORT
        ).show()
        _isImportPlaylistOpen.value = false
    }

    fun openSharePlaylist(playlist: UserPlaylist) {
        if (playlist.collaboration != null) return
        sharePlaylistJob?.cancel()
        if (playlist.songs.isEmpty()) {
            _sharePlaylistState.value = PlaylistShareUiState(
                playlist = playlist,
                isPublishing = false,
                errorMessage = "Add tracks to \"${playlist.name}\" before sharing."
            )
            return
        }
        _sharePlaylistState.value = PlaylistShareUiState(
            playlist = playlist,
            isPublishing = true
        )
        sharePlaylistJob = viewModelScope.launch {
            val res = playlistImportRepository.publishSharedPlaylist(playlist)
            if (_sharePlaylistState.value.playlist?.id != playlist.id) return@launch
            res.onSuccess { shared ->
                _sharePlaylistState.value = PlaylistShareUiState(
                    playlist = playlist,
                    isPublishing = false,
                    result = shared
                )
            }.onFailure { err ->
                _sharePlaylistState.value = PlaylistShareUiState(
                    playlist = playlist,
                    isPublishing = false,
                    errorMessage = err.localizedMessage ?: "Failed to share playlist."
                )
            }
        }
    }

    fun closeSharePlaylist() {
        sharePlaylistJob?.cancel()
        _sharePlaylistState.value = PlaylistShareUiState()
    }

    fun removeDownload(trackId: String) {
        val entry = downloadedTracks.value.firstOrNull { it.item.id == trackId }
        if (entry == null) {
            activeDownloadTasks.value[trackId]?.let { downloadManager.cancelTracks(listOf(it.item)) }
            return
        }
        _pendingRemoval.value = RemovalRequest(
            "Remove download?",
            "Delete \"" + entry.item.title + "\" from this device? It will stay in your playlists."
        ) {
            if (entry in downloadedTracks.value) {
                downloadManager.removeDownload(trackId)
                Toast.makeText(context, uiText(R.string.ui_removed_from_offline_downloads), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun clearAllDownloads() {
        downloadManager.clearAllDownloads()
        Toast.makeText(context, uiText(R.string.ui_cleared_all_offline_downloads), Toast.LENGTH_SHORT).show()
    }

    private val directoryOpen = MutableStateFlow(false)
    val artistDirectoryOpen = directoryOpen.asStateFlow()
    fun showArtists(show: Boolean) { directoryOpen.value = show }


    fun toggleArtistFollow(artist: YtmArtistItem) {
        if (!artist.id.startsWith("UC")) return
        follows.value = ArtistDirectory.toggle(follows.value, artist)
        store.saveFollowedArtists(follows.value)
    }

    private val directory by lazy {
        context.assets.open("artist_directory.tsv").bufferedReader().useLines(ArtistDirectory::parse)
    }

    private val preferencePortraits by lazy { ArtistDirectory.preferencePortraits(directory) }

    internal suspend fun loadPreferencePortraits() = withContext(Dispatchers.IO) { preferencePortraits }

    internal suspend fun artistBrowser() = withContext(Dispatchers.Default) {
        ArtistDirectory.Browser(directory, store.musicTaste().artists.toSet())
    }

    private val profiles = android.util.LruCache<String, Pair<Long, ArtistProfileResult>>(24)

    internal suspend fun artistOverview(artist: YtmArtistItem): ArtistProfileResult {
        val now = android.os.SystemClock.elapsedRealtime()
        profiles.get(artist.id)?.let { (time, result) ->
            if (now - time < 30 * 60_000L) return result
        }
        val result = repository.getArtistProfile(artist.id, artist.name)
        if (result.topTracks.isNotEmpty() || result.singles.items.isNotEmpty()) {
            profiles.put(artist.id, now to result)
        }
        return result
    }

    internal suspend fun moreReleases(page: ReleasePage, artist: String) = repository.artistReleases(page, artist)

    private val profileState = MutableStateFlow<ArtistProfileResult?>(null)
    val artistProfile = profileState.asStateFlow()

    fun openArtist(rawArtistName: String) {
        val primary = TrackMetadata.cleanArtist(rawArtistName)
            .split(",", "&", "•", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
        if (primary.isNotBlank()) openArtist(YtmArtistItem("", primary))
    }

    fun openArtist(artist: YtmArtistItem) {
        closePlayer()
        artistJob?.cancel()
        closeRemotePlaylist()
        _activeArtistName.value = artist.name
        profileState.value = ArtistProfileResult(artist)
        _isArtistLoading.value = true
        artistJob = viewModelScope.launch {
            try {
                val resolved = withContext(Dispatchers.Default) {
                    val entries = directory.values.asSequence().flatten()
                    if (artist.id.isNotBlank()) entries.firstOrNull { it.id == artist.id } ?: artist
                    else {
                        val name = ArtistDirectory.key(artist.name)
                        entries.firstOrNull { ArtistDirectory.key(it.name) == name } ?: artist
                    }
                }
                val overview = if (resolved.id.isNotBlank()) artistOverview(resolved)
                    else repository.getArtistProfile(null, artist.name)
                if (!isActive) return@launch
                val summary = overview.copy(artist = overview.artist.copy(
                    thumbnailUrl = resolved.thumbnailUrl ?: overview.artist.thumbnailUrl
                ))
                profileState.value = summary
                val mixes = async {
                    try { repository.artistMixes(artist.name) }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { emptyList() }
                }
                val tracks = repository.artistSongs(summary)
                if (!isActive) return@launch
                val full = summary.copy(topTracks = (tracks + summary.topTracks).distinctBy { it.id })
                profileState.value = full
                _isArtistLoading.value = false
                val playlists = mixes.await()
                if (isActive) profileState.value = full.copy(
                    playlists = ArtistDirectory.mixes(artist.name, full.playlists + playlists)
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Keep the overview playable if a later catalog request failed.
            } finally {
                if (isActive) _isArtistLoading.value = false
            }
        }
    }

    fun closeArtist() {
        artistJob?.cancel()
        _isArtistLoading.value = false
        _activeArtistName.value = null
    }

    fun openRemotePlaylist(playlist: YtmPlaylistItem) {
        _activeRemotePlaylist.value = playlist
        _remotePlaylistTracks.value = emptyList()
        _isRemotePlaylistLoading.value = true
        remotePlaylistJob?.cancel()
        remotePlaylistJob = viewModelScope.launch {
            try {
                val fetched = repository.getRemotePlaylist(playlist.id)
                _remotePlaylistTracks.value = fetched?.tracks.orEmpty()
                if (!fetched?.thumbnailUrl.isNullOrBlank() && playlist.thumbnailUrl.isNullOrBlank()) {
                    _activeRemotePlaylist.value = playlist.copy(thumbnailUrl = fetched?.thumbnailUrl)
                }
            } catch (_: Exception) {
                _remotePlaylistTracks.value = emptyList()
            } finally {
                _isRemotePlaylistLoading.value = false
            }
        }
    }

    fun closeRemotePlaylist() {
        remotePlaylistJob?.cancel()
        _isRemotePlaylistLoading.value = false
        _activeRemotePlaylist.value = null
    }

    fun musicTaste(): MusicTaste = store.musicTaste()

    suspend fun searchFavoriteArtists(query: String): List<YtmArtistItem> =
        withTimeoutOrNull(4500L) { repository.searchFavoriteArtists(query) }.orEmpty()

    fun saveMusicTaste(taste: MusicTaste) {
        tasteRevision++
        homeJob?.cancel()
        store.saveMusicTaste(taste)
        _categories.value = _categories.value - personalKeys
        _isFeedLoading.value = _categories.value.isEmpty()
        refreshHome()
    }

    fun completeOnboarding(glass: Boolean, theme: String) {
        preparePlayback()
        // Sign-in may have restored an older preference during setup.
        if (store.isGlassEnabled() != glass) store.setGlassEnabled(glass)
        _glassEnabled.value = glass
        if (store.getThemeMode() != theme) store.setThemeMode(theme)
        _themeMode.value = theme
        if (theme != "amoled" && _batterySaver.value) {
            store.setBatterySaver(false)
            _batterySaver.value = false
        }
        store.completeOnboarding()
        _showOnboarding.value = false
        if (homeJob == null) refreshHome()
    }

    fun signInWithGoogle(activity: ComponentActivity) {
        if (isAuthBusy.value || _signInStage.value != null) return
        viewModelScope.launch {
            var started = 0L
            try {
                authRepository.signInWithGoogle(activity) {
                    started = android.os.SystemClock.elapsedRealtime()
                    _signInStage.value = SignInStage.SIGNING_IN
                }.getOrElse { err ->
                    if (err !is AuthCancelledException && err !is CancellationException) {
                        Toast.makeText(context, err.localizedMessage ?: uiText(R.string.ui_google_sign_in_failed), Toast.LENGTH_LONG).show()
                    }
                    return@launch
                }
                _signInStage.value = SignInStage.SYNCING
                // Run the merge during the animation. A slow network must not trap the user.
                val synced = withTimeoutOrNull(15_000L) {
                    withContext(Dispatchers.IO) { cloudSync.syncAfterSignIn(notifyApplied = false) }
                } == true
                // The local import may have succeeded even if the final cloud write timed out.
                refreshStoreBackedFlows()
                if (!_showOnboarding.value && homeJob?.isActive != true) loadCategories(personalKeys.toList())
                delay((2_600L - (android.os.SystemClock.elapsedRealtime() - started)).coerceAtLeast(0L))
                _signInStage.value = if (synced) SignInStage.READY else SignInStage.PENDING
                delay(if (synced) 500L else 1_600L)
                if (!synced) {
                    Toast.makeText(context, uiText(R.string.ui_signed_in_backup_sync_incomplete_retry_in_settings), Toast.LENGTH_LONG).show()
                }
            } finally {
                _signInStage.value = null
            }
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            val ok = cloudSync.syncNow()
            val msg = if (ok) "Cloud backup synced" else "Sync failed — check connection"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            val result = authRepository.signOut()
            result.onSuccess {
                Toast.makeText(context, uiText(R.string.ui_signed_out), Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.localizedMessage ?: uiText(R.string.ui_sign_out_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun deleteAccount(activity: ComponentActivity, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val result = authRepository.deleteAccount(activity)
            result.onSuccess {
                Toast.makeText(
                    context,
                    uiText(R.string.ui_account_cloud_data_deleted),
                    Toast.LENGTH_SHORT
                ).show()
                onComplete()
            }.onFailure { err ->
                if (err !is AuthCancelledException) {
                    Toast.makeText(
                        context,
                        err.localizedMessage ?: uiText(R.string.ui_account_deletion_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    fun flushCloudSync() {
        flushListeningTick(continuing = player?.isPlaying == true, push = true)
    }

    private fun pickDistinctQueriesForCategory(
        category: String,
        count: Int,
        forceRotate: Boolean = false
    ): List<String> {
        val pool = if (category == "quick_picks") {
            curatedQuickPickFallbacks
        } else {
            categoryQueryPool[category] ?: return listOf("popular single music songs")
        }
        if (pool.size <= count) return pool.shuffled()
        val prev = activeQueries[category]
        val shuffled = pool.shuffled().toMutableList()
        if (forceRotate && prev != null && shuffled.firstOrNull() == prev) {
            shuffled.add(shuffled.removeAt(0))
        }
        return shuffled.take(count)
    }

    private suspend fun getYtmHomeShelvesCached(forceRefresh: Boolean): Map<String, List<MediaItem>> {
        val now = System.currentTimeMillis()
        val existing = cachedYtmHomeShelves
        if (!forceRefresh && existing != null && (now - cachedYtmHomeAtMs) < 15 * 60_000L) {
            return existing
        }
        val fetched = try {
            withTimeoutOrNull(5000L) { repository.getYtmHomeShelves() }.orEmpty()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { emptyMap() }
        if (fetched.isNotEmpty()) {
            cachedYtmHomeShelves = fetched
            cachedYtmHomeAtMs = System.currentTimeMillis()
            return fetched
        }
        return if (forceRefresh) emptyMap() else existing ?: emptyMap()
    }

    private fun buildUserTasteSeedPool(): List<MediaItem> {
        val pinned = store.getPinnedSongs()
        val topPlayed = store.getTopPlayedSongs(25).map { it.item }
        val liked = store.getLikedSongs().take(25)
        val history = store.getHistory().take(25)
        val playlistTracks = store.getPlaylists().asSequence().flatMap { it.songs.asSequence() }.take(30).toList()
        return interleaveBatches(listOf(topPlayed, liked, history, pinned, playlistTracks))
            .filter(TrackMetadata::isFeedSong)
            .distinctBy { it.id }
    }

    private fun interleaveBatches(batches: List<List<MediaItem>>): List<MediaItem> {
        if (batches.isEmpty()) return emptyList()
        val maxSize = batches.maxOfOrNull { it.size } ?: 0
        val result = ArrayList<MediaItem>(maxSize * batches.size)
        for (i in 0 until maxSize) {
            for (batch in batches) {
                batch.getOrNull(i)?.let { result.add(it) }
            }
        }
        return result
    }

    private fun diversifyTrackList(
        raw: List<MediaItem>,
        blockedIds: Set<String>,
        excludedIds: Set<String> = emptySet(),
        maxTracks: Int = 26,
        maxPerArtist: Int = 2
    ): List<MediaItem> {
        val seenIds = HashSet<String>().apply {
            addAll(blockedIds)
            addAll(excludedIds)
        }
        val seenKeys = HashSet<String>()
        val deduped = ArrayList<MediaItem>(raw.size)
        for (item in raw) {
            if (!TrackMetadata.isFeedSong(item)) continue
            val clean = TrackMetadata.sanitizeItem(item)
            if (!seenIds.add(clean.id)) continue
            val key = UpNextEngine.canonicalTrackKey(clean.title, clean.artist)
            if (key.isEmpty() || !seenKeys.add(key)) continue
            deduped.add(clean)
        }

        val pool = deduped.toMutableList()
        val selected = ArrayList<MediaItem>(minOf(maxTracks, pool.size))
        val artistCounts = HashMap<String, Int>()
        var lastArtist = ""
        var cap = maxPerArtist

        while (pool.isNotEmpty() && selected.size < maxTracks) {
            var pickedIdx = -1
            for (i in pool.indices) {
                val a = UpNextEngine.primaryArtistKey(pool[i].artist)
                val count = if (a.isNotEmpty()) artistCounts[a] ?: 0 else 0
                if (a.isNotEmpty() && count >= cap) continue
                if (a.isNotEmpty() && a == lastArtist) continue
                pickedIdx = i
                break
            }
            if (pickedIdx == -1) {
                // Relax back-to-back check or raise per-artist cap only if pool cannot meet diversity
                pickedIdx = pool.indexOfFirst { item ->
                    val a = UpNextEngine.primaryArtistKey(item.artist)
                    a.isEmpty() || (artistCounts[a] ?: 0) < cap
                }
                if (pickedIdx == -1) {
                    if (cap < 4 && selected.size < 12) {
                        cap++
                        continue
                    } else {
                        break
                    }
                }
            }
            val chosen = pool.removeAt(pickedIdx)
            selected.add(chosen)
            val aKey = UpNextEngine.primaryArtistKey(chosen.artist)
            if (aKey.isNotEmpty()) {
                artistCounts[aKey] = (artistCounts[aKey] ?: 0) + 1
                lastArtist = aKey
            }
        }
        return selected
    }

    fun setTab(index: Int) {
        if (_activeRemotePlaylist.value != null) closeRemotePlaylist()
        if (_activeArtistName.value != null) closeArtist()
        showArtists(false)
        _activeSmartPlaylist.value = null
        _isListenAgainOpen.value = false
        _activeTab.value = index.coerceIn(0, 3)
    }

    fun cycleGreetingQuote() {
        _greetingQuoteIndex.value = (_greetingQuoteIndex.value + 1) % 5
    }

    fun setThemeMode(mode: String) {
        val prevMode = _themeMode.value
        val prevSaver = _batterySaver.value
        store.setThemeMode(mode)
        _themeMode.value = mode
        if (mode != "amoled" && _batterySaver.value) {
            store.setBatterySaver(false)
            _batterySaver.value = false
        }
        if (mode != prevMode || prevSaver != _batterySaver.value) {
            _modeSwitchSignal.value = ModeSwitchSignal(
                id = ++modeSwitchSeq,
                isBatterySaverToggle = false,
                themeMode = mode,
                batterySaver = _batterySaver.value
            )
        }
        cloudSync.schedulePush()
    }

    fun setAccentId(id: String) {
        store.setAccentId(id)
        _accentId.value = id
        cloudSync.schedulePush()
    }

    fun setAudioQuality(quality: String) {
        store.setAudioQuality(quality)
        _audioQuality.value = quality
        cloudSync.schedulePush()
    }

    fun setBatterySaver(enabled: Boolean) {
        val prevSaver = _batterySaver.value
        store.setBatterySaver(enabled)
        _batterySaver.value = enabled
        if (enabled) {
            clearActiveLyrics()
            leaveLiveRoom(endHosted = false)
            listeningRoomRepo.stopLobbyListener()
            listeningRoomRepo.clearRoomClosedNotice()
            _roomErrorMessage.value = null
        } else if (_lyricsEnabled.value) {
            _currentMediaItem.value?.let { cur ->
                if (_lyricsData.value == null && !_isLyricsLoading.value) {
                    loadLyricsFor(cur, forceNetwork = false)
                }
            }
        }
        if (enabled != prevSaver) {
            _modeSwitchSignal.value = ModeSwitchSignal(
                id = ++modeSwitchSeq,
                isBatterySaverToggle = true,
                themeMode = _themeMode.value,
                batterySaver = enabled
            )
        }
        cloudSync.schedulePush()
    }

    fun setLyricsEnabled(enabled: Boolean) {
        store.setLyricsEnabled(enabled)
        _lyricsEnabled.value = enabled
        if (!enabled) {
            clearActiveLyrics()
        } else if (!_batterySaver.value) {
            _currentMediaItem.value?.let { cur ->
                if (_lyricsData.value == null && !_isLyricsLoading.value) {
                    loadLyricsFor(cur, forceNetwork = false)
                }
            }
        }
        cloudSync.schedulePush()
    }

    private fun clearActiveLyrics() {
        lyricsJob?.cancel()
        lyricsJob = null
        translationJob?.cancel()
        translationJob = null
        _isLyricsOpen.value = false
        _showLyricsTranslation.value = false
        _isTranslatingLyrics.value = false
        _lyricsData.value = null
        _lyricLines.value = emptyList()
        _isLyricsLoading.value = false
    }

    fun toggleLike(item: MediaItem) {
        if (!isLiked(item.id)) {
            updateLike(item, true)
            return
        }
        _pendingRemoval.value = RemovalRequest("Remove from Liked Songs?", "Remove \"" + item.title + "\" from your likes?") {
            updateLike(item, false)
        }
    }

    private fun updateLike(item: MediaItem, desired: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.toggleLikedSong(item, desired) }
            cloudSync.schedulePush()
        }
    }

    fun isLiked(videoId: String): Boolean = likedSongs.value.any { it.id == videoId }

    private fun signedListener() = userProfile.value ?: throw CollaborationProblem("Sign in to collaborate.")

    suspend fun createTogether(title: String) = collaborations.create(signedListener(), title)
    suspend fun joinTogether(code: String) = collaborations.join(signedListener(), code)
    suspend fun issueInvite(id: String) = collaborations.invite(signedListener(), id)
    suspend fun revokeInvites(id: String) = collaborations.revokeInvites(signedListener(), id)
    suspend fun removeEditor(id: String, uid: String) = collaborations.removeMember(signedListener(), id, uid)
    suspend fun deleteTogether(id: String) = collaborations.delete(signedListener(), id)
    suspend fun renameTogether(id: String, title: String) = collaborations.rename(signedListener(), id, title)

    private fun editTogether(id: String, edit: (MutableList<MediaItem>) -> Unit) {
        viewModelScope.launch {
            try {
                val listener = signedListener()
                editLock.withLock { collaborations.edit(listener, id, edit) }
            } catch (e: Exception) {
                Toast.makeText(context, collaborationError(e), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun createPlaylist(name: String, initialSongs: List<MediaItem> = emptyList()) {
        if (name.isBlank()) return
        _playlists.value = store.createPlaylist(name, initialSongs)
        cloudSync.schedulePush()
    }

    fun renamePlaylist(id: String, newName: String) {
        if (newName.isBlank()) return
        _playlists.value = store.renamePlaylist(id, newName)
        cloudSync.schedulePush()
    }

    fun deletePlaylist(id: String) {
        _playlists.value = store.deletePlaylist(id)
        cloudSync.schedulePush()
    }

    fun addSongToPlaylist(playlistId: String, song: MediaItem) {
        if (playlistId.startsWith("collab:")) return editTogether(playlistId) { tracks ->
            if (tracks.none { it.id == song.id }) tracks.add(0, song)
        }
        _playlists.value = store.addSongToPlaylist(playlistId, song)
        cloudSync.schedulePush()
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        val playlist = playlists.value.firstOrNull { it.id == playlistId } ?: return
        val song = playlist.songs.firstOrNull { it.id == songId } ?: return
        _pendingRemoval.value = RemovalRequest("Remove from playlist?", "Remove \"" + song.title + "\" from " + playlist.name + "?") {
            removeConfirmedPlaylistSong(playlistId, songId)
        }
    }

    fun removeConfirmedPlaylistSong(playlistId: String, songId: String) {
        if (playlistId.startsWith("collab:")) return editTogether(playlistId) { tracks ->
            tracks.removeAll { it.id == songId }
        }
        _playlists.value = store.removeSongFromPlaylist(playlistId, songId)
        cloudSync.schedulePush()
    }

    fun moveSongInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        if (playlistId.startsWith("collab:")) {
            val original = playlists.value.firstOrNull { it.id == playlistId }?.songs ?: return
            val moved = original.getOrNull(fromIndex)?.id ?: return
            val anchor = original.getOrNull(toIndex)?.id ?: return
            if (moved == anchor) return
            // Apply drag steps immediately, then combine rapid swaps into a single transaction.
            val listener = userProfile.value ?: return
            val pending = pendingMoves.value[playlistId].orEmpty()
            val move = SharedMove(moved, anchor, fromIndex < toIndex)
            pendingMoves.value = pendingMoves.value + (playlistId to (pending + move))
            if (pending.isNotEmpty()) return
            viewModelScope.launch {
                while (listener.uid == userProfile.value?.uid) {
                    delay(220)
                    val batch = pendingMoves.value[playlistId] ?: break
                    if (listener.uid != userProfile.value?.uid) break
                    try {
                        editLock.withLock {
                            collaborations.edit(listener, playlistId) { tracks ->
                                for (step in batch) if (!step.applyTo(tracks)) {
                                    throw CollaborationProblem("The playlist changed. Please move the track again.")
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, collaborationError(e), Toast.LENGTH_LONG).show()
                    }
                    if (listener.uid != userProfile.value?.uid) break
                    val rest = pendingMoves.value[playlistId].orEmpty().drop(batch.size)
                    if (rest.isEmpty()) {
                        pendingMoves.value = pendingMoves.value - playlistId
                        break
                    }
                    pendingMoves.value = pendingMoves.value + (playlistId to rest)
                }
            }
            return
        }
        _playlists.value = store.moveSongInPlaylist(playlistId, fromIndex, toIndex)
        cloudSync.schedulePush()
    }

    // Keep the transition through the activity recreation triggered by Android locales.
    data class LanguageSwitch(
        val code: String,
        val music: Boolean,
        // Keep overlay typography unchanged when Android recreates the activity.
        val displayName: String? = if (music) null else AppLanguage.name(code),
        val badge: String? = if (music) null else uiText(R.string.ui_app_language),
        val id: Long = System.nanoTime(),
        val applied: Boolean = false
    )

    private val _languageSwitch = MutableStateFlow<LanguageSwitch?>(null)
    val languageSwitch = _languageSwitch.asStateFlow()

    fun requestLanguageSwitch(code: String, music: Boolean) {
        if (_languageSwitch.value == null) _languageSwitch.value = LanguageSwitch(code, music)
    }

    fun applyLanguageSwitch(id: Long, applyLocale: (String) -> Unit) {
        val pending = _languageSwitch.value ?: return
        if (pending.id != id || pending.applied) return
        _languageSwitch.value = pending.copy(applied = true)
        if (pending.music) setMusicLanguage(MusicLanguage.from(pending.code))
        else applyLocale(pending.code)
    }

    fun finishLanguageSwitch(id: Long) {
        if (_languageSwitch.value?.id == id) _languageSwitch.value = null
    }

    private fun setMusicLanguage(language: MusicLanguage) {
        if (language == _musicLanguage.value) return
        flowStart?.cancel()
        tasteRevision++
        homeJob?.cancel()
        _musicLanguage.value = language
        store.setMusicLanguage(language)
        _activeMood.value = "all"
        _categories.value = emptyMap()
        _isFeedLoading.value = true
        homeJob = if (language == MusicLanguage.PERSONAL) {
            loadCategories(homeKeys, forceRotate = true, fullRefresh = true)
        } else loadLanguageFeed(language, false)
        // Preserve explicit playlists, the current track and listening rooms.
        val current = _currentMediaItem.value
        if (current != null && isRadioMode && currentRoom.value == null && currentIndex in queue.indices) {
            radioJob?.cancel()
            queue.subList(currentIndex + 1, queue.size).clear()
            syncNextUpPreview()
            populateUpcomingRadio(current)
        }
    }

    private fun loadLanguageFeed(language: MusicLanguage, force: Boolean): Job {
        val revision = tasteRevision
        return viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { store.readHomeShelves(language) }
            if (revision != tasteRevision) return@launch
            if (cached.isNotEmpty() && _categories.value.isEmpty()) _categories.value = cached
            _isFeedLoading.value = _categories.value.isEmpty()
            fun warmStart(shelves: Map<String, List<MediaItem>>) {
                if (!_batterySaver.value) shelves.values.firstOrNull()?.let {
                    repository.prefetchBatch(it, _audioQuality.value, maxCount = 2)
                }
            }
            if (!force) warmStart(cached)
            if (!force && cached.isNotEmpty() && !homeRefreshDue(
                    store.getLastHomeFeedRefreshAtMs(language), System.currentTimeMillis())) return@launch
            val raw = cached.filterKeys { it in LanguageFeed.keys }.mapValues { LanguageFeed.Pool(it.value) }.toMutableMap()
            val favorites = withContext(Dispatchers.IO) { favoriteHomeArtists() }
            var found = false
            try {
                coroutineScope {
                    LanguageFeed.keys.map { key ->
                        launch shelf@ {
                            val pool = repository.languageShelf(language, key)
                            if (!isActive || revision != tasteRevision || pool.tracks.isEmpty()) return@shelf
                            raw[key] = pool
                            val snapshot = raw.toMap()
                            val blocked = store.getNotInterestedIds()
                            val shelves = withContext(Dispatchers.Default) {
                                LanguageFeed.shelves(snapshot, blocked, language, favorites)
                            }
                            if (revision == tasteRevision && shelves.isNotEmpty() && snapshot == raw) {
                                if (key == "popular") warmStart(shelves)
                                found = true
                                _categories.value = shelves
                                _isFeedLoading.value = false
                            }
                        }
                    }.joinAll()
                }
                if (found && revision == tasteRevision) {
                    val shelves = _categories.value
                    withContext(Dispatchers.IO) {
                        store.saveHomeShelves(shelves, language)
                        store.markHomeFeedRefreshed(language = language)
                    }
                    if ("popular" !in shelves) warmStart(shelves)
                }
            } finally {
                if (isActive && revision == tasteRevision) _isFeedLoading.value = false
            }
        }
    }

    fun selectMood(mood: String) {
        val next = if (_activeMood.value == mood && mood != "all") "all" else mood
        _activeMood.value = next
        loadMissingMood(next)
    }

    fun retryMood() = loadMissingMood(_activeMood.value)

    private fun loadMissingMood(next: String) {
        if (_musicLanguage.value != MusicLanguage.PERSONAL) return
        val needed = when (next) {
            "new_hits" -> listOf("new_releases", "trending_hits", "pop_hits", "quick_picks")
            "bollywood" -> listOf("bollywood", "bollywood_90s", "punjabi", "chill")
            "hollywood" -> listOf("pop_hits", "hiphop", "rnb_soul", "rock", "electronic")
            "nineties" -> listOf("bollywood_90s", "nostalgia_90s", "rock")
            "old_gold" -> listOf("retro_classics", "acoustic", "nostalgia_90s", "bollywood_90s")
            else -> homeKeys
        }
        val missing = needed.filter { _categories.value[it].isNullOrEmpty() }
        if (missing.isEmpty() || next == "all") {
            _loadingMood.value = null
            if (missing.isNotEmpty()) loadCategories(missing)
            return
        }
        _loadingMood.value = next
        val request = loadCategories(missing)
        moodLoadJob = request
        viewModelScope.launch {
            request.join()
            // A slower previous filter must not clear a newer filter's loading state.
            if (moodLoadJob === request) {
                moodLoadJob = null
                _loadingMood.value = null
            }
        }
    }

    fun refreshHome() {
        homeJob?.cancel()
        val keys = if (_activeMood.value == "all") homeKeys else (homeKeys + _categories.value.keys.filterNot(DiscoveryShelf::isExtra)).distinct()
        homeJob = loadCategories(keys, forceRotate = true, fullRefresh = true)
    }

    fun shuffleCategory(category: String) {
        loadCategories(listOf(category), forceRotate = true)
    }

    private suspend fun preferenceTracks(blocked: Set<String>, rotation: Long): List<MediaItem> = coroutineScope {
        val taste = store.musicTaste()
        val queries = taste.queries(rotation)
        val batches = queries.map { query ->
            async {
                try {
                    val results = withTimeoutOrNull(5000L) { repository.search(query) }.orEmpty()
                    val artist = taste.artists.firstOrNull { query == "$it songs" }
                    if (artist == null) results else {
                        val tokens = UpNextEngine.extractArtistTokens(artist)
                        results.filter { song ->
                            val credits = UpNextEngine.extractArtistTokens(song.artist)
                            song.artist.equals(artist, true) || tokens.any { it in credits }
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { emptyList() }
            }
        }.awaitAll()
        diversifyTrackList(interleaveBatches(batches), blocked, maxTracks = 36, maxPerArtist = 4)
    }

    private fun recordingKey(song: MediaItem) = UpNextEngine.canonicalTrackKey(song.title, song.artist)

    private suspend fun personalShelves(
        picks: List<MediaItem>, history: List<MediaItem>, blocked: Set<String>,
        recent: Set<String>, previous: Map<String, List<MediaItem>>, rotation: Long,
        requested: List<String>, coldStart: List<MediaItem>
    ): Map<String, List<MediaItem>> {
        val prior = previous.filterKeys { it in personalKeys }.values.flatten()
        val played = store.getHistory().take(30)
        val recentKeys = (store.recentHomeRecordings() + (prior + played).map(::recordingKey)).toSet()
        val stale = recent + prior.map { it.id } + played.map { it.id }
        val reserved = previous.filterKeys { it in personalKeys && it !in requested }.values.flatten()
            .mapTo(hashSetOf(), ::recordingKey)
        fun rotate(songs: List<MediaItem>): List<MediaItem> {
            if (songs.isEmpty()) return songs
            val shift = (rotation % minOf(songs.size, 12)).toInt()
            return songs.drop(shift) + songs.take(shift)
        }
        val preferred = rotate(picks).sortedBy { it.id in stale }
        val signals = interleaveBatches(listOf(preferred, rotate(history)))
        val seeds = upNextEngine.selectDiverseSeedTracks(signals, 4)
        val extra = if (seeds.isEmpty()) coldStart else preferred
        val ranked = upNextEngine.buildMultiSeedDiscoveryMix(
            seedTracks = seeds, extraCandidates = extra, excludedIds = blocked,
            maxTracks = 90, maxPerArtist = 5, recentIds = stale, recentKeys = recentKeys
        )
        // Rank once for all three rails. Never recycle a recording under another video ID.
        val seen = hashSetOf<String>()
        val pool = ranked.filter { it.id !in blocked && seen.add(it.id) && reserved.add(recordingKey(it)) }
        val recordings = pool.associate { it.id to recordingKey(it) }
        val artists = pool.associate { it.id to UpNextEngine.primaryArtistKey(it.artist) }
        val (fresh, repeats) = pool.partition { it.id !in stale && recordings[it.id] !in recentKeys }
        // Only backfill a small shelf after exhausting genuinely new recordings.
        val backfill = repeats.take((requested.size * 4 - fresh.size).coerceAtLeast(0))
        val familiar = history.mapTo(hashSetOf(), ::recordingKey)
        val preferredArtists = store.musicTaste().artists.flatMap { UpNextEngine.extractArtistTokens(it) }.toSet()
        val preferredIds = preferred.mapTo(hashSetOf()) { it.id }
        val result = requested.associateWith { mutableListOf<MediaItem>() }
        for (batch in listOf(fresh, backfill)) {
            val available = batch.toMutableList()
            while (available.isNotEmpty() && result.values.any { it.size < 26 }) {
                for ((key, shelf) in result) {
                    if (shelf.size >= 26) continue
                    if (available.isEmpty()) break
                    val previousArtist = shelf.lastOrNull()?.let { artists[it.id] }
                    val idx = available.indexOfFirst { candidate ->
                        val artist = artists[candidate.id]
                        artist != previousArtist && when (key) {
                            "discover_mix" -> recordings[candidate.id] !in familiar && artist !in preferredArtists
                            "quick_picks" -> artist in preferredArtists || candidate.id in preferredIds
                            else -> true
                        }
                    }
                    shelf.add(available.removeAt(if (idx >= 0) idx else 0))
                }
            }
        }
        return result
    }

    private fun loadCategories(
        keys: List<String>, forceRotate: Boolean = false, fullRefresh: Boolean = false
    ): Job {
        val language = _musicLanguage.value
        if (language != MusicLanguage.PERSONAL) {
            if (!fullRefresh && homeJob?.isActive == true) return homeJob!!
            return loadLanguageFeed(language, forceRotate)
        }
        val revision = tasteRevision
        val request = ++nextShelfRequest
        keys.forEach { shelfRequests[it] = request }
        return viewModelScope.launch {
            val previous = _categories.value
            if (previous.isEmpty()) _isFeedLoading.value = true
            try {
                val blocked = store.getNotInterestedIds()
                val home by lazy { async(Dispatchers.IO) { getYtmHomeShelvesCached(forceRotate) } }
                val requested = keys.filter { it in personalKeys }
                val rotation = System.currentTimeMillis() / HOME_FEED_REFRESH_INTERVAL_MS + request
                val preferred = async(Dispatchers.IO) {
                    if (requested.isNotEmpty()) preferenceTracks(blocked, rotation) else emptyList()
                }
                val history = if (requested.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
                    buildUserTasteSeedPool().filterNot { it.id in blocked }
                }
                val recent = store.getRecentQuickPickIds().toSet()
                val picks = preferred.await().sortedBy { it.id in recent }
                if (revision != tasteRevision) return@launch
                if (picks.isNotEmpty()) {
                    store.saveRelatedTasteArtists(picks.take(20).flatMap { UpNextEngine.extractArtistTokens(it.artist) }.toSet())
                    if (previous.isEmpty() && shelfRequests["quick_picks"] == request) {
                        _categories.value = _categories.value + ("quick_picks" to picks.take(18))
                        _isFeedLoading.value = false
                    }
                }
                val needsCatalog = keys.any { it !in personalKeys } || (picks.isEmpty() && history.isEmpty())
                if (needsCatalog) home.start()
                val personal = if (requested.isEmpty()) emptyMap() else try {
                    withContext(Dispatchers.IO) {
                        val fallback = if (picks.isEmpty() && history.isEmpty()) {
                            val catalog = home.await()
                            val suggestions = catalog["quick_picks"].orEmpty() + catalog["for_you"].orEmpty() +
                                catalog["ytm_home_extra"].orEmpty()
                            if (suggestions.size >= 18) suggestions else {
                                val queries = pickDistinctQueriesForCategory("quick_picks", 3, forceRotate)
                                suggestions + interleaveBatches(queries.map { query ->
                                    async { withTimeoutOrNull(5000L) { repository.search(query) }.orEmpty() }
                                }.awaitAll())
                            }
                        } else emptyList()
                        personalShelves(picks, history, blocked, recent, previous, rotation, requested, fallback)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Retain the last usable feed if the catalog is unavailable.
                    emptyMap()
                }
                if (revision != tasteRevision) return@launch
                val first = requested.ifEmpty { keys }
                val oldIds = if (forceRotate) previous.values.flatMap { it.take(12) }.mapTo(hashSetOf()) { it.id }
                    else emptySet()
                val used = hashSetOf<String>()
                var successful = false
                suspend fun fetchBatch(batch: List<String>) {
                    if (batch.isEmpty()) return
                    val fetched = coroutineScope {
                        batch.map { key ->
                            async(Dispatchers.IO) {
                                val songs = try {
                                    if (key in personalKeys) personal[key].orEmpty() else {
                                        buildCatalogShelf(key, home.await(), blocked, forceRotate)
                                            .sortedBy { it.id in oldIds }
                                    }
                                } catch (e: CancellationException) { throw e }
                                catch (_: Exception) { emptyList() }
                                key to songs
                            }
                        }.awaitAll()
                    }
                    if (revision != tasteRevision) return
                    val hidden = store.getNotInterestedIds()
                    val updated = _categories.value.toMutableMap()
                    for ((key, songs) in fetched) {
                        if (shelfRequests[key] != request) continue
                        val visible = songs.filterNot { it.id in hidden }
                        if (visible.isEmpty()) continue
                        val ranked = visible.filterNot { it.id in used }
                        if (ranked.isEmpty()) continue
                        updated[key] = ranked
                        used.addAll(ranked.map { it.id })
                        if (key in personalKeys && ranked.map { it.id } != previous[key]?.map { it.id }) successful = true
                    }
                    if (fullRefresh && successful && batch == first) {
                        updated.keys.removeAll { DiscoveryShelf.isExtra(it) }
                    }
                    _categories.value = updated
                }
                fetchBatch(first)
                if (revision != tasteRevision) return@launch
                if (_categories.value.isNotEmpty()) _isFeedLoading.value = false
                if (!_batterySaver.value) {
                    val quick = _categories.value["quick_picks"].orEmpty()
                    if (quick.isNotEmpty()) repository.prefetchBatch(quick, _audioQuality.value, maxCount = 2)
                }
                fetchBatch(keys.filterNot { it in first })
                if (revision != tasteRevision) return@launch
                val snapshot = _categories.value
                if (personal.values.any { it.isNotEmpty() } && requested.all { shelfRequests[it] == request }) {
                    withContext(Dispatchers.IO) {
                        val shown = requested.flatMap { snapshot[it].orEmpty().take(18) }
                        store.saveRecentQuickPickIds(shown.map { it.id })
                        store.rememberHomeRecordings(shown.map(::recordingKey))
                        if (fullRefresh || successful) store.saveHomeShelves(snapshot)
                    }
                    if (fullRefresh && revision == tasteRevision) store.markHomeFeedRefreshed()
                }
            } finally {
                if (revision == tasteRevision && (request == nextShelfRequest || _categories.value.isNotEmpty())) _isFeedLoading.value = false
            }
        }
    }

    private fun favoriteHomeArtists(
        signals: List<MediaItem> = buildUserTasteSeedPool(), taste: MusicTaste = store.musicTaste()
    ) = (signals.take(32).map { it.artist } + taste.artists)
        .map { UpNextEngine.primaryArtistKey(it) }.filter { it.isNotBlank() }.toSet()

    // Called from Home's lifecycle-bound scroll observer. Resolve one row at a time,
    // then publish the page together so scrolling never rebuilds the existing rows.
    internal suspend fun loadHomePage(language: MusicLanguage, attempted: MutableSet<String>) {
        val revision = tasteRevision
        val job = homeJob
        job?.join()
        fun current() = language == _musicLanguage.value && revision == tasteRevision &&
            job === homeJob && _activeMood.value == "all"
        if (!current()) return
        val base = _categories.value
        if (base.isEmpty()) return
        val pending = DiscoveryShelf.plan(language).filter { it.key !in base && it.key !in attempted }
        if (pending.isEmpty()) return
        val rows = withContext(Dispatchers.IO) {
            val blocked = store.getNotInterestedIds()
            val taste = store.musicTaste()
            val signals = buildUserTasteSeedPool().filterNot { it.id in blocked }
            val favorites = favoriteHomeArtists(signals, taste)
            val rotation = System.currentTimeMillis() / HOME_FEED_REFRESH_INTERVAL_MS
            val seeds = upNextEngine.selectDiverseSeedTracks(
                interleaveBatches(listOf(signals, base["for_you"].orEmpty(),
                    base["quick_picks"].orEmpty(), base["discover_mix"].orEmpty())), 6
            )
            val displayed = base.values.toMutableList()
            displayed.add(store.getHistory().take(30))
            displayed.add(store.getPinnedSongs())
            val added = linkedMapOf<String, List<MediaItem>>()
            val excluded = displayed.flatten().mapTo(blocked.toMutableSet()) { it.id }
            for (shelf in pending) {
                if (added.size == HomeDiscovery.PAGE_SIZE) break
                val songs = try {
                    withTimeoutOrNull(8_000L) {
                        if (language != MusicLanguage.PERSONAL) {
                            val pool = repository.languageShelf(language, shelf.key)
                            LanguageFeed.shelves(mapOf(shelf.key to pool), excluded, language, favorites)
                                .get(shelf.key).orEmpty()
                        } else {
                            personalDiscovery(shelf, seeds, excluded, rotation, taste, favorites)
                        }
                    }.orEmpty()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) { emptyList() }
                attempted.add(shelf.key)
                val unique = HomeDiscovery.unique(songs, displayed, blocked)
                if (unique.size >= 3) {
                    added[shelf.key] = unique
                    displayed.add(unique)
                    unique.mapTo(excluded) { it.id }
                }
            }
            added
        }
        if (!current() || rows.isEmpty()) return
        val hidden = _notInterestedIds.value
        val visible = rows.mapValues { (_, tracks) -> tracks.filterNot { it.id in hidden } }
            .filterValues { it.isNotEmpty() }
        val snapshot = _categories.value + visible
        _categories.value = snapshot
        withContext(Dispatchers.IO) { store.saveHomeShelves(snapshot, language) }
    }

    private suspend fun personalDiscovery(
        shelf: DiscoveryShelf, seeds: List<MediaItem>, excluded: Set<String>,
        rotation: Long, taste: MusicTaste, favorites: Set<String>
    ): List<MediaItem> {
        val picks = if (shelf.mix >= 0) {
            val pair = seeds.drop(shelf.mix * 2).take(2)
            if (pair.isEmpty()) emptyList() else upNextEngine.buildMultiSeedDiscoveryMix(
                seedTracks = pair, excludedIds = excluded, maxTracks = 40, maxPerArtist = 3,
                includeRelatedTabs = false, recentKeys = store.recentHomeRecordings().toSet()
            )
        } else emptyList()
        val catalog = if (picks.size < 12) {
            val style = taste.genres.takeIf { it.isNotEmpty() }?.let { it[shelf.ordinal % it.size] }
            val query = if (shelf.mix >= 0) {
                taste.queries(rotation + shelf.mix).firstOrNull()
                    ?: pickDistinctQueriesForCategory("quick_picks", 1).first()
            } else listOfNotNull(style, shelf.query, "songs").joinToString(" ")
            val source = when (shelf) {
                DiscoveryShelf.NEW -> "new_releases"
                DiscoveryShelf.TRENDING -> "trending_hits"
                DiscoveryShelf.CHILL -> "chill"
                else -> null
            }
            val curated = source?.let { cachedYtmHomeShelves?.get(it) }.orEmpty()
            interleaveBatches(listOf(curated, repository.search(query)))
        } else emptyList()
        val candidates = picks + catalog
        return diversifyTrackList(candidates.sortedByDescending {
            UpNextEngine.primaryArtistKey(it.artist) in favorites
        }, excluded, maxTracks = 40, maxPerArtist = 3)
    }

    private suspend fun buildCatalogShelf(
        key: String, ytmHome: Map<String, List<MediaItem>>, blockedIds: Set<String>, forceRotate: Boolean
    ): List<MediaItem> {
        val queries = pickDistinctQueriesForCategory(key, count = 2, forceRotate = forceRotate)
        activeQueries[key] = queries.firstOrNull().orEmpty()
        val searchBatches = coroutineScope {
            queries.map { q ->
                async {
                    withTimeoutOrNull(9_000L) {
                        repository.search(q, maxDurationSec = 480L)
                    }.orEmpty()
                }
            }.awaitAll()
        }
        val ytmShelf = ytmHome[key].orEmpty()
        val shelfTracks = interleaveBatches(
            if (ytmShelf.isNotEmpty()) listOf(ytmShelf) + searchBatches else searchBatches
        )
        return diversifyTrackList(
            raw = shelfTracks,
            blockedIds = blockedIds,
            maxTracks = 26,
            maxPerArtist = 2
        )
    }

    suspend fun warmVisibleTracks(tracks: List<MediaItem>) {
        if (!_batterySaver.value) repository.warmVisibleTracks(tracks, _audioQuality.value)
    }

    // Reuse cleaned metadata when the same imported list rotates on each tap.
    private val queueMetadata = android.util.LruCache<MediaItem, MediaItem>(1024)

    private fun cleanQueueItem(track: MediaItem): MediaItem =
        queueMetadata.get(track) ?: TrackMetadata.sanitizeItem(track).also { queueMetadata.put(track, it) }

    suspend fun prepareQueueMetadata(tracks: List<MediaItem>) = withContext(Dispatchers.Default) {
        if (tracks.size !in 32..queueMetadata.maxSize()) return@withContext
        for (track in tracks) {
            if (!isActive) break
            cleanQueueItem(track)
        }
    }

    fun prefetchPlaylistTracks(tracks: List<MediaItem>) {
        if (tracks.isEmpty() || _batterySaver.value) return
        repository.prefetchBatch(tracks, _audioQuality.value, maxCount = 5)
    }

    fun playMedia(item: MediaItem, contextQueue: List<MediaItem>? = null) =
        playAtPosition(item, contextQueue, 0L)

    private fun playAtPosition(item: MediaItem, contextQueue: List<MediaItem>?, startAtMs: Long) {
        leaveFlow()
        timedQueue.clear()
        val cleanItem = TrackMetadata.sanitizeItem(item)
        radioJob?.cancel()

        if (contextQueue != null && contextQueue.size > 1) {
            isRadioMode = false
            queue.clear()
            contextQueue.mapTo(queue, ::cleanQueueItem)
            currentIndex = queue.indexOfFirst { it.id == cleanItem.id }.coerceAtLeast(0)
        } else {
            // Single-track play activates UpNextEngine radio recommendations
            isRadioMode = true
            queue.clear()
            queue.add(cleanItem)
            currentIndex = 0
            upNextEngine.onManualSeedStart()
        }

        retriedCurrentItem = false
        recordSessionHistory(cleanItem)
        startPlayback(cleanItem, forceRefresh = false, startPositionMs = startAtMs)
        syncNextUpPreview()

        recordPlayAsync(cleanItem)

        if (isRadioMode) {
            populateUpcomingRadio(seedItem = cleanItem)
        }
    }

    @Volatile private var libraryRevision = 0L

    private fun recordPlayAsync(item: MediaItem) {
        val revision = libraryRevision
        viewModelScope.launch(Dispatchers.Default) {
            // Yield past the opening player transition frame so playback & UI open with zero contention
            delay(180L)
            synchronized(store) {
                if (revision != libraryRevision) return@launch
                _listenAgain.value = store.recordPlay(item)
                _totalSongsListened.value = store.getTotalSongsListened()
            }
            refreshSmartPlaylists(afterPlayback = true)
            cloudSync.schedulePush()
        }
    }

    private fun recordSessionHistory(item: MediaItem) {
        sessionHistoryIds.add(item.id)
        if (sessionHistoryIds.size > 80) {
            val first = sessionHistoryIds.firstOrNull()
            if (first != null) sessionHistoryIds.remove(first)
        }
        autoplayRecentIds.add(item.id)
        if (autoplayRecentIds.size > 50) {
            val first = autoplayRecentIds.firstOrNull()
            if (first != null) autoplayRecentIds.remove(first)
        }
        val key = UpNextEngine.canonicalTrackKey(item.title, item.artist)
        if (key.isNotEmpty()) {
            autoplayRecentKeys.add(key)
            if (autoplayRecentKeys.size > 50) {
                val first = autoplayRecentKeys.firstOrNull()
                if (first != null) autoplayRecentKeys.remove(first)
            }
        }
    }

    private fun leaveFlow() {
        flowStart?.cancel()
        if (_flowActive.value) radioJob?.cancel()
        _flowActive.value = false
    }

    private fun observeListen(ms: Long, skipped: Boolean = false) {
        val item = _currentMediaItem.value ?: return
        if (currentRoom.value != null || timedQueue.isNotEmpty() || isResolvingStream ||
            activeExpectedMediaId != item.id || resumePending || item.id in _notInterestedIds.value) return
        val vote = flowListen.tick(ms, _durationMs.value, skipped) ?: return
        val listener = userProfile.value?.uid ?: "guest"
        val language = _musicLanguage.value.code
        val at = System.currentTimeMillis()
        val previous = feedbackJob
        val revision = libraryRevision
        feedbackJob = viewModelScope.launch(Dispatchers.IO) {
            previous?.join()
            if (revision != libraryRevision || !TrackMetadata.isFeedSong(item)) return@launch
            store.recordFlowEvent(listener, FlowEvent(item.id, BreezeFlow.key(item), BreezeFlow.artist(item), vote, at, language))
        }
    }

    private suspend fun flowTaste(): BreezeFlow.Taste {
        feedbackJob?.join()
        val listener = userProfile.value?.uid ?: "guest"
        return withContext(Dispatchers.IO) {
            val hidden = store.getNotInterestedIds()
            val taste = store.musicTaste()
            BreezeFlow.Taste(
                likes = likedSongs.value, pins = pinnedSongs.value, history = store.getHistory(),
                counts = store.getAllPlayCounts().take(160),
                preferred = follows.value.map { it.name } + taste.artists +
                    taste.genres.flatMap { com.dpx.breeze.data.genreArtists[it].orEmpty() },
                events = store.flowHistory(listener), hidden = hidden,
                hiddenKeys = store.hiddenTrackDetails(hidden).values.mapTo(hashSetOf(), BreezeFlow::key)
            )
        }
    }

    fun startFlow() {
        if (_flowStarting.value || currentRoom.value != null) return
        val language = _musicLanguage.value
        val token = playbackNonce
        val owner = userProfile.value?.uid
        flowStart = viewModelScope.launch {
            _flowStarting.value = true
            try {
                val taste = flowTaste()
                val personal = language == MusicLanguage.PERSONAL
                val needsCatalog = !personal || (taste.likes.isEmpty() && taste.history.isEmpty() && taste.pins.isEmpty())
                if (_categories.value.isEmpty() && needsCatalog) {
                    if (homeJob?.isActive != true) refreshHome()
                    withTimeoutOrNull(8000L) { _categories.first { it.values.any { list -> list.isNotEmpty() } } }
                }
                if (language != _musicLanguage.value) return@launch
                val shelves = _categories.value
                val recent = autoplayRecentIds.toSet()
                val recentKeys = autoplayRecentKeys.toSet()
                val current = listOfNotNull(_currentMediaItem.value)
                val picks = withContext(Dispatchers.Default) {
                    val pool = shelves.values.flatten()
                    val ranked = BreezeFlow.rank(pool, language, taste, current, recent, recentKeys, 10)
                    // A small catalog can exhaust the session window. Relax recency only.
                    ranked.ifEmpty {
                        BreezeFlow.rank(pool, language, taste, current, emptySet(), emptySet(), 10)
                    }
                }
                if (!isActive || language != _musicLanguage.value || currentRoom.value != null ||
                    token != playbackNonce || owner != userProfile.value?.uid) return@launch
                val available = picks.filterNot { it.id in _notInterestedIds.value }
                if (available.isEmpty()) {
                    Toast.makeText(context, uiText(R.string.ui_no_tracks_available_yet), Toast.LENGTH_SHORT).show()
                    return@launch
                }
                radioJob?.cancel()
                timedQueue.clear()
                queue.clear()
                queue.addAll(available)
                currentIndex = 0
                isRadioMode = true
                _flowActive.value = true
                _isShuffleEnabled.value = false
                _repeatMode.value = 0
                retriedCurrentItem = false
                playFromQueueIndex(0)
                refillRadio()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, uiText(R.string.ui_no_tracks_available_yet), Toast.LENGTH_SHORT).show()
            } finally {
                _flowStarting.value = false
            }
        }
    }

    private suspend fun flowPage(language: MusicLanguage, needed: Int): List<MediaItem> {
        val taste = flowTaste()
        val snapshot = queue.toList()
        val recent = autoplayRecentIds.toSet()
        val recentKeys = autoplayRecentKeys.toSet()
        val shelves = _categories.value
        val extra = if (language == MusicLanguage.PERSONAL) {
            val seeds = withContext(Dispatchers.Default) {
                val known = (taste.history + taste.likes + taste.pins + snapshot).associateBy { it.id }
                val recentVotes = taste.events.asReversed().distinctBy { it.id }
                val skipped = recentVotes.filterNot { it.played }.mapTo(hashSetOf()) { it.id }
                val enjoyed = recentVotes.filter { it.played }.mapNotNull { known[it.id] }.take(8)
                val anchors = enjoyed.take(1) + (enjoyed + taste.likes.take(40) + taste.pins).shuffled() +
                    taste.history + snapshot.takeLast(8)
                upNextEngine.selectDiverseSeedTracks(anchors.filterNot {
                    it.id in taste.hidden || it.id in skipped
                }, 3)
            }
            withTimeoutOrNull(6500L) {
                upNextEngine.buildMultiSeedDiscoveryMix(
                    seedTracks = seeds, excludedIds = taste.hidden + recent + snapshot.map { it.id },
                    maxTracks = 64, maxPerArtist = 5, includeRelatedTabs = false
                )
            }.orEmpty()
        } else {
            // Regional candidates must originate from the selected language's curated catalog.
            val available = DiscoveryShelf.regional.filter { it.key !in shelves }.shuffled().take(2)
            val pools = coroutineScope {
                available.map { row ->
                    async { row.key to withTimeoutOrNull(5000L) { repository.languageShelf(language, row.key) } }
                }.awaitAll().mapNotNull { (key, pool) -> pool?.let { key to it } }.toMap()
            }
            withContext(Dispatchers.Default) {
                LanguageFeed.shelves(pools, taste.hidden, language).values.flatten()
            }
        }
        return withContext(Dispatchers.Default) {
            BreezeFlow.rank(extra + shelves.values.flatten(), language, taste, snapshot, recent, recentKeys, needed)
        }
    }


    private fun populateUpcomingRadio(seedItem: MediaItem) {
        radioJob?.cancel()
        loadRadio(seedItem, RadioQueue.TARGET)
    }

    private fun refillRadio() {
        val refill = if (_flowActive.value) BreezeFlow.REFILL else RadioQueue.REFILL
        if (!isRadioMode || radioJob?.isActive == true || queue.lastIndex - currentIndex > refill) return
        queue.getOrNull(currentIndex)?.let { loadRadio(it, RadioQueue.TARGET) }
    }

    fun requestMoreSongs() {
        if (radioJob?.isActive == true) return
        val seed = queue.getOrNull(currentIndex) ?: return
        loadRadio(seed, queue.lastIndex - currentIndex + RadioQueue.PAGE, manual = true)
    }

    private fun loadRadio(seed: MediaItem, target: Int, manual: Boolean = false, advance: Boolean = false) {
        if (!canExtendQueue()) return
        val flow = _flowActive.value
        val language = _musicLanguage.value
        val startIndex = currentIndex
        val initialSize = queue.size
        radioJob = viewModelScope.launch {
            _loadingRadio.value = true
            try {
                // Give audio resolution priority over the first network expansion.
                if (flow && !manual && !advance && initialSize - startIndex > 1) {
                    withTimeoutOrNull(2500L) { while (isResolvingStream) delay(100L) }
                }
                // Publish the first page immediately. Expansion uses a few different
                // artists from the queue and never delays the first playable result.
                for (page in 0..1) {
                    val goal = if (flow && !manual) BreezeFlow.TARGET else target
                    val needed = goal - (queue.lastIndex - currentIndex)
                    if (needed <= 0 || !canExtendQueue() || language != _musicLanguage.value) break
                    val candidates = try {
                        if (flow) flowPage(language, needed)
                        else if (page == 0 && !manual) determineUpcomingTracks(seed)
                        else expandRadio(seed, language, needed)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        emptyList()
                    }
                    if (!isActive || !canExtendQueue() || language != _musicLanguage.value) return@launch
                    val snapshot = queue.toList()
                    val excluded = sessionHistoryIds + autoplayRecentIds
                    val recentKeys = autoplayRecentKeys.toSet()
                    var more = withContext(Dispatchers.Default) {
                        RadioQueue.unique(candidates, snapshot, excluded + store.getNotInterestedIds(), recentKeys, needed)
                    }
                    if (flow && advance && more.isEmpty() && startIndex == snapshot.lastIndex) {
                        val taste = flowTaste()
                        val catalog = _categories.value
                        more = withContext(Dispatchers.Default) {
                            BreezeFlow.restart(catalog.values.flatten(), language, taste, snapshot, needed)
                        }
                    }
                    if (snapshot != queue || !canExtendQueue() || language != _musicLanguage.value) return@launch
                    if (flow) more = more.filterNot { it.id in _notInterestedIds.value }
                    if (more.isNotEmpty()) {
                        queue.addAll(more)
                        if (advance && snapshot.size == initialSize && currentIndex == startIndex) {
                            currentIndex++
                            retriedCurrentItem = false
                            playFromQueueIndex(currentIndex)
                        } else syncNextUpPreview()
                    }
                    if (manual || flow) break
                    if (page == 0 && !advance && queue.lastIndex - currentIndex >= RadioQueue.REFILL &&
                        !_isQueueOpen.value) {
                        // The first page is already playable. Let playback settle
                        // before asking several more artists for recommendations.
                        withTimeoutOrNull(1_200L) { _isQueueOpen.first { it } }
                    }
                }
                if ((manual || (flow && advance)) && queue.size == initialSize && currentIndex == startIndex) {
                    Toast.makeText(context, uiText(R.string.ui_no_tracks_available_yet), Toast.LENGTH_SHORT).show()
                }
            } finally {
                if (isActive || radioJob?.isActive != true) _loadingRadio.value = false
            }
        }
    }

    private suspend fun expandRadio(seed: MediaItem, language: MusicLanguage, needed: Int): List<MediaItem> {
        val tail = queue.takeLast(16)
        val excluded = queue.mapTo(hashSetOf()) { it.id } + sessionHistoryIds + autoplayRecentIds
        if (language != MusicLanguage.PERSONAL) {
            val shelves = _categories.value
            val existing = shelves.values.flatten().filterNot { it.id in excluded }
            if (existing.size >= needed) return existing
            val available = DiscoveryShelf.regional.filter { it.key !in shelves }
            val offset = if (available.isEmpty()) 0 else (queue.size / RadioQueue.PAGE) % available.size
            val extra = (available.drop(offset) + available.take(offset)).take(2).map { it.key }
            val pools = coroutineScope {
                extra.map { key ->
                    async { key to withTimeoutOrNull(6_000L) { repository.languageShelf(language, key) } }
                }.awaitAll().mapNotNull { (key, pool) -> pool?.let { key to it } }.toMap()
            }
            return existing + withContext(Dispatchers.Default) {
                LanguageFeed.shelves(pools, excluded, language).values.flatten()
            }
        }
        val seeds = withContext(Dispatchers.Default) { upNextEngine.selectDiverseSeedTracks(tail + seed, 3) }
        return upNextEngine.buildMultiSeedDiscoveryMix(
            seedTracks = seeds, excludedIds = excluded, maxTracks = needed + 12,
            maxPerArtist = 5, includeRelatedTabs = seeds.size < 3
        )
    }

    private fun isGuestListeningRoomActive(): Boolean =
        listeningRoomRepo.currentRoom.value != null && !listeningRoomRepo.isHost.value

    private fun syncPlayerUpcomingSlot(expectedCurId: String?, next: MediaItem?) {
        val controller = player ?: return
        if (isResolvingStream || expectedCurId == null) return
        if (controller.currentMediaItem?.mediaId != expectedCurId) return
        val curIdx = controller.currentMediaItemIndex
        if (curIdx < 0) return

        val shouldHaveNext = next != null && _repeatMode.value != 2 && !isGuestListeningRoomActive()
        if (!shouldHaveNext) {
            if (controller.mediaItemCount > curIdx + 1) {
                controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
            }
            return
        }

        val stagedNext = if (controller.mediaItemCount > curIdx + 1) {
            controller.getMediaItemAt(curIdx + 1)
        } else {
            null
        }
        if (stagedNext?.mediaId != next!!.id && controller.mediaItemCount > curIdx + 1) {
            controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
        }
    }

    private fun stageNextTrackInController(expectedCurId: String, nextItem: MediaItem, streamUrl: String) {
        val controller = player ?: return
        if (isResolvingStream || _repeatMode.value == 2 || isGuestListeningRoomActive()) return
        if (_currentMediaItem.value?.id != expectedCurId) return
        if (queue.getOrNull(currentIndex + 1)?.id != nextItem.id) return
        if (controller.currentMediaItem?.mediaId != expectedCurId) return
        val curIdx = controller.currentMediaItemIndex
        if (curIdx < 0) return

        val alreadyStaged = if (controller.mediaItemCount > curIdx + 1) {
            controller.getMediaItemAt(curIdx + 1)
        } else {
            null
        }
        if (alreadyStaged?.mediaId == nextItem.id) return

        if (controller.mediaItemCount > curIdx + 1) {
            controller.removeMediaItems(curIdx + 1, controller.mediaItemCount)
        }
        controller.addMediaItem(buildMedia3Item(nextItem, streamUrl))
    }

    private fun syncNextUpPreview() {
        if (_flowActive.value && currentIndex > 72) {
            queue.subList(0, currentIndex - 48).clear()
            currentIndex = 48
        }
        _queueItems.value = queue.toList()
        _currentQueueIndex.value = currentIndex
        val next = queue.getOrNull(currentIndex + 1)
        val nextAfter = queue.getOrNull(currentIndex + 2)
        _nextUpItem.value = next
        playbackBridge.hasNext = queue.isNotEmpty() || _currentMediaItem.value != null
        playbackBridge.hasPrevious = queue.isNotEmpty() || _currentMediaItem.value != null

        val expectedCurId = _currentMediaItem.value?.id
        if (resumePending) return
        if (!isResolvingStream && expectedCurId != null && currentRoom.value == null && queue.getOrNull(currentIndex)?.id == expectedCurId) {
            store.savePlaybackQueue(queue, currentIndex, isRadioMode,
                _musicLanguage.value.code.takeIf { _flowActive.value })
        }
        // Playback setup calls this again after handing the stream to Media3.
        // Avoid scheduling artwork and staging twice on the critical tap path.
        if (isResolvingStream) {
            queueArtworkJob?.cancel()
            prefetchNextJob?.cancel()
            return
        }
        syncPlayerUpcomingSlot(expectedCurId, next?.takeUnless { timedQueue.containsKey(it) })

        queueArtworkJob?.cancel()
        if (!_batterySaver.value && queue.isNotEmpty()) {
            val start = currentIndex.coerceIn(0, queue.size)
            val artwork = queue.subList(start, minOf(start + 24, queue.size))
                .mapNotNull { it.artUri?.takeIf(String::isNotBlank) }.toSet()
            // Most of the window is unchanged on Next. Avoid 24 duplicate Coil jobs per tap.
            warmedArtwork = warmedArtwork.intersect(artwork)
            val missing = artwork - warmedArtwork
            if (missing.isNotEmpty()) queueArtworkJob = viewModelScope.launch {
                // Let the current cover and audio start first, then warm visible
                // queue rows progressively. A track change cancels pending batches.
                delay(260L)
                val loader = context.imageLoader
                for ((index, batch) in missing.chunked(2).withIndex()) {
                    if (_batterySaver.value) break
                    // Wait for each pair. Cancelling this job on a skip also cancels
                    // outstanding requests, unlike fire-and-forget enqueue calls.
                    val loaded = coroutineScope {
                        batch.map { art ->
                            async {
                                val request = ImageRequest.Builder(context)
                                    .data(art)
                                    .size(160, 160)
                                    .crossfade(false)
                                    .build()
                                if (loader.execute(request) is coil.request.SuccessResult) art else null
                            }
                        }.awaitAll().filterNotNull()
                    }
                    warmedArtwork = warmedArtwork + loaded
                    // Prioritize the first viewport. Deeper covers can wait while hidden.
                    delay(if (index >= 3 && !_isQueueOpen.value) 280L else 65L)
                }
            }
        }

        prefetchNextJob?.cancel()
        if (expectedCurId == null || isGuestListeningRoomActive()) return

        val needStageNext = next != null && _repeatMode.value != 2
        val needPrefetchThird = !_batterySaver.value && nextAfter != null && nextAfter.id != next?.id
        if (!needStageNext && !needPrefetchThird) return

        val quality = _audioQuality.value
        prefetchNextJob = viewModelScope.launch {
            // Brief yield so an incoming tap starts decoding with zero network/CPU contention
            delay(150L)
            if (_currentMediaItem.value?.id != expectedCurId) return@launch

            if (needStageNext && next != null) {
                val offlineUri = downloadManager.getLocalUriIfExists(next.id)
                val nextUrl = if (offlineUri != null) {
                    offlineUri
                } else if (!_batterySaver.value) {
                    // Keep the current song ahead of speculative network requests.
                    while (repository.limitedBandwidth()) {
                        val ctrl = player ?: return@launch
                        if (_currentMediaItem.value?.id != expectedCurId || !ctrl.playWhenReady) return@launch
                        if (ctrl.bufferedPosition - ctrl.currentPosition >= 8_000L ||
                            ctrl.duration > 0 && ctrl.duration - ctrl.currentPosition <= 8_000L) break
                        delay(750L)
                    }
                    repository.getAudioUrl(
                        videoId = next.id,
                        quality = quality,
                        forceRefresh = false,
                        title = next.title,
                        artist = next.artist,
                        durationMs = next.duration
                    )?.url
                } else {
                    null
                }
                if (nextUrl != null && !timedQueue.containsKey(next) && _currentMediaItem.value?.id == expectedCurId) {
                    stageNextTrackInController(expectedCurId, next, nextUrl)
                }
            }
            if (needPrefetchThird && nextAfter != null && _currentMediaItem.value?.id == expectedCurId) {
                repository.prefetchAudioUrl(nextAfter, quality)
            }
            // Warm the rest of the playlist window only after the selected track
            // has reached Media3. The first two upcoming items are covered above.
            if (!isRadioMode && !_batterySaver.value && _currentMediaItem.value?.id == expectedCurId) {
                queue.getOrNull(currentIndex + 3)?.let { repository.prefetchAudioUrl(it, quality) }
            }
        }
    }

    fun openQueue() {
        _isLyricsOpen.value = false
        _isQueueOpen.value = true
        if (isRadioMode && currentIndex in queue.indices && radioJob?.isActive != true &&
            queue.lastIndex - currentIndex in 0 until RadioQueue.PAGE) {
            populateUpcomingRadio(queue[currentIndex])
        }
    }

    fun closeQueue() {
        _isQueueOpen.value = false
    }

    fun playQueueItemAt(index: Int) {
        if (index !in queue.indices) return
        currentIndex = index
        retriedCurrentItem = false
        playFromQueueIndex(index)
        refillRadio()
    }

    fun removeQueueItemAt(index: Int) {
        if (queue.size <= 1 || index !in queue.indices) return
        val wasCurrent = index == currentIndex
        queue.removeAt(index)
        if (index < currentIndex) {
            currentIndex = (currentIndex - 1).coerceAtLeast(0)
        } else if (wasCurrent) {
            currentIndex = currentIndex.coerceIn(0, queue.lastIndex)
            retriedCurrentItem = false
            playFromQueueIndex(currentIndex)
            return
        }
        syncNextUpPreview()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return
        val moved = queue.removeAt(fromIndex)
        queue.add(toIndex, moved)
        currentIndex = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        syncNextUpPreview()
    }

    fun clearUpcomingQueue() {
        radioJob?.cancel()
        if (currentIndex < 0 || currentIndex >= queue.lastIndex) return
        val kept = queue.subList(0, currentIndex + 1).toList()
        queue.clear()
        queue.addAll(kept)
        syncNextUpPreview()
    }

    private suspend fun determineUpcomingTracks(seedItem: MediaItem): List<MediaItem> {
        val excludedIds = HashSet<String>().apply {
            addAll(sessionHistoryIds)
            addAll(autoplayRecentIds)
            addAll(store.getNotInterestedIds())
            queue.forEach { add(it.id) }
        }
        val language = _musicLanguage.value
        val snapshot = queue.toList()
        val excludedKeys = HashSet(autoplayRecentKeys)
        withContext(Dispatchers.Default) {
            for (track in snapshot) {
                val key = UpNextEngine.canonicalTrackKey(track.title, track.artist)
                if (key.isNotEmpty()) excludedKeys.add(key)
            }
        }
        if (_musicLanguage.value != language) return emptyList()
        if (language != MusicLanguage.PERSONAL) {
            if (_categories.value.isEmpty()) {
                if (homeJob?.isActive != true) refreshHome()
                homeJob?.join()
            }
            if (_musicLanguage.value != language) return emptyList()
            val pool = _categories.value.values.flatten()
            return withContext(Dispatchers.Default) {
                pool.filterNot { it.id in excludedIds ||
                    UpNextEngine.canonicalTrackKey(it.title, it.artist) in excludedKeys }
                    .let { RadioQueue.regional(it, seedItem, _isShuffleEnabled.value) }
            }
        }
        return withTimeoutOrNull(8_000L) {
            upNextEngine.buildUpcomingTracks(
                seedItem = seedItem,
                isShuffle = _isShuffleEnabled.value,
                excludedIds = excludedIds,
                excludedKeys = excludedKeys,
                maxTracks = RadioQueue.PAGE
            )
        }.orEmpty()
    }

    private fun startPlayback(
        item: MediaItem,
        forceRefresh: Boolean,
        startPositionMs: Long,
        playAutomatically: Boolean = true
    ) {
        flushListeningTick()
        if (!forceRefresh) flowListen.reset()
        resumePending = false
        if (!forceRefresh) stopMomentLoop()
        val token = ++playbackNonce
        activeExpectedMediaId = item.id
        isResolvingStream = true
        shouldAutoPlayWhenReady = playAutomatically
        _isManuallyPaused.value = !playAutomatically
        if (player?.currentMediaItem?.mediaId != item.id) progressJob?.cancel()
        _currentMediaItem.value = item
        playbackBridge.hasNext = true
        playbackBridge.hasPrevious = true
        _isBuffering.value = true
        if (listeningRoomRepo.isHost.value) {
            listeningRoomRepo.broadcastHostState(
                vibe = playbackVibe.value,
                song = item,
                isPlaying = playAutomatically,
                positionMs = startPositionMs,
                force = true
            )
        }
        if (!forceRefresh) {
            retryCountForCurrentItem = 0
            retriedCurrentItem = false
            currentStreamSource = null
            failedStreamSources.clear()
            _positionMs.value = startPositionMs
            _durationMs.value = item.duration ?: 0L
            _progress.value = if (_durationMs.value > 0L)
                (startPositionMs.toFloat() / _durationMs.value).coerceIn(0f, 1f) else 0f
            translationJob?.cancel()
            translationJob = null
            _showLyricsTranslation.value = false
            _isTranslatingLyrics.value = false
            loadLyricsFor(item, forceNetwork = false)

            // Keep the previous item paused until the requested stream is ready.
            player?.let { ctrl ->
                if ((ctrl.isPlaying || ctrl.playWhenReady) && ctrl.currentMediaItem?.mediaId != item.id) {
                    suppressPauseReset = true
                    ctrl.pause()
                    _isPlaying.value = false
                }
            }
        }

        val quality = _audioQuality.value
        val avoidSnapshot = if (forceRefresh) failedStreamSources.toSet() else emptySet()
        val retryRecording = if (forceRefresh) repository.matchedRecording(item, quality) else null
        playJob?.cancel()
        playJob = viewModelScope.launch {
            val offlineUri = if (!forceRefresh) downloadManager.getLocalUriIfExists(item.id) else null
            val resolved = if (offlineUri != null) {
                com.dpx.breeze.data.ResolvedAudioStream(offlineUri, "offline_file")
            } else {
                suspend fun resolve(refresh: Boolean) = repository.getAudioUrl(
                    videoId = item.id,
                    quality = quality,
                    forceRefresh = refresh,
                    title = item.title,
                    artist = item.artist,
                    durationMs = item.duration,
                    foreground = true,
                    avoidSources = avoidSnapshot,
                    retryRecording = retryRecording
                )
                // A tap can join a failed background lookup. Give only the active
                // playback request one fresh attempt, never a cancelled skip.
                resolve(forceRefresh) ?: if (!forceRefresh && token == playbackNonce) {
                    resolve(true)
                } else null
            }
            if (token != playbackNonce) return@launch
            if (resolved != null) {
                currentStreamSource = resolved.source
                if (resolved.matchedRecording != null && lyricRecordingId != resolved.matchedRecording.id &&
                    _currentMediaItem.value?.id == item.id) {
                    loadLyricsFor(item, forceNetwork = false, recording = resolved.matchedRecording)
                }
                val launchAction: (MediaController) -> Unit = { controller ->
                    if (token == playbackNonce) {
                        playbackBridge.resumeEnabled = currentRoom.value == null
                        isResolvingStream = false
                        suppressPauseReset = false
                        val live = currentRoom.value?.state?.takeIf {
                            isGuestListeningRoomActive() && it.songId == item.id
                        }
                        val shouldPlay = live?.isPlaying ?: shouldAutoPlayWhenReady
                        val startMs = live?.let(listeningRoomRepo::computeDriftAdjustedPositionMs) ?: startPositionMs
                        listeningRoomRepo.markTrackSyncSettled(item.id)
                        val media3Item = buildMedia3Item(item, resolved.url)
                        controller.repeatMode = if (live == null && _repeatMode.value == 2) {
                            Player.REPEAT_MODE_ONE
                        } else {
                            Player.REPEAT_MODE_OFF
                        }
                        val stagedIndex = controller.currentMediaItemIndex + 1
                        val staged = if (stagedIndex in 1 until controller.mediaItemCount) {
                            controller.getMediaItemAt(stagedIndex)
                        } else null
                        if (!forceRefresh && staged?.mediaId == item.id &&
                            staged.localConfiguration?.uri?.toString() == resolved.url
                        ) {
                            controller.seekTo(stagedIndex, startMs)
                            controller.removeMediaItems(0, stagedIndex)
                        } else {
                            controller.setMediaItem(media3Item, startMs)
                        }
                        controller.playWhenReady = shouldPlay
                        controller.prepare()
                        timedQueue[item]?.let { armQueuedMoment(it, token) }
                        syncNextUpPreview()
                    }
                }
                val controller = player
                if (controller != null) {
                    pendingControllerPlay = null
                    launchAction(controller)
                } else {
                    pendingControllerPlay = launchAction
                }
            } else {
                stopMomentLoop()
                // A system play command must not resume the old song under the new title.
                player?.let { controller ->
                    if (controller.currentMediaItem?.mediaId != item.id) {
                        controller.clearMediaItems()
                        resumePending = currentRoom.value == null
                    } else if (controller.playerError != null) {
                        controller.pause()
                    }
                }
                isResolvingStream = false
                shouldAutoPlayWhenReady = false
                _isManuallyPaused.value = true
                _isBuffering.value = false
                Toast.makeText(
                    context,
                    uiText(R.string.ui_unable_to_resolve_playable_stream),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // A cold launch restores metadata only. Resolve a fresh stream on the first play request.
    private fun restorePlayback(snapshot: MediaItem, position: Long) {
        val saved = store.lastPlaybackQueue(snapshot.id)
        // Older snapshots stored the player's length even for a mismatched stream.
        val original = saved?.items?.getOrNull(saved.index)
        val track = if (original?.id == snapshot.id &&
            !TrackMetadata.durationMatches(original.duration, snapshot.duration)
        ) snapshot.copy(duration = original.duration) else snapshot
        queue.clear()
        queue.addAll(saved?.items ?: listOf(track))
        currentIndex = saved?.index ?: 0
        queue[currentIndex] = track
        isRadioMode = saved?.radio ?: true
        _flowActive.value = isRadioMode && saved?.flowLanguage == _musicLanguage.value.code
        flowListen.reset()
        activeExpectedMediaId = track.id
        resumePending = true
        _currentMediaItem.value = track
        _durationMs.value = track.duration ?: 0L
        updateSavedPosition(position)
        syncNextUpPreview()
    }

    private fun updateSavedPosition(position: Long) {
        val duration = _durationMs.value
        _positionMs.value = position.coerceIn(0L, if (duration > 0) duration - 1 else Long.MAX_VALUE)
        _progress.value = if (duration > 0) _positionMs.value.toFloat() / duration else 0f
    }

    fun checkpointPlayback() {
        val track = _currentMediaItem.value ?: return
        if (currentRoom.value != null || isResolvingStream) return
        if (resumePending) {
            store.savePlayback(track, _positionMs.value)
        } else if (playbackBridge.resumeEnabled) {
            val position = playbackBridge.lyricPosition(track.id) ?: return
            store.savePlayback(track.copy(duration = track.duration?.takeIf { it > 0L } ?: _durationMs.value.takeIf { it > 0L }), position)
        }
    }

    // Start Media3 once under the setup loader, never on a timer during a swipe.
    // A recreated loader can call this again before the controller connects.
    @androidx.annotation.MainThread
    internal fun preparePlayback() {
        if (controllerRequested) return
        controllerRequested = true
        val sessionToken = SessionToken(
            context,
            ComponentName(context, MediaService::class.java)
        )
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture.addListener({
            val controller = controllerFuture.get()
            player = controller
            firstController.complete(Unit)
            controller.repeatMode = if (_repeatMode.value == 2) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            controller.addListener(object : Player.Listener {
                private fun matchesExpectedItem(): Boolean {
                    val expected = activeExpectedMediaId
                    val curId = player?.currentMediaItem?.mediaId
                    return expected == null || curId == expected
                }

                override fun onMediaItemTransition(
                    mediaItem: androidx.media3.common.MediaItem?,
                    reason: Int
                ) {
                    if (isResolvingStream || mediaItem == null) return
                    val ctrl = player ?: return

                    // A notification can restore a real item before the in-app Play button is used.
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                        (resumePending || _currentMediaItem.value == null) && playbackBridge.resumeEnabled) {
                        val track = _currentMediaItem.value ?: _listenAgain.value.firstOrNull()
                        if (track != null && track.id == mediaItem.mediaId) {
                            if (_currentMediaItem.value == null) restorePlayback(track, ctrl.currentPosition)
                            resumePending = false
                            retryCountForCurrentItem = 0
                            failedStreamSources.clear()
                            currentStreamSource = null
                            loadLyricsFor(track, forceNetwork = false)
                            syncNextUpPreview()
                            refillRadio()
                        }
                    }
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                        translationJob?.cancel()
                        translationJob = null
                        _showLyricsTranslation.value = false
                        _isTranslatingLyrics.value = false
                        _positionMs.value = 0L
                        _progress.value = 0f
                        flushListeningTick()
                        if (ctrl.isPlaying) {
                            lastTickMs = android.os.SystemClock.elapsedRealtime()
                            startProgressUpdates()
                        }
                        if (listeningRoomRepo.isHost.value) {
                            listeningRoomRepo.broadcastHostState(
                                vibe = playbackVibe.value,
                                song = _currentMediaItem.value,
                                isPlaying = ctrl.isPlaying,
                                positionMs = 0L,
                                force = true
                            )
                        }
                        return
                    }

                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        val nextQueueIdx = currentIndex + 1
                        val nextItem = queue.getOrNull(nextQueueIdx)
                        if (nextItem != null && mediaItem.mediaId == nextItem.id) {
                            val outgoing = _currentMediaItem.value
                            translationJob?.cancel()
                            translationJob = null
                            _showLyricsTranslation.value = false
                            _isTranslatingLyrics.value = false
                            flushListeningTick()
                            flowListen.reset()
                            if (isRadioMode && outgoing != null) {
                                upNextEngine.recordEngagedPlay(outgoing)
                            }

                            currentIndex = nextQueueIdx
                            activeExpectedMediaId = nextItem.id
                            retriedCurrentItem = false
                            retryCountForCurrentItem = 0
                            failedStreamSources.clear()
                            currentStreamSource = if (downloadManager.getLocalUriIfExists(nextItem.id) != null) {
                                "offline_file"
                            } else {
                                repository.getCachedSource(nextItem, _audioQuality.value)
                            }

                            // Keep player window compact (current item at index 0) without interrupting playback
                            val curIdx = ctrl.currentMediaItemIndex
                            if (curIdx > 0 && ctrl.mediaItemCount > curIdx) {
                                ctrl.removeMediaItems(0, curIdx)
                            }

                            stopMomentLoop()
                            _currentMediaItem.value = nextItem
                            playbackBridge.hasNext = true
                            playbackBridge.hasPrevious = true
                            shouldAutoPlayWhenReady = ctrl.playWhenReady
                            _isManuallyPaused.value = !ctrl.playWhenReady
                            _isPlaying.value = ctrl.isPlaying
                            _isBuffering.value = ctrl.playbackState == Player.STATE_BUFFERING
                            _positionMs.value = 0L
                            _durationMs.value = ctrl.duration.takeIf { it > 0L } ?: nextItem.duration ?: 0L
                            _progress.value = 0f
                            if (ctrl.isPlaying) {
                                lastTickMs = android.os.SystemClock.elapsedRealtime()
                                startProgressUpdates()
                            }

                            loadLyricsFor(nextItem, forceNetwork = false)
                            recordSessionHistory(nextItem)
                            recordPlayAsync(nextItem)

                            if (listeningRoomRepo.isHost.value) {
                                listeningRoomRepo.broadcastHostState(
                                    vibe = playbackVibe.value,
                                    song = nextItem,
                                    isPlaying = ctrl.isPlaying,
                                    positionMs = 0L,
                                    force = true
                                )
                            }

                            refillRadio()
                            syncNextUpPreview()
                        }
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isResolvingStream || !matchesExpectedItem()) return
                    _isPlaying.value = isPlaying
                    if (isPlaying) {
                        shouldAutoPlayWhenReady = false
                        _isManuallyPaused.value = false
                        _isBuffering.value = false
                        // A stream may fail again beyond its initial buffer. Reset only on a new track.
                        lastTickMs = android.os.SystemClock.elapsedRealtime()
                        startProgressUpdates()
                        if (listeningRoomRepo.isHost.value) {
                            listeningRoomRepo.broadcastHostState(
                                vibe = playbackVibe.value,
                                song = _currentMediaItem.value,
                                isPlaying = true,
                                positionMs = getLivePlaybackPositionMs(),
                                force = true
                            )
                        }
                    } else {
                        flushListeningTick(push = true)
                        progressJob?.cancel()
                        syncProgressOnce()
                        if (listeningRoomRepo.isHost.value) {
                            listeningRoomRepo.broadcastHostState(
                                vibe = playbackVibe.value,
                                song = _currentMediaItem.value,
                                isPlaying = false,
                                positionMs = getLivePlaybackPositionMs(),
                                force = true
                            )
                        }
                    }
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (suppressPauseReset && !playWhenReady) {
                        suppressPauseReset = false
                        return
                    }
                    if (!matchesExpectedItem()) return
                    if (isResolvingStream) {
                        // A notification pause during a retry must win over the pending auto-start.
                        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                            shouldAutoPlayWhenReady = false
                            _isManuallyPaused.value = true
                        }
                        return
                    }
                    _isManuallyPaused.value = !playWhenReady
                    if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                        shouldAutoPlayWhenReady = false
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (isResolvingStream || !matchesExpectedItem()) {
                        if (isResolvingStream) _isBuffering.value = true
                        return
                    }
                    _isBuffering.value = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        syncProgressOnce()
                        if (shouldAutoPlayWhenReady) {
                            val ctrl = player
                            if (ctrl != null && (!ctrl.playWhenReady || !ctrl.isPlaying)) {
                                ctrl.playWhenReady = true
                                ctrl.play()
                            }
                        }
                    } else if (playbackState == Player.STATE_ENDED) {
                        translationJob?.cancel()
                        translationJob = null
                        _showLyricsTranslation.value = false
                        _isTranslatingLyrics.value = false
                        flushListeningTick()
                        advanceToNextTrack(isUserSkip = false)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (isResolvingStream || !matchesExpectedItem()) return
                    Log.e("Breeze", "ExoPlayer Error: ${error.errorCodeName}", error)
                    val cur = _currentMediaItem.value
                    if (cur != null && retryCountForCurrentItem < 3) {
                        retryCountForCurrentItem++
                        retriedCurrentItem = true
                        currentStreamSource?.let { failedStreamSources.add(it) }
                        val resumePos = (player?.currentPosition ?: 0L).coerceAtLeast(0L)
                        startPlayback(cur, forceRefresh = true, startPositionMs = resumePos,
                            playAutomatically = (player?.playWhenReady == true || shouldAutoPlayWhenReady) &&
                                !_isManuallyPaused.value)
                        return
                    }
                    shouldAutoPlayWhenReady = false
                    _isManuallyPaused.value = true
                    _isBuffering.value = false
                    player?.pause()
                    Toast.makeText(
                        context,
                        "Playback failed (${error.errorCodeName})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            })

            // The service may have continued playing after the previous activity was removed.
            val live = controller.currentMediaItem
            if (playbackNonce == 0L && live != null && playbackBridge.resumeEnabled &&
                controller.playbackState != Player.STATE_IDLE && controller.playbackState != Player.STATE_ENDED
            ) {
                val metadata = live.mediaMetadata
                val track = MediaItem(live.mediaId, metadata.title?.toString().orEmpty(),
                    metadata.artist?.toString().orEmpty(), metadata.artworkUri?.toString(),
                    controller.duration.takeIf { it > 0L })
                if (_currentMediaItem.value?.id != track.id) restorePlayback(track, controller.currentPosition)
                resumePending = false
                _isPlaying.value = controller.isPlaying
                _isManuallyPaused.value = !controller.playWhenReady
                _isBuffering.value = controller.playbackState == Player.STATE_BUFFERING
                syncProgressOnce()
                if (controller.isPlaying) {
                    lastTickMs = android.os.SystemClock.elapsedRealtime()
                    startProgressUpdates()
                }
                syncNextUpPreview()
            }
            pendingControllerPlay?.let { pending ->
                pendingControllerPlay = null
                pending(controller)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Serialize recap updates with play history and restore. The final tick must survive onCleared.
    private var listeningWrite: Job? = null
    private fun flushListeningTick(continuing: Boolean = false, push: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        val delta = if (lastTickMs > 0L) (now - lastTickMs).coerceIn(0L, 10_000L) else 0L
        lastTickMs = if (continuing) now else 0L
        if (delta > 0L) observeListen(delta)
        if (delta == 0L && !push) return
        val revision = libraryRevision
        val previous = listeningWrite
        listeningWrite = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            previous?.join()
            if (delta > 0L) {
                synchronized(store) {
                    if (revision != libraryRevision) return@launch
                    _totalListeningMs.value = store.addListeningMs(delta)
                }
                cloudSync.scheduleStatsPush()
            }
            if (push) cloudSync.flushPendingPushAsync()
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            var counter = 0
            while (isActive) {
                syncProgressOnce()
                counter++
                if (counter % 20 == 0 && _isPlaying.value) {
                    flushListeningTick(continuing = true)
                }
                if (counter % 40 == 0 && _isPlaying.value && listeningRoomRepo.isHost.value) {
                    listeningRoomRepo.broadcastHostState(
                        vibe = playbackVibe.value,
                        song = _currentMediaItem.value,
                        isPlaying = true,
                        positionMs = getLivePlaybackPositionMs(),
                        force = false
                    )
                }
                delay(100L)
            }
        }
    }

    private fun syncProgressOnce() {
        val controller = player ?: return
        if (isResolvingStream || controller.currentMediaItem?.mediaId != activeExpectedMediaId) return
        val dur = controller.duration.takeIf { it > 0L } ?: _currentMediaItem.value?.duration ?: 0L
        val pos = controller.currentPosition.coerceAtLeast(0L)
        _durationMs.value = dur
        _positionMs.value = pos
        _progress.value = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
    }

    fun lyricPositionMs(): Long {
        val id = activeExpectedMediaId
        if (isResolvingStream || id == null) return _positionMs.value
        return playbackBridge.lyricPosition(id) ?: getLivePlaybackPositionMs()
    }

    fun getLivePlaybackPositionMs(): Long {
        val controller = player ?: return _positionMs.value
        if (isResolvingStream || controller.currentMediaItem?.mediaId != activeExpectedMediaId) return _positionMs.value
        return controller.currentPosition.coerceAtLeast(0L)
    }

    fun seekToFraction(fraction: Float) {
        if (resumePending) {
            seekToMs((_durationMs.value * fraction.coerceIn(0f, 1f)).toLong())
            return
        }
        val controller = player ?: return
        val dur = controller.duration.takeIf { it > 0L } ?: _durationMs.value
        if (dur <= 0L) return
        val targetMs = (dur * fraction.coerceIn(0f, 1f)).toLong()
        checkMomentSeek(targetMs)
        controller.seekTo(targetMs)
        _positionMs.value = targetMs
        _progress.value = fraction.coerceIn(0f, 1f)
        if (listeningRoomRepo.isHost.value) {
            listeningRoomRepo.broadcastHostState(
                vibe = playbackVibe.value,
                song = _currentMediaItem.value,
                isPlaying = _isPlaying.value,
                positionMs = targetMs,
                force = true
            )
        }
    }

    fun seekToMs(targetMs: Long) {
        if (resumePending) {
            updateSavedPosition(targetMs)
            checkpointPlayback()
            return
        }
        val controller = player ?: return
        val safeMs = targetMs.coerceAtLeast(0L)
        checkMomentSeek(safeMs)
        controller.seekTo(safeMs)
        _positionMs.value = safeMs
        val dur = controller.duration.takeIf { it > 0L } ?: _durationMs.value
        if (dur > 0L) {
            _progress.value = (safeMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }
        if (listeningRoomRepo.isHost.value) {
            listeningRoomRepo.broadcastHostState(
                vibe = playbackVibe.value,
                song = _currentMediaItem.value,
                isPlaying = _isPlaying.value,
                positionMs = safeMs,
                force = true
            )
        }
    }

    fun openLyrics() {
        if (!areLyricsAvailable) return
        _isQueueOpen.value = false
        _isLyricsOpen.value = true
        val cur = _currentMediaItem.value ?: return
        if (_lyricsData.value == null && !_isLyricsLoading.value) {
            loadLyricsFor(cur, forceNetwork = false)
        }
    }

    fun closeLyrics() {
        _isLyricsOpen.value = false
    }

    private var wrappedLoad: Job? = null

    fun openWrapped() = loadWrapped(null)

    fun closeWrapped() {
        wrappedLoad?.cancel()
        _isWrappedOpen.value = false
    }

    fun setWrappedScope(scope: WrappedScope) {
        if (_wrappedScope.value == scope) return
        _wrappedScope.value = scope
        loadWrapped(scope)
    }

    private fun loadWrapped(requested: WrappedScope?) {
        wrappedLoad?.cancel()
        flushListeningTick(continuing = player?.isPlaying == true)
        val pendingTime = listeningWrite
        wrappedLoad = viewModelScope.launch {
            pendingTime?.join()
            val (stats, hasData) = withContext(Dispatchers.IO) {
                val counts = store.getAllPlayCounts()
                val history = store.getHistory()
                val songs = store.getTotalSongsListened()
                val (time, recap) = synchronized(store) {
                    store.getTotalListeningMs() to store.readRawRecapMap()
                }
                fun build(period: WrappedScope) = WrappedEngine.buildPeriodStats(
                    scope = period, playCounts = counts, history = history,
                    totalSongsListened = songs, totalListeningMs = time, recap = recap
                )
                val first = build(requested ?: WrappedScope.YEARLY)
                val period = if (requested == null && first.isEmpty && (songs > 0 || history.isNotEmpty())) {
                    build(WrappedScope.ALL_TIME)
                } else first
                period to (songs > 0 || time > 0L || history.isNotEmpty() || counts.isNotEmpty())
            }
            _wrappedHasCareerData.value = hasData
            _wrappedScope.value = stats.scope
            _wrappedStats.value = stats
            _isWrappedOpen.value = true
        }
    }

    fun saveWrappedPlaylist(name: String, tracks: List<MediaItem>) {
        if (tracks.isEmpty()) return
        createPlaylist(name, tracks)
        Toast.makeText(context, uiText(R.string.ui_saved_x1_to_playlists, name), Toast.LENGTH_SHORT).show()
    }

    fun refreshLyrics() {
        val cur = _currentMediaItem.value ?: return
        loadLyricsFor(cur, forceNetwork = true)
    }

    fun toggleLyricsTranslation() {
        val next = !_showLyricsTranslation.value
        _showLyricsTranslation.value = next
        translationJob?.cancel()
        translationJob = null
        if (!next) {
            _isTranslatingLyrics.value = false
            return
        }
        val id = _currentMediaItem.value?.id ?: return
        translateCurrentLines(id, _lyricLines.value)
    }

    private fun translateCurrentLines(id: String, lines: List<LyricLine>) {
        translationJob?.cancel()
        _isTranslatingLyrics.value = false
        if (!_showLyricsTranslation.value || lines.none { !it.isBlank && it.translation.isNullOrBlank() }) return
        translationJob = viewModelScope.launch {
            _isTranslatingLyrics.value = true
            try {
                var current = lines
                fun valid() = isActive && _currentMediaItem.value?.id == id &&
                    _showLyricsTranslation.value && _lyricLines.value === current
                val alreadyEnglish = lyricsRepository.translateLines(lines) { partial ->
                    withContext(Dispatchers.Main.immediate) {
                        if (valid()) {
                            _lyricLines.value = partial
                            current = _lyricLines.value
                        }
                    }
                }
                if (valid() && current.none { !it.translation.isNullOrBlank() }) {
                    _showLyricsTranslation.value = false
                    val message = if (alreadyEnglish) R.string.lyrics_already_english else R.string.lyrics_translation_unavailable
                    Toast.makeText(context, uiText(message), Toast.LENGTH_SHORT).show()
                }
            } finally {
                if (isActive) _isTranslatingLyrics.value = false
            }
        }
    }

    private var lyricRecordingId: String? = null

    private fun loadLyricsFor(
        item: MediaItem,
        forceNetwork: Boolean,
        recording: MediaItem = repository.matchedRecording(item, _audioQuality.value) ?: item
    ) {
        if (!areLyricsAvailable) {
            clearActiveLyrics()
            return
        }
        lyricsJob?.cancel()
        lyricRecordingId = recording.id
        translationJob?.cancel()
        _isTranslatingLyrics.value = false
        val durSec = (recording.duration ?: _durationMs.value).coerceAtLeast(0L) / 1000.0
        if (!forceNetwork) {
            _lyricsData.value = null
            _lyricLines.value = emptyList()
        }
        _isLyricsLoading.value = _lyricLines.value.isEmpty()

        lyricsJob = viewModelScope.launch {
            try {
                val cached = withContext(Dispatchers.IO) {
                    lyricsRepository.getCachedLyrics(recording.title, recording.artist, durSec, recording.id)
                }
                if (cached != null) {
                    applyLoadedLyrics(item.id, cached, recording.title, recording.artist)
                    if (!forceNetwork && (cached.hasSynced || cached.instrumental)) return@launch
                }
                val loaded = lyricsRepository.getLyrics(
                    videoId = recording.id,
                    trackName = recording.title,
                    artistName = recording.artist,
                    durationSeconds = durSec,
                    forceNetwork = forceNetwork
                ) { preview ->
                    withContext(Dispatchers.Main.immediate) {
                        if (_lyricsData.value?.hasSynced != true && (preview.hasSynced || _lyricLines.value.isEmpty())) {
                            applyLoadedLyrics(item.id, preview, recording.title, recording.artist)
                        }
                    }
                }
                if (_currentMediaItem.value?.id == item.id && loaded != _lyricsData.value &&
                    (loaded != null || _lyricLines.value.isEmpty())) {
                    applyLoadedLyrics(item.id, loaded, recording.title, recording.artist)
                }
            } finally {
                if (isActive && _currentMediaItem.value?.id == item.id) _isLyricsLoading.value = false
            }
        }
    }

    private suspend fun applyLoadedLyrics(
        itemId: String,
        loaded: LyricsData?,
        trackTitle: String? = null,
        artistName: String? = null
    ) {
        if (_currentMediaItem.value?.id != itemId) return
        if (loaded == null) {
            _lyricsData.value = null
            _lyricLines.value = emptyList()
            return
        }
        val parsed = withContext(Dispatchers.Default) {
            val raw = when {
                loaded.hasSynced -> LrcParser.parse(
                    synced = loaded.syncedLyrics.orEmpty(),
                    romaji = loaded.romajiLyrics,
                    translation = loaded.translationLyrics
                )
                !loaded.plainLyrics.isNullOrBlank() -> LrcParser.parsePlain(loaded.plainLyrics)
                else -> emptyList()
            }
            val result = LrcParser.stripLeadingMetadata(
                lines = raw,
                trackTitle = trackTitle ?: loaded.trackName,
                artistName = artistName ?: loaded.artistName
            )
            // Pre-compute word timings off the UI thread so line switches never hitch scroll
            for (line in result) {
                if (!line.isBlank) line.resolvedWords
            }
            result
        }
        if (_currentMediaItem.value?.id != itemId) return
        _lyricLines.value = parsed
        _lyricsData.value = loaded
        _isLyricsLoading.value = false
        translateCurrentLines(itemId, _lyricLines.value)
    }

    fun skipToNext() {
        advanceToNextTrack(isUserSkip = true)
    }

    fun toggleShuffle() {
        val nextShuffle = !_isShuffleEnabled.value
        _isShuffleEnabled.value = nextShuffle
        if (queue.size > currentIndex + 2 && currentIndex >= 0) {
            val head = queue.subList(0, currentIndex + 1).toList()
            val tail = queue.subList(currentIndex + 1, queue.size).shuffled()
            queue.clear()
            queue.addAll(head)
            queue.addAll(tail)
            syncNextUpPreview()
        } else if (isRadioMode && nextShuffle) {
            val cur = _currentMediaItem.value
            if (cur != null) {
                populateUpcomingRadio(seedItem = cur)
            }
        }
    }

    fun cycleRepeatMode() {
        val nextMode = (_repeatMode.value + 1) % 3
        _repeatMode.value = nextMode
        player?.repeatMode = if (nextMode == 2) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        syncNextUpPreview()
    }

    private fun advanceToNextTrack(isUserSkip: Boolean) {
        if (isGuestListeningRoomActive()) return
        val cur = _currentMediaItem.value
        if (isUserSkip && cur != null) {
            if (lastTickMs > 0L) flushListeningTick(continuing = true)
            observeListen(0L, skipped = true)
        }
        if (!isUserSkip && timedQueue.containsKey(queue.getOrNull(currentIndex))) {
            when {
                _repeatMode.value == 2 -> playQueueItemAt(currentIndex)
                currentIndex < queue.lastIndex -> playQueueItemAt(currentIndex + 1)
                _repeatMode.value == 1 -> playQueueItemAt(0)
                else -> {
                    shouldAutoPlayWhenReady = false
                    player?.pause()
                }
            }
            return
        }
        if (!isUserSkip && _repeatMode.value == 2) {
            player?.seekTo(0L)
            player?.play()
            _positionMs.value = 0L
            _progress.value = 0f
            return
        }

        if (isRadioMode && cur != null) {
            if (!isUserSkip) {
                upNextEngine.recordEngagedPlay(cur)
            } else {
                val posSec = (player?.currentPosition ?: 0L) / 1000L
                val totalSec = (_durationMs.value) / 1000L
                if (posSec in 1L..23L && (totalSec == 0L || totalSec > 40L)) {
                    upNextEngine.recordQuickSkip(cur)
                } else if (posSec >= 60L) {
                    upNextEngine.recordEngagedPlay(cur)
                }
            }
        }

        if (currentIndex + 1 in queue.indices) {
            currentIndex++
            retriedCurrentItem = false
            playFromQueueIndex(currentIndex)
            refillRadio()
            return
        }

        if (cur != null && (isRadioMode || queue.size <= 1 || (!isUserSkip && _repeatMode.value == 0))) {
            isRadioMode = true
            radioJob?.cancel()
            loadRadio(cur, RadioQueue.TARGET, advance = true)
        } else if (queue.isNotEmpty() && (_repeatMode.value == 1 || isUserSkip)) {
            currentIndex = 0
            retriedCurrentItem = false
            playFromQueueIndex(0)
        }
    }

    fun skipToPrevious() {
        if (resumePending && _positionMs.value > 3000L) {
            seekToMs(0L)
            return
        }
        val moment = timedQueue[queue.getOrNull(currentIndex)]
        if (moment != null) {
            val elapsed = (player?.currentPosition ?: 0L) - moment.startMs
            playQueueItemAt(if (elapsed > 3000L || currentIndex == 0) currentIndex else currentIndex - 1)
            return
        }
        stopMomentLoop()
        val pos = player?.currentPosition ?: 0L
        if (pos > 3000L) {
            player?.seekTo(0L)
            return
        }
        if (queue.isEmpty()) return
        val prevIdx = if (currentIndex - 1 < 0) queue.lastIndex else currentIndex - 1
        currentIndex = prevIdx
        retriedCurrentItem = false
        playFromQueueIndex(prevIdx)
    }

    private fun playFromQueueIndex(index: Int) {
        val item = queue[index]
        recordSessionHistory(item)
        val moment = timedQueue[item]
        if (moment != null && seekLoadedMoment(moment)) {
            armQueuedMoment(moment, playbackNonce)
            syncNextUpPreview()
            return
        }
        startPlayback(item, forceRefresh = false, startPositionMs = moment?.startMs ?: 0L)
        syncNextUpPreview()
        recordPlayAsync(item)
    }

    fun stopPlayback() = stopPlayback(clearSaved = true)

    private fun stopPlayback(clearSaved: Boolean) {
        leaveFlow()
        timedQueue.clear()
        resumePending = false
        playbackBridge.resumeEnabled = false
        queueArtworkJob?.cancel()
        warmedArtwork = emptySet()
        if (clearSaved) store.clearPlayback()
        queue.clear()
        currentIndex = -1
        selectVibe(PlaybackVibe.ORIGINAL)
        setSleepTimer(0)
        ++playbackNonce
        activeExpectedMediaId = null
        isResolvingStream = false
        suppressPauseReset = false
        shouldAutoPlayWhenReady = false
        flushListeningTick()
        lyricsJob?.cancel()
        translationJob?.cancel()
        searchJob?.cancel()
        importFetchJob?.cancel()
        radioJob?.cancel()
        playJob?.cancel()
        prefetchNextJob?.cancel()
        progressJob?.cancel()
        player?.stop()
        player?.clearMediaItems()
        stopMomentLoop()
        _currentMediaItem.value = null
        _isPlayerOpen.value = false
        _isLyricsOpen.value = false
        _isQueueOpen.value = false
        _lyricsData.value = null
        _lyricLines.value = emptyList()
        _isPlaying.value = false
        _isManuallyPaused.value = true
        _isBuffering.value = false
        _positionMs.value = 0L
        _durationMs.value = 0L
        _progress.value = 0f
        _nextUpItem.value = null
        _queueItems.value = emptyList()
        _currentQueueIndex.value = -1
    }

    fun onSearchQueryChanged(query: String) {
        val trimmed = query.trim()
        searchJob?.cancel()
        if (trimmed.isEmpty()) {
            _searchResults.value = emptyList()
            _searchArtists.value = emptyList()
            _searchPlaylists.value = emptyList()
            _isSearching.value = false
            _lastSearchedQuery.value = ""
            return
        }
        if (trimmed.length < 2) {
            return
        }
        searchJob = viewModelScope.launch {
            delay(340L)
            executeSearch(trimmed, saveHistory = false)
        }
    }

    fun search(query: String, saveHistory: Boolean = true) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            clearSearch()
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(trimmed, saveHistory = saveHistory)
        }
    }

    private suspend fun executeSearch(trimmed: String, saveHistory: Boolean) {
        _isSearching.value = true
        try {
            val catalog = repository.searchUserCatalogRich(trimmed)
            _lastSearchedQuery.value = trimmed
            _searchResults.value = catalog.tracks
            _searchArtists.value = withContext(Dispatchers.Default) {
                ArtistDirectory.search(trimmed, directory.values.flatten(), catalog.artists).take(16)
            }
            _searchPlaylists.value = catalog.playlists
            if (!_batterySaver.value && catalog.tracks.isNotEmpty()) {
                repository.prefetchBatch(catalog.tracks, _audioQuality.value, maxCount = 2)
            }
            if (saveHistory && (catalog.tracks.isNotEmpty() || catalog.artists.isNotEmpty() || catalog.playlists.isNotEmpty())) {
                _recentSearches.value = store.addRecentSearch(trimmed)
            }
        } finally {
            _isSearching.value = false
        }
    }

    fun recordSearchSelection(query: String) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            _recentSearches.value = store.addRecentSearch(trimmed)
        }
    }

    fun removeRecentSearch(query: String) {
        _recentSearches.value = store.removeRecentSearch(query)
    }

    fun clearRecentSearches() {
        _recentSearches.value = store.clearRecentSearches()
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchResults.value = emptyList()
        _searchArtists.value = emptyList()
        _searchPlaylists.value = emptyList()
        _isSearching.value = false
        _lastSearchedQuery.value = ""
    }

    fun openPlayer() {
        _isPlayerOpen.value = true
    }

    fun openEqualizer() {
        _isEqualizerOpen.value = true
    }

    fun closeEqualizer() {
        _isEqualizerOpen.value = false
    }

    fun closePlayer() {
        _isQueueOpen.value = false
        _isLyricsOpen.value = false
        _isPlayerOpen.value = false
    }

    fun togglePlayPause() {
        if (resumePending) {
            val track = _currentMediaItem.value ?: return
            startPlayback(track, forceRefresh = false, startPositionMs = _positionMs.value)
            refillRadio()
            return
        }
        if (isResolvingStream) {
            shouldAutoPlayWhenReady = !shouldAutoPlayWhenReady
            _isManuallyPaused.value = !shouldAutoPlayWhenReady
            return
        }
        val controller = player ?: return
        val selected = _currentMediaItem.value ?: return
        if (controller.currentMediaItem?.mediaId != selected.id || controller.playerError != null ||
            controller.playbackState == Player.STATE_IDLE) {
            if (controller.playerError != null) repository.invalidateStream(selected.id)
            startPlayback(selected, forceRefresh = false, startPositionMs = _positionMs.value)
            return
        }
        if (controller.isPlaying || controller.playWhenReady) {
            shouldAutoPlayWhenReady = false
            _isManuallyPaused.value = true
            controller.pause()
        } else {
            shouldAutoPlayWhenReady = true
            _isManuallyPaused.value = false
            controller.playWhenReady = true
            controller.play()
        }
    }

    // --- Live Rooms (Firebase Sync Stages) ---

    private fun wireListeningRoomCallbacks() {
        listeningRoomRepo.onVibeRejected = {
            if (isRoomHost.value) {
                playbackBridge.selectVibe(PlaybackVibe.ORIGINAL)
                publishRoomPlayback()
                _roomErrorMessage.value = "This room does not support shared vibes yet. Restored Original."
            }
        }
        listeningRoomRepo.onSyncTrackRequested = { item, targetPositionMs, shouldPlay ->
            ContextCompat.getMainExecutor(context).execute {
                if (!isGuestListeningRoomActive() || currentRoom.value?.state?.songId != item.id) return@execute
                playFromRoom(
                    song = item,
                    startPositionMs = targetPositionMs,
                    playAutomatically = shouldPlay
                )
            }
        }
        listeningRoomRepo.onSyncPlaybackStateRequested = { shouldPlay, targetPositionMs, shouldSeek ->
            ContextCompat.getMainExecutor(context).execute {
                if (!isGuestListeningRoomActive() || isResolvingStream) return@execute
                val controller = player ?: return@execute
                if (shouldSeek || kotlin.math.abs(controller.currentPosition - targetPositionMs) > 850L) {
                    seekToMs(targetPositionMs)
                }
                if (shouldPlay && !controller.isPlaying) {
                    shouldAutoPlayWhenReady = true
                    controller.playWhenReady = true
                    controller.play()
                } else if (!shouldPlay && (controller.isPlaying || controller.playWhenReady)) {
                    shouldAutoPlayWhenReady = false
                    controller.pause()
                }
            }
        }
    }

    private fun playFromRoom(
        song: MediaItem,
        startPositionMs: Long,
        playAutomatically: Boolean
    ) {
        // A listener follows the host's next broadcast, never a stale personal queue.
        timedQueue.clear()
        queue.clear()
        queue.add(song)
        currentIndex = 0
        isRadioMode = true
        syncNextUpPreview()
        startPlayback(
            item = song,
            forceRefresh = false,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            playAutomatically = playAutomatically
        )
    }

    fun openRoomLobby() {
        if (_batterySaver.value) {
            listeningRoomRepo.stopLobbyListener()
            return
        }
        listeningRoomRepo.startLobbyListener()
    }

    fun closeRoomLobby() {
        listeningRoomRepo.stopLobbyListener()
    }

    fun refreshRoomLobby() {
        if (_batterySaver.value) return
        listeningRoomRepo.refreshLobbyOnce()
    }

    fun openRoomStage() {
        if (_batterySaver.value) {
            _isRoomStageOpen.value = false
            _roomErrorMessage.value = "Live Rooms are paused while Battery Saver is enabled."
            return
        }
        _isPlayerOpen.value = false
        _isLyricsOpen.value = false
        _isQueueOpen.value = false
        _isEqualizerOpen.value = false
        _isRoomStageOpen.value = true
    }

    fun minimizeRoomStage() {
        _isRoomStageOpen.value = false
    }

    fun clearRoomError() {
        _roomErrorMessage.value = null
    }

    fun clearRoomClosedNotice() {
        listeningRoomRepo.clearRoomClosedNotice()
    }

    fun createLiveRoom(name: String, isPublic: Boolean, accessKey: String? = null) {
        if (_batterySaver.value) {
            _roomErrorMessage.value = "Disable Battery Saver to host Live Rooms."
            return
        }
        if (_isRoomBusy.value) return
        _roomErrorMessage.value = null
        _isRoomBusy.value = true
        viewModelScope.launch {
            val result = listeningRoomRepo.createRoom(
                name = name,
                isPublic = isPublic,
                accessKey = accessKey,
                initialSong = _currentMediaItem.value,
                isPlaying = _isPlaying.value,
                positionMs = getLivePlaybackPositionMs()
            )
            _isRoomBusy.value = false
            result.onSuccess {
                openRoomStage()
            }.onFailure { err ->
                _roomErrorMessage.value = err.message ?: "Could not create live room"
            }
        }
    }

    fun joinLiveRoom(room: SyncRoom, explicitKey: String? = null) {
        if (_batterySaver.value) {
            _roomErrorMessage.value = "Disable Battery Saver to join Live Rooms."
            return
        }
        if (_isRoomBusy.value) return
        _roomErrorMessage.value = null
        _isRoomBusy.value = true
        viewModelScope.launch {
            val result = listeningRoomRepo.joinRoom(room.id, explicitKey)
            _isRoomBusy.value = false
            result.onSuccess {
                openRoomStage()
            }.onFailure { err ->
                _roomErrorMessage.value = err.message ?: "Could not join live room"
            }
        }
    }

    fun joinLiveRoomByInput(rawInput: String, explicitKey: String? = null) {
        if (_batterySaver.value) {
            _roomErrorMessage.value = "Disable Battery Saver to join Live Rooms."
            return
        }
        if (_isRoomBusy.value) return
        _roomErrorMessage.value = null
        _isRoomBusy.value = true
        viewModelScope.launch {
            val result = listeningRoomRepo.joinRoom(rawInput, explicitKey)
            _isRoomBusy.value = false
            result.onSuccess {
                openRoomStage()
            }.onFailure { err ->
                _roomErrorMessage.value = err.message ?: "Room not found"
            }
        }
    }

    fun leaveLiveRoom(endHosted: Boolean = true) {
        _isRoomStageOpen.value = false
        listeningRoomRepo.leaveRoom(endHosted = endHosted)
    }

    fun deleteHostedRoom(roomId: String) {
        viewModelScope.launch {
            runCatching {
                listeningRoomRepo.deleteHostedRoom(roomId)
            }.onFailure { err ->
                _roomErrorMessage.value = err.message ?: "Failed to close room"
            }
        }
    }

    fun forceResyncRoom() {
        val room = listeningRoomRepo.currentRoom.value ?: return
        if (listeningRoomRepo.isHost.value) return
        val state = room.state ?: return
        val song = state.toMediaItemOrNull() ?: return
        val targetPos = listeningRoomRepo.computeDriftAdjustedPositionMs(state)
        val curId = _currentMediaItem.value?.id
        if (curId != song.id) {
            playFromRoom(song, targetPos, state.isPlaying)
        } else {
            seekToMs(targetPos)
            val ctrl = player
            if (ctrl != null) {
                if (state.isPlaying && !ctrl.isPlaying) {
                    shouldAutoPlayWhenReady = true
                    ctrl.playWhenReady = true
                    ctrl.play()
                } else if (!state.isPlaying && (ctrl.isPlaying || ctrl.playWhenReady)) {
                    shouldAutoPlayWhenReady = false
                    ctrl.pause()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        listeningRoomRepo.stopLobbyListener()
        playbackBridge.unregister()
        flushListeningTick()
        lyricsJob?.cancel()
        translationJob?.cancel()
        searchJob?.cancel()
        importFetchJob?.cancel()
        radioJob?.cancel()
        playJob?.cancel()
        prefetchNextJob?.cancel()
        progressJob?.cancel()
        player?.release()
    }

    companion object {
        private const val HOME_FEED_REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
