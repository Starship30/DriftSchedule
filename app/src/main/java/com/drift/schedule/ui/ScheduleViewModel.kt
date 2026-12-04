package com.drift.schedule.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drift.schedule.data.AccountCredentials
import com.drift.schedule.data.CachedSchedule
import com.drift.schedule.data.CredentialStore
import com.drift.schedule.data.ScheduleParser
import com.drift.schedule.data.ScheduleRepository
import com.drift.schedule.data.SchoolSyncClient
import com.drift.schedule.data.SyncResult
import com.drift.schedule.widget.WidgetRefreshScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class ScheduleUiState(
    val cached: CachedSchedule,
    val selectedDate: LocalDate = LocalDate.now(),
    val credentials: AccountCredentials,
    val isSyncing: Boolean = false,
    val syncProgress: String = "",
    val snackbarMessage: String? = null
)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScheduleRepository(application)
    private val credentialStore = CredentialStore(application)
    private val syncClient = SchoolSyncClient(credentialStore, repository)

    private val _uiState = MutableStateFlow(
        ScheduleUiState(
            cached = repository.loadSchedule(),
            selectedDate = LocalDate.now(),
            credentials = credentialStore.getCredentials()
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
                        snackbarMessage = "导入成功：共 ${saved.schedule.courses.size} 门课程，已更新小组件。"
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
                repository.loadDemoSchedule()
            }
            _uiState.update {
                it.copy(
                    cached = demo,
                    snackbarMessage = "已恢复内置示例课表，小组件已同步刷新。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun saveAccountAndSync(username: String, password: String, startDate: String, onDone: () -> Unit = {}) {
        val cleanUser = username.trim()
        val cleanStart = startDate.trim()
        val existing = credentialStore.getCredentials()
        val effectivePass = if (password.isNotEmpty()) password else if (cleanUser == existing.username) existing.password else ""

        if (cleanUser.isEmpty() || effectivePass.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "请填写学号和密码。") }
            return
        }
        val mondayCheck = runCatching { ScheduleParser.parseMonday(cleanStart) }
        if (mondayCheck.isFailure) {
            _uiState.update { it.copy(snackbarMessage = "开学基准日必须是有效的星期一（YYYY-MM-DD）。") }
            return
        }

        credentialStore.saveAccount(cleanUser, password, cleanStart)
        if (repository.hasUserCache()) {
            repository.updateSemesterStartDate(cleanStart).onSuccess { updated ->
                _uiState.update { it.copy(cached = updated) }
            }
        }
        _uiState.update { it.copy(credentials = credentialStore.getCredentials()) }
        onDone()
        syncNow()
    }

    fun syncNow() {
        if (_uiState.value.isSyncing) return
        if (!credentialStore.getCredentials().isConfigured) {
            _uiState.update { it.copy(snackbarMessage = "请先在右上角「账号同步」中填写学号、密码与开学日期。") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncProgress = "正在连接教务系统…") }
            val result = syncClient.synchronize(manual = true) { stage ->
                _uiState.update { it.copy(syncProgress = stage) }
            }
            when (result) {
                is SyncResult.Success -> {
                    _uiState.update {
                        it.copy(
                            cached = result.schedule,
                            isSyncing = false,
                            syncProgress = "",
                            snackbarMessage = "同步完成：已缓存 ${result.schedule.schedule.courses.size} 组课程。"
                        )
                    }
                    WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
                }
                is SyncResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            syncProgress = "",
                            snackbarMessage = "同步未完成：${result.message}"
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
                repository.clearUserCache()
                repository.loadDemoSchedule()
            }
            _uiState.update {
                it.copy(
                    cached = demo,
                    credentials = credentialStore.getCredentials(),
                    snackbarMessage = "已清除加密凭证与本地课表缓存。"
                )
            }
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
        }
    }

    fun refreshWidgetManually() {
        viewModelScope.launch {
            WidgetRefreshScheduler.refreshNowAndScheduleNext(getApplication())
            _uiState.update { it.copy(snackbarMessage = "已触发桌面小组件离线重绘。") }
        }
    }
}
