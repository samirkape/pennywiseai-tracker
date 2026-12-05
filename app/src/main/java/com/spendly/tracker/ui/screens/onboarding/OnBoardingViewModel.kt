package com.spendly.tracker.ui.screens.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.spendly.tracker.data.manager.SmsScanManager
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.worker.OptimizedSmsReaderWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OnBoardingStep {
    WELCOME,
    PERMISSIONS,
    SMS_SCAN
}

data class OnBoardingUiState(
    val currentStep: OnBoardingStep = OnBoardingStep.WELCOME,
    val smsPermissionGranted: Boolean = false,
    val smsPermissionSkipped: Boolean = false,
    val isScanning: Boolean = false,
    val scanTotal: Int = 0,
    val scanProcessed: Int = 0,
    val scanParsed: Int = 0,
    val scanSaved: Int = 0,
    val scanTimeElapsed: Long = 0L,
    val scanEstimatedRemaining: Long = 0L,
    val scanCompleted: Boolean = false,
    val scanFailed: Boolean = false,
    val isCompleting: Boolean = false
)

@HiltViewModel
class OnBoardingViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val smsScanManager: SmsScanManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnBoardingUiState())
    val uiState: StateFlow<OnBoardingUiState> = _uiState.asStateFlow()
    private var scanObserver: Job? = null

    fun onSmsPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                smsPermissionGranted = granted,
                smsPermissionSkipped = !granted
            )
        }
    }

    fun skipSmsPermission() {
        _uiState.update { it.copy(smsPermissionSkipped = true) }
    }

    fun navigateToStep(step: OnBoardingStep) {
        _uiState.update { it.copy(currentStep = step) }
    }

    fun goToNextStep() {
        val nextStep = when (_uiState.value.currentStep) {
            OnBoardingStep.WELCOME -> OnBoardingStep.PERMISSIONS
            OnBoardingStep.PERMISSIONS -> OnBoardingStep.SMS_SCAN
            OnBoardingStep.SMS_SCAN -> OnBoardingStep.SMS_SCAN
        }
        _uiState.update { it.copy(currentStep = nextStep) }
    }

    fun goToPreviousStep() {
        val previousStep = when (_uiState.value.currentStep) {
            OnBoardingStep.WELCOME -> OnBoardingStep.WELCOME
            OnBoardingStep.PERMISSIONS -> OnBoardingStep.WELCOME
            OnBoardingStep.SMS_SCAN -> OnBoardingStep.PERMISSIONS
        }
        _uiState.update { it.copy(currentStep = previousStep) }
    }

    fun startSmsScan() {
        if (_uiState.value.isScanning) return
        _uiState.update {
            it.copy(isScanning = true, scanCompleted = false, scanFailed = false,
                scanTotal = 0, scanProcessed = 0, scanParsed = 0, scanSaved = 0,
                scanTimeElapsed = 0L, scanEstimatedRemaining = 0L)
        }
        val enqueued = runCatching {
            smsScanManager.scheduleIncrementalScan(replaceExisting = true) { id ->
                scanObserver?.cancel()
                scanObserver = viewModelScope.launch {
                    WorkManager.getInstance(context).getWorkInfoByIdFlow(id).filterNotNull().first { work ->
                        _uiState.update { it.withScanProgress(work) }
                        work.state.isFinished
                    }
                }
            }
        }.getOrDefault(false)
        if (!enqueued) _uiState.update { it.copy(isScanning = false, scanFailed = true) }
    }

    fun continueWithoutScan(onComplete: () -> Unit) {
        if (_uiState.value.isScanning) {
            scanObserver?.cancel()
            smsScanManager.cancelSmsScanning()
            _uiState.update { it.copy(isScanning = false) }
        }
        completeOnboarding(onComplete)
    }

    fun completeOnboarding(onComplete: () -> Unit) {
        _uiState.update { it.copy(isCompleting = true) }
        viewModelScope.launch {
            userPreferencesRepository.updateHasCompletedOnboarding(true)
            _uiState.update { it.copy(isCompleting = false) }
            onComplete()
        }
    }

}

internal fun OnBoardingUiState.withScanProgress(work: WorkInfo): OnBoardingUiState {
    val completed = work.state == WorkInfo.State.SUCCEEDED
    val data = if (completed) work.outputData else work.progress
    return copy(
        isScanning = !work.state.isFinished,
        scanCompleted = completed,
        scanFailed = work.state.isFinished && !completed,
        scanTotal = data.getInt(OptimizedSmsReaderWorker.PROGRESS_TOTAL, scanTotal),
        scanProcessed = data.getInt(OptimizedSmsReaderWorker.PROGRESS_PROCESSED, scanProcessed),
        scanParsed = data.getInt(OptimizedSmsReaderWorker.PROGRESS_PARSED, scanParsed),
        scanSaved = data.getInt(OptimizedSmsReaderWorker.PROGRESS_SAVED, scanSaved),
        scanTimeElapsed = data.getLong(OptimizedSmsReaderWorker.PROGRESS_TIME_ELAPSED, scanTimeElapsed),
        scanEstimatedRemaining = data.getLong(OptimizedSmsReaderWorker.PROGRESS_ESTIMATED_TIME_REMAINING, scanEstimatedRemaining),
    )
}
