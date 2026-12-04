package com.evertahumanics.sefine.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.evertahumanics.sefine.core.analysis.Analysis
import com.evertahumanics.sefine.core.analysis.AnalysisEngine
import com.evertahumanics.sefine.core.data.DashboardData
import com.evertahumanics.sefine.core.data.SefineRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

sealed interface HomeState {
    data object Loading : HomeState
    data class Ready(val data: DashboardData, val analysis: Analysis) : HomeState

    /** Online-only: a failed load means an error card with a retry. */
    data class Error(val message: String) : HomeState
}

class HomeViewModel(
    private val repo: SefineRepository = SefineRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow<HomeState>(HomeState.Loading)
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private var loadedOrgId: String? = null

    /**
     * Loads the dashboard for the active org. Called every time the tab comes
     * back into view — the ViewModel outlives the composable, so this must
     * re-fetch rather than trust what is already held: a bill or transaction
     * created on another tab would otherwise leave stale numbers on show.
     *
     * When data is already on screen the refresh is silent (no skeleton flash);
     * only a cold load shows the loading state.
     */
    fun load(orgId: String?, currency: String) {
        if (orgId == null) {
            _state.value = HomeState.Error("Tidak ada organisasi aktif.")
            return
        }
        val hasData = loadedOrgId == orgId && _state.value is HomeState.Ready
        loadedOrgId = orgId
        refresh(orgId, currency, silent = hasData)
    }

    fun refresh(orgId: String, currency: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.value = HomeState.Loading
            runCatching { repo.loadDashboard(orgId, currency) }
                .onSuccess { data -> _state.value = HomeState.Ready(data, analysis(data)) }
                .onFailure { e ->
                    // A silent refresh keeps whatever is already rendered: a
                    // momentary blip should not replace a good dashboard with an
                    // error card. A cold load has nothing to keep, so it reports.
                    if (!silent) {
                        _state.value = HomeState.Error(
                            if (e is IOException) {
                                "Tidak dapat terhubung. Periksa koneksi Anda."
                            } else {
                                e.message?.takeIf { it.isNotBlank() }
                                    ?: "Gagal memuat data. Coba lagi."
                            },
                        )
                    }
                }
        }
    }

    private fun analysis(data: DashboardData): Analysis = AnalysisEngine.compute(
        now = Clock.System.todayIn(TimeZone.currentSystemDefault()),
        transactions = data.analysisInputs.transactions,
        bills = data.analysisInputs.bills,
        incomes = data.analysisInputs.incomes,
        installments = data.analysisInputs.installments,
    )
}
