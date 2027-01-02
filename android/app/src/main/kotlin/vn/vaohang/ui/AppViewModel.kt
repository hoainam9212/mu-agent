package vn.vaohang.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.vaohang.ApiException
import vn.vaohang.CaveView
import vn.vaohang.GroupDto
import vn.vaohang.MatchDto
import vn.vaohang.VaoHangApp
import vn.vaohang.core.WorkHours
import java.time.LocalTime

sealed interface Screen {
    data object Onboarding : Screen
    data object Home : Screen
    data class Cave(val caveId: Long) : Screen
    data object Celebrate : Screen
}

/** Những việc màn hình gọi được; tách khỏi ViewModel để vẽ thử màn hình với dữ liệu giả. */
interface UiActions {
    fun home()
    fun refreshGroups()
    fun refreshGroupsQuietly()
    fun createGroup(name: String)
    fun joinGroup(code: String)
    fun approve(groupId: Long, userId: Long)
    fun reject(groupId: Long, userId: Long)
    fun changeNickname(nickname: String)
    fun renameGroup(groupId: Long, name: String)
    fun leaveGroup(groupId: Long)
    fun deleteGroup(groupId: Long)
    fun openCave(caveId: Long)
    fun enterCave(caveId: Long)
    fun refreshCaveQuietly(caveId: Long)
    fun pat(caveId: Long, lineId: Long)
    fun invite(caveId: Long)
    fun leaveCave(caveId: Long)
}

data class UiState(
    val screen: Screen,
    val groups: List<GroupDto> = emptyList(),
    val cave: CaveView? = null,
    val message: String? = null,
    val busy: Boolean = false,
    val nickname: String? = null,
    val meId: Long = 0,
    val nextMatch: MatchDto? = null,
    /** Đã tải được danh sách hội lần nào chưa (kể cả bản lưu lần trước). */
    val loaded: Boolean = true,
    val offline: Boolean = false,
)

class AppViewModel(application: Application) : AndroidViewModel(application), UiActions {
    private val app = application as VaoHangApp
    private val api = app.api
    private val prefs = app.prefs

    private val _state = MutableStateFlow(
        UiState(
            screen = if (prefs.token == null) Screen.Onboarding else Screen.Home,
            nickname = prefs.nickname,
            meId = prefs.userId,
            groups = api.savedGroups().orEmpty(),
            loaded = api.savedGroups() != null,
        ),
    )
    val state: StateFlow<UiState> = _state

    /** Đếm lần tải, để câu trả lời cũ về sau thì bỏ. Phải khai báo trước `init`. */
    private var loads = 0
    private var misses = 0

    init {
        if (prefs.token != null) refreshGroups()
    }

    private fun launchTask(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                block()
            } catch (e: ApiException) {
                if (e.gone) backHome() else _state.update { it.copy(message = e.friendly) }
            } catch (e: Exception) {
                _state.update { it.copy(message = "Không kết nối được máy chủ.") }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    /** Hội không còn (bị xoá, hoặc mình đã rời): lặng lẽ về màn chính với danh sách mới. */
    private suspend fun backHome() {
        _state.update { it.copy(screen = Screen.Home, cave = null) }
        runCatching { loadGroups() }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun register(nickname: String, measureConsent: Boolean, worksDaytime: Boolean) = launchTask {
        val created = api.createUser(nickname.trim(), prefs.fcmToken)
        prefs.token = created.token
        prefs.userId = created.userId
        prefs.nickname = nickname.trim()
        prefs.measureConsent = measureConsent
        prefs.workHours = if (worksDaytime) WorkHours(LocalTime.of(8, 0), LocalTime.of(18, 0)) else null
        app.refreshFcmToken()
        _state.update { it.copy(screen = Screen.Home, nickname = prefs.nickname, meId = prefs.userId) }
        loadGroups()
    }

    /** Không có mạng thì giữ danh sách cũ và hiện nút "Thử lại", không ném lỗi. */
    private suspend fun loadGroups() {
        val turn = ++loads
        val groups = try {
            api.groups()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ApiException && e.code == 401) throw e
            if (turn == loads) _state.update { it.copy(offline = true) }
            return
        }
        // Trận tới chỉ để hiển thị: lỗi thì bỏ qua, không chặn danh sách hội.
        val next = runCatching { api.nextMatch() }.getOrElse { _state.value.nextMatch }
        if (turn != loads) return // đã có lần tải mới hơn, đừng để hội vừa xoá hiện lại
        _state.update { it.copy(groups = groups, nextMatch = next, loaded = true, offline = false) }
    }

    override fun refreshGroups() = launchTask { loadGroups() }

    override fun refreshGroupsQuietly() {
        if (prefs.token == null || _state.value.busy) return
        viewModelScope.launch { runCatching { loadGroups() } }
    }

    override fun createGroup(name: String) = launchTask {
        api.createGroup(name)
        loadGroups()
    }

    override fun joinGroup(code: String) = launchTask {
        val pending = api.joinGroup(code)
        loadGroups()
        if (pending) _state.update { it.copy(message = "Đã gửi xin vào hội. Đợi chủ hội duyệt nhé.") }
    }

    override fun approve(groupId: Long, userId: Long) = launchTask {
        api.approve(groupId, userId)
        loadGroups()
    }

    override fun reject(groupId: Long, userId: Long) = launchTask {
        api.reject(groupId, userId)
        loadGroups()
    }

    override fun changeNickname(nickname: String) = launchTask {
        api.updateNickname(nickname)
        prefs.nickname = nickname
        _state.update { it.copy(nickname = nickname) }
        loadGroups()
    }

    override fun renameGroup(groupId: Long, name: String) = launchTask {
        api.renameGroup(groupId, name)
        loadGroups()
    }

    override fun leaveGroup(groupId: Long) = launchTask {
        api.leaveGroup(groupId)
        loadGroups()
    }

    override fun deleteGroup(groupId: Long) = launchTask {
        api.deleteGroup(groupId)
        loadGroups()
    }

    /** Mở từ thông báo: "enter" thì vào hang luôn (người dùng đã bấm Vào hang), còn lại chỉ xem. */
    fun openFromNotification(caveId: Long, screen: String, source: String) {
        prefs.touch()
        when (screen) {
            "celebrate" -> {
                _state.update { it.copy(screen = Screen.Celebrate) }
                viewModelScope.launch { api.telemetry("exit_celebration_opened") }
            }
            "enter" -> enterCaveFrom(caveId, source)
            else -> openCave(caveId)
        }
    }

    override fun openCave(caveId: Long) = launchTask {
        val cave = api.cave(caveId)
        misses = 0
        _state.update { it.copy(screen = Screen.Cave(caveId), cave = cave, offline = false) }
    }

    /** Tải lại màn hang định kỳ để thấy anh em mới vào và câu vỗ vai mới; lỗi mạng thì im lặng. */
    override fun refreshCaveQuietly(caveId: Long) {
        viewModelScope.launch {
            val cave = runCatching { api.cave(caveId) }.getOrElse { e ->
                if (_state.value.screen != Screen.Cave(caveId)) return@launch
                if (e is ApiException && e.gone) backHome()
                // Hụt một lần là chuyện thường, hai lần mới báo mất kết nối.
                else if (++misses >= 2) _state.update { it.copy(offline = true) }
                return@launch
            }
            _state.update { if (it.screen == Screen.Cave(caveId)) it.copy(cave = cave, offline = false) else it }
            misses = 0
        }
    }

    override fun enterCave(caveId: Long) = enterCaveFrom(caveId, "app")

    private fun enterCaveFrom(caveId: Long, source: String) = launchTask {
        val cave = api.enter(caveId, source)
        _state.update { it.copy(screen = Screen.Cave(caveId), cave = cave) }
    }

    override fun leaveCave(caveId: Long) = launchTask {
        api.leave(caveId)
        _state.update { it.copy(screen = Screen.Home, cave = null) }
        loadGroups()
    }

    override fun pat(caveId: Long, lineId: Long) = launchTask {
        val cave = api.pat(caveId, lineId)
        _state.update { it.copy(cave = cave) }
    }

    override fun invite(caveId: Long) = launchTask {
        val n = api.invite(caveId)
        _state.update {
            it.copy(message = if (n == 0) "Giờ chưa gọi được ai. Lát nữa rủ lại nhé." else "Đã rủ $n anh em đang thức.")
        }
    }

    override fun home() {
        _state.update { it.copy(screen = Screen.Home, cave = null) }
        refreshGroups()
    }
}
