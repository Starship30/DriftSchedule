package com.drift.schedule.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drift.schedule.data.AccountCredentials
import com.drift.schedule.data.AppPreferences
import com.drift.schedule.data.CachedSchedule
import com.drift.schedule.data.CourseEvent
import com.drift.schedule.data.CourseNoteRepository
import com.drift.schedule.data.CourseNotesSnapshot
import com.drift.schedule.data.CredentialStore
import com.drift.schedule.data.NoteScope
import com.drift.schedule.data.ScheduleParser
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.data.SchoolSyncClient
import com.drift.schedule.data.SyncResult
import com.drift.schedule.data.WidgetBackgroundStore
import com.drift.schedule.widget.WidgetRefreshScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ScheduleUiState(
    val cached: CachedSchedule,
    val notes: CourseNotesSnapshot = CourseNotesSnapshot(),
    val selectedDate: LocalDate = LocalDate.now(),
    val credentials: AccountCredentials,
    val remoteJsonUrl: String = "",
    val liquidGlassEnabled: Boolean = true,
    val hasCustomWidgetBg: Boolean = false,
    val widgetBgDimAlpha: Float = 0.28f,
    val hasManualSemesterStartOverride: Boolean = false,
    val isOfflineMode: Boolean = false,
    val isSyncing: Boolean = false,
    val syncProgress: String = "",
    val snackbarMessage: String? = null
)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScheduleRepository(application)
    private val noteRepository = CourseNoteRepository(application)
    private val credentialStore = CredentialStore(application)
    private val appPreferences = AppPreferences(application)
    private val syncClient = SchoolSyncClient(credentialStore, repository)

    private val _uiState = MutableStateFlow(
        ScheduleUiState(
            // Immediately hydrate from local JSON cache without waiting for any network I/O
            cached = repository.loadSchedule(),
            notes = noteRepository.loadAll(),
            selectedDate = LocalDate.now(),
            credentials = credentialStore.getCredentials(),
            remoteJsonUrl = appPreferences.remoteJsonUrl,
            liquidGlassEnabled = appPreferences.liquidGlassEnabled,
            hasCustomWidgetBg = WidgetBackgroundStore.hasCustomBackground(application),
            widgetBgDimAlpha = appPreferences.widgetBgDimAlpha,
            hasManualSemesterStartOverride = repository.hasSemesterStartOverride() ||
                appPreferences.manualSemesterStartOverride != null
        )
    )
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    fun selectDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date) }
    }

    fun jumpToToday() {
        _uiState.update { it.copy(selectedDate = LocalDate.now()) }
    }

    fun shiftWeek(deltaWeeks: Long) {
        _uiState.update { it.copy(selectedDate = it.selectedDate.plusWeeks(deltaWeeks)) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        appPreferences.liquidGlassEnabled = enabled
        _uiState.update { it.copy(liquidGlassEnabled = enabled) }
        viewModelScope.launch {
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun setWidgetBackgroundUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                WidgetBackgroundStore.saveFromUri(getApplication(), uri)
            }
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        hasCustomWidgetBg = true,
                        snackbarMessage = "已设置小组件自定义背景图，全部小组件已重绘。"
                    )
                }
                WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
            }.onFailure { err ->
                val detail = err.localizedMessage ?: err.javaClass.simpleName
                Toast.makeText(
                    getApplication(),
                    "设置小组件背景图失败：$detail",
                    Toast.LENGTH_LONG
                ).show()
                _uiState.update { it.copy(snackbarMessage = "设置背景图失败：$detail") }
            }
        }
    }

    fun clearWidgetBackground() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                WidgetBackgroundStore.clearCustomBackground(getApplication())
            }
            _uiState.update {
                it.copy(
                    hasCustomWidgetBg = false,
                    snackbarMessage = "已恢复默认小组件背景，全部小组件已重绘。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun setWidgetBgDimAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(0f, 0.78f)
        appPreferences.widgetBgDimAlpha = clamped
        _uiState.update { it.copy(widgetBgDimAlpha = clamped) }
    }

    fun commitWidgetBgDimAlpha() {
        viewModelScope.launch {
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun saveCourseNote(event: CourseEvent, scope: NoteScope, text: String) {
        viewModelScope.launch {
            val updatedNotes = withContext(Dispatchers.IO) {
                noteRepository.saveNote(event, scope, text)
            }
            _uiState.update {
                it.copy(
                    notes = updatedNotes,
                    snackbarMessage = if (text.isBlank()) "已删除课程备注。" else "已保存课程备注。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun deleteCourseNote(event: CourseEvent, scope: NoteScope) {
        saveCourseNote(event, scope, "")
    }

    fun saveNoteByKey(scope: NoteScope, key: String, text: String) {
        viewModelScope.launch {
            val updatedNotes = withContext(Dispatchers.IO) {
                noteRepository.saveNoteByKey(scope, key, text)
            }
            _uiState.update {
                it.copy(
                    notes = updatedNotes,
                    snackbarMessage = if (text.isBlank()) "已删除备注。" else "已更新备注。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun saveRemoteJsonUrl(url: String, syncImmediately: Boolean = false) {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://")) {
            _uiState.update { it.copy(snackbarMessage = "远程订阅链接须以 https:// 开头。") }
            return
        }
        appPreferences.remoteJsonUrl = trimmed
        _uiState.update {
            it.copy(
                remoteJsonUrl = trimmed,
                snackbarMessage = if (syncImmediately) null else if (trimmed.isEmpty()) "已清除远程订阅链接。" else "已保存远程订阅链接。"
            )
        }
        if (syncImmediately && trimmed.isNotEmpty()) {
            syncFromRemoteUrl(trimmed)
        }
    }

    fun syncFromRemoteUrl(url: String = appPreferences.remoteJsonUrl) {
        if (_uiState.value.isSyncing) return
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "请先填写远程 JSON 订阅链接。") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncProgress = "正在拉取远程课表…") }
            val result = syncClient.fetchRemoteJson(trimmed)
            when (result) {
                is SyncResult.Success -> {
                    appPreferences.lastAutoSyncMillis = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            cached = result.schedule,
                            hasManualSemesterStartOverride = repository.hasSemesterStartOverride(),
                            isOfflineMode = false,
                            isSyncing = false,
                            syncProgress = "",
                            snackbarMessage = result.note ?: "远程订阅同步成功。"
                        )
                    }
                    WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
                }
                is SyncResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isOfflineMode = result.code in NETWORK_FAILURE_CODES,
                            isSyncing = false,
                            syncProgress = "",
                            snackbarMessage = "远程同步失败：${result.message}"
                        )
                    }
                }
            }
        }
    }

    fun setManualSemesterStartOverride(dateInput: String) {
        val trimmed = dateInput.trim()
        val alignedDate = runCatching { ScheduleParser.parseAndAlignMonday(trimmed) }
            .getOrElse {
                _uiState.update { it.copy(snackbarMessage = "日期格式无效，请输入有效的 YYYY-MM-DD。") }
                return
            }
        val alignedStr = alignedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                appPreferences.manualSemesterStartOverride = alignedStr
                credentialStore.semesterStartDate = alignedStr
                repository.updateSemesterStartDate(alignedStr)
            }
            updated.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        cached = saved,
                        credentials = credentialStore.getCredentials(),
                        hasManualSemesterStartOverride = true,
                        snackbarMessage = "已手动覆写首周周一为 $alignedStr。"
                    )
                }
                WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = "保存失败：${err.message}") }
            }
        }
    }

    fun clearManualSemesterStartOverride() {
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                appPreferences.manualSemesterStartOverride = null
                credentialStore.semesterStartDate = ""
                if (repository.hasUserCache()) {
                    repository.clearSemesterStartOverride()
                } else {
                    Result.success(repository.loadSchedule())
                }
            }
            restored.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        cached = saved,
                        credentials = credentialStore.getCredentials(),
                        hasManualSemesterStartOverride = false,
                        snackbarMessage = "已恢复自动识别首周周一（当前：${saved.schedule.semesterStart}）。"
                    )
                }
                WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = "恢复自动识别失败：${err.message}") }
            }
        }
    }

    fun importJsonText(jsonText: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val trimmed = jsonText.trim()
            if (trimmed.isEmpty()) {
                _uiState.update { it.copy(snackbarMessage = "JSON 内容为空，请先粘贴有效课表数据。") }
                return@launch
            }
            val result = withContext(Dispatchers.IO) { repository.saveJson(trimmed) }
            result.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        cached = saved,
                        hasManualSemesterStartOverride = repository.hasSemesterStartOverride(),
                        snackbarMessage = "导入成功：共 ${saved.schedule.courses.size} 组课程，已刷新全部小组件。"
                    )
                }
                WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
                onSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(snackbarMessage = "导入失败：${err.message ?: "JSON 格式不符合课表规范"}")
                }
            }
        }
    }

    fun importJsonUri(uri: Uri, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val textResult = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: throw IllegalStateException("无法打开所选文件")
                }
            }
            textResult.onSuccess { content ->
                importJsonText(content, onSuccess)
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = "读取文件失败：${err.message}") }
            }
        }
    }

    fun resetToDemoData() {
        viewModelScope.launch {
            val demo = withContext(Dispatchers.IO) {
                repository.clearUserCache()
                appPreferences.manualSemesterStartOverride = null
                repository.loadDemoSchedule()
            }
            _uiState.update {
                it.copy(
                    cached = demo,
                    hasManualSemesterStartOverride = false,
                    snackbarMessage = "已恢复内置示例课表，小组件已同步刷新。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun saveAccountAndSync(username: String, password: String) {
        val cleanUser = username.trim()
        val existing = credentialStore.getCredentials()
        val effectivePass = if (password.isNotEmpty()) password else if (cleanUser == existing.username) existing.password else ""

        if (cleanUser.isEmpty() || effectivePass.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "请填写学号和密码。") }
            return
        }

        credentialStore.saveAccount(cleanUser, password, appPreferences.manualSemesterStartOverride.orEmpty())
        _uiState.update { it.copy(credentials = credentialStore.getCredentials()) }
        syncNow()
    }

    /**
     * Silent foreground startup sync (>20 min cooldown):
     * - Never blocks local cache UI.
     * - On external network failure, silently switches status indicator to "离线模式" with NO popup/snackbar.
     * - Automatically falls back to remoteJsonUrl if configured.
     */
    fun triggerSilentStartupSyncIfNeeded() {
        if (_uiState.value.isSyncing) return
        val hasCampus = credentialStore.getCredentials().isConfigured && !credentialStore.authBlocked
        val remoteUrl = appPreferences.remoteJsonUrl
        if (!hasCampus && remoteUrl.isBlank()) return

        val lastSync = maxOf(
            appPreferences.lastAutoSyncMillis,
            _uiState.value.cached.schedule.lastSyncTimeMillis
        )
        val elapsed = System.currentTimeMillis() - lastSync
        if (lastSync > 0L && elapsed < SILENT_SYNC_COOLDOWN_MS) return

        viewModelScope.launch {
            var result: SyncResult = if (hasCampus) {
                syncClient.synchronize(manual = false)
            } else {
                syncClient.fetchRemoteJson(remoteUrl)
            }

            if (result is SyncResult.Failure && hasCampus && remoteUrl.isNotBlank() && result.code in NETWORK_FAILURE_CODES) {
                result = syncClient.fetchRemoteJson(remoteUrl)
            }

            when (result) {
                is SyncResult.Success -> {
                    appPreferences.lastAutoSyncMillis = System.currentTimeMillis()
                    _uiState.update {
                        it.copy(
                            cached = result.schedule,
                            hasManualSemesterStartOverride = repository.hasSemesterStartOverride(),
                            isOfflineMode = false
                        )
                    }
                    WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
                }
                is SyncResult.Failure -> {
                    if (result.code in NETWORK_FAILURE_CODES) {
                        _uiState.update { it.copy(isOfflineMode = true) }
                    }
                }
            }
        }
    }

    fun syncNow() {
        if (_uiState.value.isSyncing) return
        val hasCampus = credentialStore.getCredentials().isConfigured
        val remoteUrl = appPreferences.remoteJsonUrl
        if (!hasCampus && remoteUrl.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "请先在「设置」中配置校内账号或远程 JSON 订阅链接。") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncProgress = "正在同步课表…") }
            var result: SyncResult = if (hasCampus) {
                syncClient.synchronize(manual = true) { stage ->
                    _uiState.update { it.copy(syncProgress = stage) }
                }
            } else {
                syncClient.fetchRemoteJson(remoteUrl)
            }

            if (result is SyncResult.Failure && hasCampus && remoteUrl.isNotBlank() && result.code in NETWORK_FAILURE_CODES) {
                _uiState.update { it.copy(syncProgress = "校内接口不可达，尝试远程订阅…") }
                result = syncClient.fetchRemoteJson(remoteUrl)
            }

            when (result) {
                is SyncResult.Success -> {
                    appPreferences.lastAutoSyncMillis = System.currentTimeMillis()
                    val msg = result.note
                        ?: "同步完成：已缓存 ${result.schedule.schedule.courses.size} 组课程（首周周一 ${result.schedule.schedule.semesterStart}）。"
                    _uiState.update {
                        it.copy(
                            cached = result.schedule,
                            hasManualSemesterStartOverride = repository.hasSemesterStartOverride(),
                            isOfflineMode = false,
                            isSyncing = false,
                            syncProgress = "",
                            snackbarMessage = msg
                        )
                    }
                    WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
                }
                is SyncResult.Failure -> {
                    val isOffline = result.code in NETWORK_FAILURE_CODES
                    _uiState.update {
                        it.copy(
                            isOfflineMode = isOffline,
                            isSyncing = false,
                            syncProgress = "",
                            snackbarMessage = if (isOffline) {
                                "当前处于离线模式，已保留本地课表缓存。"
                            } else {
                                "同步未完成：${result.message}"
                            }
                        )
                    }
                }
            }
        }
    }

    fun clearCredentialsAndCache() {
        viewModelScope.launch {
            val demo = withContext(Dispatchers.IO) {
                credentialStore.clearAll()
                appPreferences.clearSyncOverride()
                repository.clearUserCache()
                repository.loadDemoSchedule()
            }
            _uiState.update {
                it.copy(
                    cached = demo,
                    credentials = credentialStore.getCredentials(),
                    hasManualSemesterStartOverride = false,
                    isOfflineMode = false,
                    snackbarMessage = "已清除加密凭证与本地课表缓存（课程备注已独立保留）。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun refreshWidgetManually() {
        viewModelScope.launch {
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
            _uiState.update { it.copy(snackbarMessage = "已触发全部桌面小组件离线重绘。") }
        }
    }

    companion object {
        private const val SILENT_SYNC_COOLDOWN_MS = 20 * 60 * 1000L
        private val NETWORK_FAILURE_CODES = setOf("offline", "timeout", "dns", "tls", "redirect", "gateway")
    }
}
