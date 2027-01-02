package vn.vaohang.ui

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import org.junit.Rule
import org.junit.Test
import vn.vaohang.CaveRef
import vn.vaohang.CaveView
import vn.vaohang.Choice
import vn.vaohang.GroupDto
import vn.vaohang.Lights
import vn.vaohang.MatchDto
import vn.vaohang.Member
import vn.vaohang.PatDto
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

// Giờ cố định cho mọi ảnh chụp: chạy lúc nào cũng ra cùng một ảnh.
private val FIXED: ZonedDateTime = ZonedDateTime.of(2026, 12, 31, 4, 0, 0, 0, ZoneId.of("Asia/Tokyo"))

/** Ảnh chụp các màn hình với dữ liệu giả, để xem giao diện trước khi cài: ./gradlew :app:recordPaparazziDebug */
class ScreensPreviewTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar")

    private object NoActions : UiActions {
        override fun home() {}
        override fun refreshGroups() {}
        override fun refreshGroupsQuietly() {}
        override fun createGroup(name: String) {}
        override fun joinGroup(code: String) {}
        override fun approve(groupId: Long, userId: Long) {}
        override fun reject(groupId: Long, userId: Long) {}
        override fun changeNickname(nickname: String) {}
        override fun renameGroup(groupId: Long, name: String) {}
        override fun leaveGroup(groupId: Long) {}
        override fun deleteGroup(groupId: Long) {}
        override fun openCave(caveId: Long) {}
        override fun enterCave(caveId: Long) {}
        override fun refreshCaveQuietly(caveId: Long) {}
        override fun pat(caveId: Long, lineId: Long) {}
        override fun invite(caveId: Long) {}
        override fun leaveCave(caveId: Long) {}
    }

    private val me = Member(1, "Nam")
    private val crew = listOf(me, Member(2, "Tuấn"), Member(3, "Hùng"), Member(4, "Long"), Member(5, "Đức"))
    private val pats = listOf(
        PatDto("Tuấn", "Thua trận chứ không thua tình anh em. Vỗ vai cái rồi đi ngủ.", "2026-10-23T03:00:00Z"),
        PatDto("Hùng", "Ít ra đêm nay mình không phải thức một mình.", "2026-10-23T03:01:00Z"),
    )
    private val choices = listOf(
        Choice(1, "Cay thì cay, nhưng mai vẫn phải đi làm. Ngủ sớm cho đỡ cay."),
        Choice(2, "Fan MU mình lì đòn nhất hệ mặt trời rồi, đêm nay chỉ là tập thêm."),
        Choice(3, "Còn cả mùa giải phía trước, đâu phải chung kết đâu."),
    )

    private fun cave(fireOn: Boolean, meInside: Boolean = true) = CaveView(
        id = 7, groupId = 1, status = "OPEN", meInside = meInside,
        inside = if (meInside) crew else crew.drop(1),
        lights = Lights(on = fireOn, until = FIXED.toInstant().plus(if (fireOn) 23 else -5, ChronoUnit.MINUTES).toString()),
        pats = if (meInside) pats else emptyList(),
        choices = if (meInside && fireOn) choices else emptyList(),
        score = "Atlético Madrid 2-0 MU",
    )

    private fun shot(at: String = "04:00", content: @Composable () -> Unit) = paparazzi.snapshot {
        CompositionLocalProvider(LocalNowSource provides { FIXED.with(LocalTime.parse(at)) }) { VaoHangTheme(content) }
    }

    @Test fun onboarding() = shot { OnboardingScreen(busy = false) { _, _, _ -> } }

    @Test fun home() = shot {
        val groups = listOf(
            GroupDto(
                1, "Hội Tối Cổ Tokyo", "approved", isOwner = true, members = crew, cave = CaveRef(7, "OPEN"),
                inviteCode = "QXGEGT", pending = listOf(Member(6, "Phong")),
            ),
            GroupDto(2, "Hội cấp 3", "approved", isOwner = false, members = crew.take(3)),
        )
        val next = MatchDto(2, FIXED.toInstant().plus(2, ChronoUnit.DAYS).toString(), "Bournemouth", "Premier League", home = true, status = "SCHEDULED")
        HomeScreen(UiState(Screen.Home, groups = groups, nickname = "Nam", meId = 1, nextMatch = next), NoActions)
    }

    @Test fun caveFireBurning() = shot { CaveScreen(cave(fireOn = true), "Hội Tối Cổ Tokyo", 1, NoActions) }

    @Test fun caveFireOut() = shot { CaveScreen(cave(fireOn = false), "Hội Tối Cổ Tokyo", 1, NoActions) }

    @Test fun caveNotInside() = shot { CaveScreen(cave(fireOn = true, meInside = false), "Hội Tối Cổ Tokyo", 1, NoActions) }

    @Test fun caveFullCrew() = shot {
        val ten = crew + listOf(Member(6, "Phong"), Member(7, "Quân"), Member(8, "Khoa"), Member(9, "Bình"), Member(10, "Trung"))
        CaveScreen(cave(fireOn = true).copy(inside = ten, pats = emptyList()), "Hội Tối Cổ Tokyo", 1, NoActions)
    }

    @Test fun celebrate() = shot { CelebrateScreen {} }

    // Ảnh hang vuông: khung chụp đúng 1080x1080 như ảnh xuất ra.
    private val ten = crew + listOf(Member(6, "Phong"), Member(7, "Quân"), Member(8, "Khoa"), Member(9, "Bình"), Member(10, "Trung"))

    private fun square(people: List<Member>, burning: Boolean, painted: Boolean = false, at: String = "02:00") {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1080))
        shot { FittedCaveSquare(people, burning, FIXED.with(LocalTime.parse(at)).toLocalDateTime(), Modifier.fillMaxWidth(), painted = painted) }
    }

    @Test fun squareFireBurning() = square(crew, burning = true)

    @Test fun squareFireOut() = square(crew, burning = false)

    @Test fun squareFullCrew() = square(ten, burning = true)

    @Test fun squareFullCrewAsleep() = square(ten, burning = false)

    @Test fun squareSmall() = square(crew.take(2), burning = true)

    // Hội 7+ dùng ảnh Gemini vẽ sẵn cả cảnh (assets/square/).
    @Test fun squareSeven() = square(ten.take(7), burning = true)

    @Test fun squareSevenAsleep() = square(ten.take(7), burning = false)

    @Test fun squareEight() = square(ten.take(8), burning = true)

    // Hội nhỏ, kiểu ảnh vẽ sẵn (chạm ảnh để đổi).
    @Test fun squarePaintedFive() = square(crew, burning = true, painted = true)

    @Test fun squarePaintedTwoAsleep() = square(crew.take(2), burning = false, painted = true)

    @Test fun caveSquareSheet() = shot { CaveScreen(cave(fireOn = true), "Hội Tối Cổ Tokyo", 1, NoActions, showSquare = true) }

    // Lửa tắt, mỗi người một việc theo giờ.
    private fun rest(at: String, people: List<Member>, alarm: String? = null) = shot(at) {
        CaveScreen(cave(fireOn = false).copy(inside = people, pats = emptyList()), "Hội Tối Cổ Tokyo", 1, NoActions, alarmPreview = alarm)
    }

    @Test fun restMorning() = rest("07:00", crew)

    @Test fun restNoon() = rest("12:30", crew)

    @Test fun restAfternoon() = rest("15:30", crew)

    @Test fun restEvening() = rest("19:00", crew)

    @Test fun restNight() = rest("02:00", crew)

    @Test fun restOne() = rest("10:00", crew.take(1))

    @Test fun restTwo() = rest("15:30", crew.take(2))

    @Test fun restTen() = rest("15:30", ten)

    @Test fun restTenNight() = rest("02:00", ten)

    @Test fun restAlarm() = rest("02:00", ten, alarm = "Báo thức của bạn: 6:30.\nCòn kịp ngủ 4 tiếng.")

    private fun closedHome(at: String) = shot(at) {
        val groups = listOf(GroupDto(1, "Hội Tối Cổ Tokyo", "approved", isOwner = false, members = crew))
        HomeScreen(UiState(Screen.Home, groups = groups, nickname = "Nam", meId = 1), NoActions)
    }

    @Test fun homeClosedDay() = closedHome("15:30")

    @Test fun homeClosedNight() = closedHome("02:00")

    // Menu hội: đổi tên, rời, xoá. Tên dài nhất 60 ký tự, hội đủ 10 người.
    private fun manage(menuOf: Long? = null, task: Pair<Long, GroupTask>? = null) = shot("15:30") {
        val groups = listOf(
            GroupDto(
                1, "Hội Anh Em Tối Cổ Yêu MU Từ Thời Sir Alex Đến Giờ Vẫn Lì Đòn", "approved", isOwner = true, members = ten,
                inviteCode = "QXGEGT", nextOwner = ten[1],
            ),
            GroupDto(2, "Hội cấp 3", "approved", isOwner = false, members = crew.take(3)),
            GroupDto(3, "Hội công ty", "pending", isOwner = false),
        )
        HomeScreen(UiState(Screen.Home, groups = groups, nickname = "Nam", meId = 1), NoActions, menuOf, task)
    }

    @Test fun groupCards() = manage()

    @Test fun groupMenuOwner() = manage(menuOf = 1)

    @Test fun groupMenuMember() = manage(menuOf = 2)

    @Test fun groupMenuPending() = manage(menuOf = 3)

    @Test fun groupRename() = manage(task = 1L to GroupTask.RENAME)

    @Test fun groupLeaveOwner() = manage(task = 1L to GroupTask.LEAVE)

    @Test fun groupDelete() = manage(task = 1L to GroupTask.DELETE)

    private val soon = MatchDto(2, FIXED.toInstant().plus(2, ChronoUnit.DAYS).toString(), "Bournemouth", "Premier League", home = true, status = "SCHEDULED")

    @Test fun homeNewcomer() = shot { HomeScreen(UiState(Screen.Home, nickname = "Nam", meId = 1, nextMatch = soon), NoActions) }

    @Test fun homeLoading() = shot { HomeScreen(UiState(Screen.Home, nickname = "Nam", meId = 1, loaded = false, busy = true), NoActions) }

    @Test fun caveOffline() = shot { CaveScreen(cave(fireOn = true), "Hội Tối Cổ Tokyo", 1, NoActions, offline = true) }

    @Test fun homeLive() = shot("21:45") {
        val live = MatchDto(3, FIXED.toInstant().toString(), "Brighton Hove", "Premier League", home = false, status = "LIVE", muGoals = 1, oppGoals = 2)
        val groups = listOf(GroupDto(1, "Hội Tối Cổ Tokyo", "approved", isOwner = true, members = crew, inviteCode = "QXGEGT", pending = listOf(Member(6, "Phong"))))
        HomeScreen(UiState(Screen.Home, groups = groups, nickname = "Nam", meId = 1, nextMatch = live), NoActions)
    }

    private fun live(mu: Int, opp: Int) = MatchDto(3, FIXED.toInstant().toString(), "Brighton Hove", "Premier League", home = false, status = "LIVE", muGoals = mu, oppGoals = opp)

    private fun scene(at: String, match: MatchDto, people: List<Member> = crew, open: Boolean = false, add: Boolean = false) = shot(at) {
        val groups = listOf(
            GroupDto(1, "Hội Tối Cổ", "approved", isOwner = true, members = people, inviteCode = "QXGEGT", cave = if (open) CaveRef(7, "OPEN") else null),
            GroupDto(2, "Hội cấp 3", "approved", isOwner = false, members = crew.take(3)),
        )
        HomeScreen(UiState(Screen.Home, groups = groups, nickname = "Nam", meId = 1, nextMatch = match), NoActions, addOpen = add)
    }

    @Test fun sceneDay() = scene("15:30", soon)

    @Test fun sceneWinning() = scene("23:30", live(2, 1))

    @Test fun sceneLosing() = scene("23:30", live(0, 2))

    @Test fun sceneTen() = scene("23:30", live(0, 2), ten)

    @Test fun sceneOpen() = scene("23:30", soon, open = true)

    @Test fun sceneAdd() = scene("15:30", soon, add = true)

    @Test fun homeLongName() = shot { HomeScreen(UiState(Screen.Home, nickname = "Van der Nam Tối Cổ", meId = 1), NoActions) }

    @Test fun homeOffline() = shot {
        val groups = listOf(GroupDto(1, "Hội Tối Cổ Tokyo", "approved", isOwner = false, members = crew))
        HomeScreen(UiState(Screen.Home, groups = groups, nickname = "Nam", meId = 1, offline = true), NoActions)
    }

    @Test fun squareDay() = square(crew, burning = false, at = "15:30")

    @Test fun squareDayTen() = square(ten, burning = false, at = "15:30")
}
