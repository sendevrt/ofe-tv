package com.ofetv.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ofetv.core.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val isLoading: Boolean = true,
    val disclaimerAccepted: Boolean = false,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<MainUiState> = preferencesRepository.preferences
        .map { prefs ->
            MainUiState(
                isLoading = false,
                disclaimerAccepted = prefs.disclaimerAccepted,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MainUiState(isLoading = true),
        )

    fun acceptDisclaimer() {
        viewModelScope.launch {
            preferencesRepository.setDisclaimerAccepted(true)
        }
    }
}
