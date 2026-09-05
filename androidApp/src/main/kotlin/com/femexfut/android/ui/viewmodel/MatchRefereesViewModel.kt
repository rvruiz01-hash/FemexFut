package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.network.ManagedUserDto
import com.femexfut.network.MatchRefereeApi
import com.femexfut.network.MatchRefereeRequestDto
import com.femexfut.network.MatchRefereeResponseDto
import com.femexfut.network.NetworkResult
import com.femexfut.network.UserApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MatchRefereesUiState(
    val matchId: String? = null,
    val referees: List<MatchRefereeResponseDto> = emptyList(),
    val availableArbitros: List<ManagedUserDto> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val justSaved: Boolean = false
)

/**
 * VM para asignar arbitros a un partido. Carga las asignaciones existentes
 * y la lista de usuarios role=ARBITRO+activos para poder elegir registrados.
 */
class MatchRefereesViewModel(
    private val matchRefereeApi: MatchRefereeApi,
    private val userApi: UserApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(MatchRefereesUiState())
    val uiState: StateFlow<MatchRefereesUiState> = _uiState.asStateFlow()

    fun load(matchId: String) {
        _uiState.value = MatchRefereesUiState(matchId = matchId, isLoading = true)
        viewModelScope.launch {
            // En paralelo conceptualmente; secuencial es suficiente y mas simple.
            val refsResult = matchRefereeApi.list(matchId)
            val usersResult = userApi.list()
            val refs = (refsResult as? NetworkResult.Success)?.data.orEmpty()
            val arbitros = (usersResult as? NetworkResult.Success)?.data
                ?.filter { it.role == "ARBITRO" && it.isActive }
                .orEmpty()
            val err = (refsResult as? NetworkResult.Error)?.message
                ?: (usersResult as? NetworkResult.Error)?.message
            _uiState.value = _uiState.value.copy(
                referees = refs,
                availableArbitros = arbitros,
                isLoading = false,
                error = err
            )
        }
    }

    fun setAll(matchId: String, referees: List<MatchRefereeRequestDto>) {
        _uiState.value = _uiState.value.copy(isSaving = true, error = null, justSaved = false)
        viewModelScope.launch {
            when (val result = matchRefereeApi.setAll(matchId, referees)) {
                is NetworkResult.Success -> _uiState.value = _uiState.value.copy(
                    referees = result.data, isSaving = false, justSaved = true
                )
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(
                    isSaving = false, error = result.message
                )
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun consumeSaved() {
        _uiState.value = _uiState.value.copy(justSaved = false)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun reset() {
        _uiState.value = MatchRefereesUiState()
    }
}
