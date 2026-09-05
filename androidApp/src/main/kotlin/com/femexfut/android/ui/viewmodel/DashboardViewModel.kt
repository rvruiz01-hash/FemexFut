package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.network.DashboardApi
import com.femexfut.network.DashboardOverviewDto
import com.femexfut.network.NetworkResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DashboardUiState(
    val overview: DashboardOverviewDto? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null
)

class DashboardViewModel(
    private val dashboardApi: DashboardApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        loadOverview()
    }

    private fun loadOverview() {
        viewModelScope.launch {
            when (val result = dashboardApi.getOverview()) {
                is NetworkResult.Success -> _uiState.value = _uiState.value.copy(
                    overview = result.data,
                    isLoading = false,
                    isRefreshing = false,
                    error = null
                )
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = result.message
                )
                is NetworkResult.Loading -> Unit
            }
        }
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(isRefreshing = true)
        loadOverview()
    }
}
