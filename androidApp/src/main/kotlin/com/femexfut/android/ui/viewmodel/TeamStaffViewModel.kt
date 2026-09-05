package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TeamStaffRepository
import com.femexfut.domain.entities.TeamStaff
import com.femexfut.domain.entities.TeamStaffRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class TeamStaffUiState(
    val staff: List<TeamStaff> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val showCreateDialog: Boolean = false,
    val staffToEdit: TeamStaff? = null,
    val deleteTargetId: String? = null
)

class TeamStaffViewModel(
    private val teamStaffRepository: TeamStaffRepository,
    private val teamId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeamStaffUiState())
    val uiState: StateFlow<TeamStaffUiState> = _uiState.asStateFlow()

    init {
        loadStaff()
    }

    private fun loadStaff() {
        viewModelScope.launch {
            teamStaffRepository.getStaffByTeam(teamId)
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar cuerpo técnico"
                    )
                }
                .collect { staff ->
                    _uiState.value = _uiState.value.copy(
                        staff = staff, isLoading = false, error = null
                    )
                }
        }
    }

    fun createStaff(name: String, role: TeamStaffRole) {
        viewModelScope.launch {
            try {
                teamStaffRepository.createStaff(teamId = teamId, name = name, role = role)
                _uiState.value = _uiState.value.copy(showCreateDialog = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun updateStaff(name: String, role: TeamStaffRole) {
        val staff = _uiState.value.staffToEdit ?: return
        viewModelScope.launch {
            try {
                teamStaffRepository.updateStaff(
                    teamId = teamId, id = staff.id, name = name, role = role,
                    photoUrl = staff.photoUrl
                )
                _uiState.value = _uiState.value.copy(staffToEdit = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun confirmDelete() {
        val id = _uiState.value.deleteTargetId ?: return
        _uiState.value = _uiState.value.copy(deleteTargetId = null)
        viewModelScope.launch {
            try {
                teamStaffRepository.deleteStaff(teamId, id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun toggleCreateDialog() {
        _uiState.value = _uiState.value.copy(showCreateDialog = !_uiState.value.showCreateDialog)
    }

    fun showEditDialog(staff: TeamStaff) {
        _uiState.value = _uiState.value.copy(staffToEdit = staff)
    }

    fun closeEditDialog() {
        _uiState.value = _uiState.value.copy(staffToEdit = null)
    }

    fun showDeleteConfirm(id: String) {
        _uiState.value = _uiState.value.copy(deleteTargetId = id)
    }

    fun closeDeleteConfirm() {
        _uiState.value = _uiState.value.copy(deleteTargetId = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
