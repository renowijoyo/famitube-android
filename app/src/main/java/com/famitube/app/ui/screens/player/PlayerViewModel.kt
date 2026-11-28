package com.famitube.app.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.famitube.app.data.model.AddKidPlaylistItemRequest
import com.famitube.app.data.model.KidPlaylist
import com.famitube.app.data.model.SourceType
import com.famitube.app.data.model.VideoDetailResponse
import com.famitube.app.data.repository.FamiTubeRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val isLoading: Boolean = true,
    val video: VideoDetailResponse? = null,
    val isFavorite: Boolean = false,
    val isLimitExceeded: Boolean = false,
    val remainingMinutes: Int = 45,
    val errorMessage: String? = null
)

class PlayerViewModel(
    private val repository: FamiTubeRepository,
    private val videoId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
    val favoriteIdsFlow: StateFlow<Set<String>> = repository.favoriteIdsFlow
    val ageFilterFlow: StateFlow<String> = repository.getPreferences().ageFilterFlow

    private var timerJob: Job? = null

    init {
        loadVideo()
    }

    private fun loadVideo() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)

            val isExceeded = repository.getPreferences().isDailyLimitExceeded()
            val remaining = repository.getPreferences().getRemainingMinutes()
            val isFav = repository.isFavorite(videoId)

            if (isExceeded) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isLimitExceeded = true,
                    remainingMinutes = 0
                )
                return@launch
            }

            if (videoId.startsWith("yt:")) {
                val ytId = videoId.removePrefix("yt:")
                val historyItem = repository.getKidHistory().getOrNull()?.firstOrNull {
                    it.youtubeVideoId == ytId || it.itemKey == ytId
                }
                val detail = VideoDetailResponse(
                    id = videoId,
                    title = historyItem?.title ?: "Approved Video",
                    description = "Approved YouTube video for safe watching.",
                    sourceType = SourceType.YOUTUBE,
                    sourceUrl = "https://www.youtube.com/watch?v=$ytId",
                    youtubeVideoId = ytId,
                    thumbnailUrl = historyItem?.thumbnailUrl ?: "https://i.ytimg.com/vi/$ytId/hqdefault.jpg",
                    channelId = "",
                    channelTitle = historyItem?.channelTitle ?: "YouTube",
                    channelAvatar = "",
                    category = "YouTube"
                )
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    video = detail,
                    isFavorite = isFav,
                    isLimitExceeded = false,
                    remainingMinutes = remaining,
                    errorMessage = null
                )
                startWatchTimer()
                return@launch
            }

            val result = repository.getVideoDetail(videoId)
            if (result.isSuccess) {
                val detail = result.getOrNull()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    video = detail,
                    isFavorite = isFav,
                    isLimitExceeded = false,
                    remainingMinutes = remaining,
                    errorMessage = null
                )
                startWatchTimer()
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to load video"
                )
            }
        }
    }

    private fun startWatchTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(5000) // tick every 5 seconds
                repository.getPreferences().addUsedWatchTime(5)
                val remaining = repository.getPreferences().getRemainingMinutes()
                val isExceeded = repository.getPreferences().isDailyLimitExceeded()

                _uiState.value = _uiState.value.copy(
                    remainingMinutes = remaining,
                    isLimitExceeded = isExceeded
                )

                if (isExceeded) {
                    break
                }
            }
        }
    }

    fun toggleFavorite() {
        val newFav = repository.toggleFavorite(videoId)
        _uiState.value = _uiState.value.copy(isFavorite = newFav)
    }

    fun getKidPlaylists(onResult: (List<KidPlaylist>) -> Unit) {
        if (repository.getPreferences().selectedAgeFilter == "TODDLER") {
            onResult(emptyList())
            return
        }
        viewModelScope.launch {
            val res = repository.getKidPlaylists()
            onResult(res.getOrDefault(emptyList()))
        }
    }

    fun addVideoToPlaylist(playlistId: String, onComplete: (Boolean) -> Unit) {
        if (repository.getPreferences().selectedAgeFilter == "TODDLER") {
            onComplete(false)
            return
        }
        val video = _uiState.value.video ?: return
        viewModelScope.launch {
            val req = AddKidPlaylistItemRequest(
                key = "yt_${(video.youtubeVideoId ?: "").ifBlank { video.id }}",
                youtubeVideoId = (video.youtubeVideoId ?: "").ifBlank { video.id },
                videoId = video.id,
                title = video.title,
                channelTitle = video.channelTitle,
                thumbnailUrl = video.thumbnailUrl,
                sourceType = "YOUTUBE",
                sourceUrl = video.sourceUrl
            )
            val res = repository.addKidPlaylistItem(playlistId, req)
            onComplete(res.isSuccess)
        }
    }

    fun createPlaylistAndAddVideo(title: String, onComplete: (Boolean) -> Unit) {
        if (repository.getPreferences().selectedAgeFilter == "TODDLER") {
            onComplete(false)
            return
        }
        val video = _uiState.value.video ?: return
        viewModelScope.launch {
            val createRes = repository.createKidPlaylist(title)
            val playlist = createRes.getOrNull()
            if (playlist != null) {
                val req = AddKidPlaylistItemRequest(
                    key = "yt_${(video.youtubeVideoId ?: "").ifBlank { video.id }}",
                    youtubeVideoId = (video.youtubeVideoId ?: "").ifBlank { video.id },
                    videoId = video.id,
                    title = video.title,
                    channelTitle = video.channelTitle,
                    thumbnailUrl = video.thumbnailUrl,
                    sourceType = "YOUTUBE",
                    sourceUrl = video.sourceUrl
                )
                val addRes = repository.addKidPlaylistItem(playlist.id, req)
                onComplete(addRes.isSuccess)
            } else {
                onComplete(false)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
