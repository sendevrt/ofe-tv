package com.ofetv.core.player

import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.ofetv.core.data.model.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MultiviewSlot(
    val index: Int,
    val channel: Channel,
    val player: ExoPlayer,
)

data class MultiviewUiState(
    val slots: List<MultiviewSlot> = emptyList(),
    val activeAudioSlotIndex: Int = 0,
    val maxSlots: Int = 4,
)

/**
 * Coordinates 2 to 4 simultaneous Media3 ExoPlayer instances for Multiview playback,
 * ensuring only the focused tile outputs audio.
 */
class MultiviewController(
    private val playerFactory: PlayerFactory,
) {
    private val _state = MutableStateFlow(MultiviewUiState())
    val state: StateFlow<MultiviewUiState> = _state.asStateFlow()

    fun addOrReplaceSlot(channel: Channel, targetSlotIndex: Int? = null) {
        val current = _state.value.slots.toMutableList()
        val slotIdx = targetSlotIndex ?: current.size.coerceAtMost(_state.value.maxSlots - 1)

        val existingIdx = current.indexOfFirst { it.index == slotIdx }
        if (existingIdx >= 0) {
            current[existingIdx].player.release()
            current.removeAt(existingIdx)
        } else if (current.size >= _state.value.maxSlots) {
            current.last().player.release()
            current.removeAt(current.lastIndex)
        }

        val isFocused = current.isEmpty() || slotIdx == _state.value.activeAudioSlotIndex
        val player = playerFactory.createPlayer(
            userAgent = channel.userAgent ?: PlayerFactory.DEFAULT_USER_AGENT,
            referrer = channel.referrer,
        ).apply {
            volume = if (isFocused) 1f else 0f
            setMediaItem(MediaItem.fromUri(channel.streamUrl))
            prepare()
            playWhenReady = true
        }

        current.add(MultiviewSlot(index = slotIdx, channel = channel, player = player))
        current.sortBy { it.index }

        val activeIndex = if (current.size == 1) current[0].index else _state.value.activeAudioSlotIndex
        _state.update {
            it.copy(
                slots = current,
                activeAudioSlotIndex = activeIndex,
            )
        }
        applyAudioFocus(activeIndex)
    }

    fun focusAudioSlot(slotIndex: Int) {
        _state.update { it.copy(activeAudioSlotIndex = slotIndex) }
        applyAudioFocus(slotIndex)
    }

    fun removeSlot(slotIndex: Int) {
        val current = _state.value.slots.toMutableList()
        val idx = current.indexOfFirst { it.index == slotIndex }
        if (idx >= 0) {
            current[idx].player.release()
            current.removeAt(idx)
        }
        val nextAudio = current.firstOrNull()?.index ?: 0
        _state.update {
            it.copy(
                slots = current,
                activeAudioSlotIndex = nextAudio,
            )
        }
        applyAudioFocus(nextAudio)
    }

    fun releaseAll() {
        _state.value.slots.forEach { it.player.release() }
        _state.value = MultiviewUiState()
    }

    private fun applyAudioFocus(activeSlotIndex: Int) {
        _state.value.slots.forEach { slot ->
            slot.player.volume = if (slot.index == activeSlotIndex) 1f else 0f
        }
    }
}
