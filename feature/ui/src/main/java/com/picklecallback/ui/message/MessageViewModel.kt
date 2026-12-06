package com.picklecallback.ui.message

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picklecallback.domain.handoff.CallbackHandoffStrategy
import com.picklecallback.domain.port.InstalledAppProvider
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.domain.rules.SmsLengthChecker
import com.picklecallback.domain.usecase.BuildPicklePromptUseCase
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.InstalledAppInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class MessageViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val installedAppProvider: InstalledAppProvider,
    private val callbackHandoffStrategy: CallbackHandoffStrategy,
    private val buildPicklePromptUseCase: BuildPicklePromptUseCase,
    private val smsLengthChecker: SmsLengthChecker,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    private var hasSyncedInitialSettings = false

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<MessageUiState> = _uiState.asStateFlow()

    init {
        observeSettings()
        refreshInstalledApps()
    }

    private fun createInitialState(): MessageUiState {
        val smsInfo = smsLengthChecker.inspect(DefaultTemplates.DEFAULT_SMS_TEMPLATE)
        val preview = buildSamplePreview(DefaultTemplates.DEFAULT_PROMPT_TEMPLATE)
        return MessageUiState(
            smsLength = smsInfo.length,
            smsMaxSingleLength = smsInfo.maxSingleLength,
            isSmsOverLimit = smsInfo.isOverLimit,
            smsSegmentCount = smsInfo.segmentCount,
            promptPreview = preview,
        )
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update { current ->
                    val shouldSyncSms = !hasSyncedInitialSettings || !current.hasUnsavedSmsChanges
                    val shouldSyncPrompt = !hasSyncedInitialSettings || !current.hasUnsavedPromptChanges
                    hasSyncedInitialSettings = true

                    val nextSmsDraft = if (shouldSyncSms) settings.smsTemplate else current.smsDraft
                    val nextPromptDraft = if (shouldSyncPrompt) settings.promptTemplate else current.promptDraft
                    val smsInfo = smsLengthChecker.inspect(nextSmsDraft)
                    val resolvedLabel = resolveAppLabel(
                        packageName = settings.picklePackageName,
                        apps = current.installedApps,
                    )

                    current.copy(
                        smsDraft = nextSmsDraft,
                        savedSmsTemplate = settings.smsTemplate,
                        smsLength = smsInfo.length,
                        smsMaxSingleLength = smsInfo.maxSingleLength,
                        isSmsOverLimit = smsInfo.isOverLimit,
                        smsSegmentCount = smsInfo.segmentCount,
                        promptDraft = nextPromptDraft,
                        savedPromptTemplate = settings.promptTemplate,
                        promptPreview = buildSamplePreview(nextPromptDraft),
                        selectedPicklePackage = settings.picklePackageName,
                        selectedPickleAppLabel = resolvedLabel,
                    )
                }
            }
        }
    }

    fun onSmsDraftChanged(text: String) {
        val smsInfo = smsLengthChecker.inspect(text)
        _uiState.update { current ->
            current.copy(
                smsDraft = text,
                smsLength = smsInfo.length,
                smsMaxSingleLength = smsInfo.maxSingleLength,
                isSmsOverLimit = smsInfo.isOverLimit,
                smsSegmentCount = smsInfo.segmentCount,
            )
        }
    }

    fun saveSmsTemplate() {
        val draft = _uiState.value.smsDraft
        if (draft.isBlank()) {
            _uiState.update { it.copy(userMessage = "안내 문자 내용을 입력해 주세요.") }
            return
        }
        viewModelScope.launch {
            settingsRepository.setSmsTemplate(draft)
            _uiState.update {
                it.copy(
                    savedSmsTemplate = draft,
                    userMessage = "사과 문자가 저장되었습니다.",
                )
            }
        }
    }

    fun resetSmsTemplate() {
        viewModelScope.launch {
            settingsRepository.resetSmsTemplate()
            val defaultSms = DefaultTemplates.DEFAULT_SMS_TEMPLATE
            val smsInfo = smsLengthChecker.inspect(defaultSms)
            _uiState.update {
                it.copy(
                    smsDraft = defaultSms,
                    savedSmsTemplate = defaultSms,
                    smsLength = smsInfo.length,
                    smsMaxSingleLength = smsInfo.maxSingleLength,
                    isSmsOverLimit = smsInfo.isOverLimit,
                    smsSegmentCount = smsInfo.segmentCount,
                    userMessage = "기본 사과 문구로 복원되었습니다.",
                )
            }
        }
    }

    fun onPromptDraftChanged(text: String) {
        val preview = buildSamplePreview(text)
        _uiState.update { current ->
            current.copy(
                promptDraft = text,
                promptPreview = preview,
            )
        }
    }

    fun savePromptTemplate() {
        val draft = _uiState.value.promptDraft
        if (draft.isBlank()) {
            _uiState.update { it.copy(userMessage = "피클 프롬프트 내용을 입력해 주세요.") }
            return
        }
        viewModelScope.launch {
            settingsRepository.setPromptTemplate(draft)
            _uiState.update {
                it.copy(
                    savedPromptTemplate = draft,
                    userMessage = "피클 프롬프트가 저장되었습니다.",
                )
            }
        }
    }

    fun resetPromptTemplate() {
        viewModelScope.launch {
            settingsRepository.resetPromptTemplate()
            val defaultPrompt = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE
            _uiState.update {
                it.copy(
                    promptDraft = defaultPrompt,
                    savedPromptTemplate = defaultPrompt,
                    promptPreview = buildSamplePreview(defaultPrompt),
                    userMessage = "기본 피클 프롬프트로 복원되었습니다.",
                )
            }
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = try {
                installedAppProvider.getLaunchableApps()
            } catch (_: Exception) {
                emptyList()
            }
            _uiState.update { current ->
                current.copy(
                    installedApps = apps,
                    selectedPickleAppLabel = resolveAppLabel(current.selectedPicklePackage, apps),
                    isLoadingApps = false,
                )
            }
        }
    }

    fun selectPickleApp(app: InstalledAppInfo) {
        viewModelScope.launch {
            settingsRepository.setPicklePackageName(app.packageName)
            _uiState.update {
                it.copy(
                    selectedPicklePackage = app.packageName,
                    selectedPickleAppLabel = app.label,
                    userMessage = "'${app.label}' 앱이 피클 앱으로 연결되었습니다.",
                )
            }
        }
    }

    fun clearPickleApp() {
        viewModelScope.launch {
            settingsRepository.setPicklePackageName("")
            _uiState.update {
                it.copy(
                    selectedPicklePackage = "",
                    selectedPickleAppLabel = null,
                    userMessage = "피클 앱 연결이 해제되었습니다.",
                )
            }
        }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingTest = true) }
            try {
                val now = timeProvider.nowMillis()
                val template = _uiState.value.promptDraft.ifBlank {
                    DefaultTemplates.DEFAULT_PROMPT_TEMPLATE
                }
                val prompt = buildPicklePromptUseCase(
                    template = template,
                    rawOrNormalizedPhone = DefaultTemplates.SAMPLE_TEST_PHONE,
                    occurredAtMillis = now,
                )
                callbackHandoffStrategy.trigger(
                    prompt = prompt,
                    maskedNumber = SAMPLE_MASKED_TEST_PHONE,
                    occurredAtMillis = now,
                    isTest = true,
                )
                _uiState.update {
                    it.copy(
                        isSendingTest = false,
                        userMessage = "테스트 알림을 보냈습니다. 알림을 탭해 복사 및 피클 실행을 확인하세요.",
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSendingTest = false,
                        userMessage = "테스트 알림 전송에 실패했습니다. 알림 권한을 확인해 주세요.",
                    )
                }
            }
        }
    }

    fun consumeUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun buildSamplePreview(template: String): String {
        return buildPicklePromptUseCase(
            template = template,
            rawOrNormalizedPhone = DefaultTemplates.SAMPLE_TEST_PHONE,
            occurredAtMillis = timeProvider.nowMillis(),
        )
    }

    private fun resolveAppLabel(
        packageName: String,
        apps: List<InstalledAppInfo>,
    ): String? {
        if (packageName.isBlank()) return null
        return apps.firstOrNull { it.packageName == packageName }?.label
    }

    companion object {
        const val SAMPLE_MASKED_TEST_PHONE: String = "010-****-0000"
    }
}
