package vn.vaohang.ui

import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import vn.vaohang.BuildConfig
import vn.vaohang.CaveView
import vn.vaohang.GroupDto
import vn.vaohang.MatchDto
import vn.vaohang.Member
import vn.vaohang.PresenceProbe
import vn.vaohang.R
import vn.vaohang.VaoHangApp
import vn.vaohang.core.ActivityRules
import vn.vaohang.core.Daylight
import vn.vaohang.core.LightsOut
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Thời gian lửa cháy sau mỗi trận không thắng (LIGHT_MINUTES trên máy chủ). */
private const val FIRE_MINUTES = 30

/** Tên hội dài nhất, như máy chủ. */
private const val GROUP_NAME_MAX = 60

/** Chữ của việc không quay lại được (xoá, rời). */
private val Warn = Color(0xFFFF8A7A)

@Composable
fun App(vm: AppViewModel) {
    val state by vm.state.collectAsState()
    Box(Modifier.fillMaxSize().background(CaveBlack)) {
        when (state.screen) {
            Screen.Onboarding -> OnboardingScreen(state.busy, vm::register)
            Screen.Home -> HomeScreen(state, vm)
            is Screen.Cave -> {
                val cave = state.cave
                if (cave != null) {
                    CaveScreen(cave, state.groups.firstOrNull { it.id == cave.groupId }?.name, state.meId, vm, offline = state.offline)
                } else {
                    CaveBackdrop(fireOn = false) {}
                }
            }
            Screen.Celebrate -> CelebrateScreen(vm::home)
        }
        if (state.busy) {
            LinearProgressIndicator(
                color = Ember, trackColor = Color.Transparent,
                modifier = Modifier.fillMaxWidth().statusBarsPadding().height(2.dp),
            )
        }
        state.message?.let { msg ->
            AlertDialog(
                onDismissRequest = vm::dismissMessage,
                confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK", color = Gold) } },
                text = { Text(msg, color = Ink, fontSize = 16.sp) },
                containerColor = RockLight,
            )
        }
    }
}

// ---- Khối dùng chung ----------------------------------------------------------------------

@Composable
private fun Kicker(text: String, color: Color = Gold) =
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)

@Composable
private fun Body(text: String, color: Color = Mute, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, color = color, fontSize = 15.sp, lineHeight = 21.sp, modifier = modifier, textAlign = align)

/**
 * Nút "đất nặn": có độ dày (lớp đáy sẫm), mặt trên bóng nhẹ; bấm vào thì lún xuống.
 */
@Composable
private fun ClayButton(
    text: String,
    onClick: () -> Unit,
    base: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pulse: Boolean = false,
    fontSize: TextUnit = 17.sp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val depth = 5.dp
    val sink by animateDpAsState(if (pressed && enabled) depth else 0.dp, tween(90), label = "sink")
    val breathe by rememberInfiniteTransition(label = "breathe").animateFloat(
        1f, 1.04f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s",
    )
    val face = if (enabled) base else RockLight
    Box(
        modifier
            .scale(if (pulse && enabled) breathe else 1f)
            .padding(bottom = depth)
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                val d = depth.toPx()
                val s = sink.toPx()
                drawRoundRect(Color.Black.copy(alpha = 0.35f), topLeft = Offset(0f, d + 3f), size = size, cornerRadius = r)
                drawRoundRect(lerp(face, Color.Black, 0.4f), topLeft = Offset(0f, d), size = size, cornerRadius = r)
                drawRoundRect(
                    Brush.verticalGradient(listOf(lerp(face, Color.White, 0.22f), face, lerp(face, Color.Black, 0.12f)), startY = s, endY = s + size.height),
                    topLeft = Offset(0f, s), size = size, cornerRadius = r,
                )
                // Vệt bóng mảnh trên mặt đất nặn.
                drawRoundRect(
                    Color.White.copy(alpha = 0.09f), topLeft = Offset(size.width * 0.14f, s + size.height * 0.1f),
                    size = Size(size.width * 0.72f, size.height * 0.16f), cornerRadius = CornerRadius(size.height * 0.08f),
                )
            }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (enabled) textColor else Mute, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize, maxLines = 1, modifier = Modifier.offset(y = sink),
        )
    }
}

/** Nút chính: đất nặn đỏ MU. */
@Composable
private fun FireButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, pulse: Boolean = false) =
    ClayButton(text, onClick, MuRed, Color.White, modifier, enabled, pulse)

/** Nút phụ: đất nặn nâu đá. */
@Composable
private fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Gold) =
    ClayButton(text, onClick, ClayStone, color, modifier, fontSize = 15.sp)

private val ClayStone = Color(0xFF5B4535)

@Composable
private fun caveFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Gold, unfocusedBorderColor = RockEdge,
    focusedLabelColor = Gold, unfocusedLabelColor = Mute,
    focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Gold,
)

/** Cắt cho vừa độ dài mà không chém đôi emoji ở cuối. */
private fun String.fit(max: Int): String = take(max).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }

/** Hộp nhập một dòng. [initial] là chữ đang có: phải đổi khác đi mới bấm được. */
@Composable
private fun TextDialog(
    label: String, confirm: String, code: Boolean = false, initial: String = "", max: Int = 40,
    onDismiss: () -> Unit, onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RockLight,
        title = { Text(label, color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = if (code) it.uppercase().filter(Char::isLetterOrDigit).take(6) else it.fit(max) },
                singleLine = true, colors = caveFieldColors(),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = if (code) 24.sp else 18.sp, letterSpacing = if (code) 6.sp else 0.sp,
                    fontWeight = if (code) FontWeight.Bold else FontWeight.Normal,
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = if (code) KeyboardCapitalization.Characters else KeyboardCapitalization.Sentences,
                ),
            )
        },
        confirmButton = {
            val ready = if (code) text.length == 6 else text.isNotBlank() && text.trim() != initial
            TextButton(enabled = ready, onClick = { onConfirm(text.trim()) }) {
                Text(confirm, color = if (ready) Gold else Gold.copy(alpha = 0.4f), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Thôi", color = Mute) } },
    )
}

/** Hỏi lại một lần trước việc không quay lại được. Nút xác nhận mang tên việc đó, không phải "OK". */
@Composable
private fun ConfirmDialog(title: String, consequence: String?, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RockLight,
        title = { Text(title, color = Ink, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 27.sp) },
        text = consequence?.let { { Text(it, color = Ink, fontSize = 16.sp) } },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action, color = Warn, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Thôi", color = Mute) } },
    )
}

/** Bảng trượt từ đáy màn hình; chạm nền là đóng. */
@Composable
private fun BottomSheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Rock)
                // Chặn chạm xuyên xuống lớp nền (chạm nền là đóng).
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).clip(RoundedCornerShape(50)).background(RockEdge))
            content()
        }
    }
}

// ---- Chào mừng -----------------------------------------------------------------------------

private val DemoCrew = listOf(Member(-11, "Tuấn"), Member(-12, "Hùng"), Member(-13, "Long"), Member(-14, "Đức"))

@Composable
private fun ConsentRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CaveBlack.copy(alpha = 0.6f)).clickable { onChange(!checked) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(detail, color = Mute, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MuRed, checkedThumbColor = Color.White, uncheckedTrackColor = RockLight),
        )
    }
}

/** Luật trong hang dạng biểu tượng: một hình, hai ba chữ. */
@Composable
private fun RuleBadge(icon: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(CaveBlack.copy(alpha = 0.6f)).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, fontSize = 26.sp)
        Text(text, color = Mute, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 15.sp)
    }
}

@Composable
fun OnboardingScreen(busy: Boolean, onDone: (String, Boolean, Boolean) -> Unit) {
    var nickname by remember { mutableStateOf("") }
    var measure by remember { mutableStateOf(true) }
    var daytimeWork by remember { mutableStateOf(false) }
    // Cả màn chào nằm trong hang: cảnh lửa ở trên, phần nhập tên trên nền đất tối.
    CaveBackdrop(fireOn = true, fireY = 0.31f) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
        Box(Modifier.fillMaxWidth().height(330.dp)) {
            CampScene(DemoCrew, meId = 0, burning = true, height = 290.dp, avatarScale = 0.72f, modifier = Modifier.align(Alignment.BottomCenter))
        }
        Column(
            Modifier.padding(horizontal = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "VÀO HANG", color = Ink, fontSize = 52.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = nickname, onValueChange = { nickname = it.take(40) },
                label = { Text("Biệt danh trong hang") }, placeholder = { Text("vd. Tuấn Tối Cổ", color = Mute) },
                singleLine = true, colors = caveFieldColors(), shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RuleBadge("🤝", "Chỉ anh em", Modifier.weight(1f))
                RuleBadge("🤐", "Không chat", Modifier.weight(1f))
                RuleBadge("📵", "Không chụp", Modifier.weight(1f))
                RuleBadge("🙅", "Không chê", Modifier.weight(1f))
            }
            ConsentRow("🔥 Lửa tắt là tắt máy", "Hang đếm xem anh em có đi ngủ sớm không · không ghi tên", measure) { measure = it }
            ConsentRow("💼 Ban ngày đi làm", "8:00–18:00 hang không gọi, tối mới báo", daytimeWork) { daytimeWork = it }
            FireButton(
                "🔥  Vào hang", onClick = { onDone(nickname, measure, daytimeWork) },
                enabled = nickname.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
    }
}

// ---- Hội anh em ----------------------------------------------------------------------------

private val Weekdays = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

/** Những gì màn chính cần biết về trận tới hoặc trận đang đá. */
private class MatchLook(m: MatchDto, now: ZonedDateTime) {
    private val kickoff = runCatching { Instant.parse(m.kickoff) }.getOrDefault(Instant.EPOCH)
    private val local = kickoff.atZone(now.zone)
    private val left = Duration.between(now.toInstant(), kickoff)
    private val scored = m.status == "LIVE" && m.muGoals != null && m.oppGoals != null
    val live = m.status == "LIVE" || left.isNegative
    val teams = if (m.home) "MU" to m.opponent else m.opponent to "MU"
    val between = when {
        !scored -> "–"
        m.home -> "${m.muGoals} – ${m.oppGoals}"
        else -> "${m.oppGoals} – ${m.muGoals}"
    }
    val countdown = when {
        live -> "Đang đá"
        left.toHours() < 1 -> "còn ${left.toMinutes()} phút"
        left.toHours() < 24 -> "còn ${left.toHours()} giờ"
        // Đếm theo ngày trên lịch: tối T5 nhìn trận sáng T7 là "còn 2 ngày", dù chưa đủ 48 giờ.
        else -> "còn ${ChronoUnit.DAYS.between(now.toLocalDate(), local.toLocalDate())} ngày"
    }
    val detail = "${m.competition} · ${Weekdays[local.dayOfWeek.value - 1]} ${local.dayOfMonth}/${local.monthValue} · " +
        "%02d:%02d".format(local.hour, local.minute) + if (local.hour < 6) "  🌙" else ""

    /** Cả hội đang làm gì; null là ngày thường. */
    val mood: CrewMood? = when {
        !live && left.toMinutes() > 60 -> null
        !scored || m.muGoals == m.oppGoals -> CrewMood.WAIT
        m.muGoals!! > m.oppGoals!! -> CrewMood.CHEER
        else -> CrewMood.WORRY
    }
}

/** Bảng điểm treo trên cảnh ở màn chính. */
@Composable
private fun MatchBoard(m: MatchLook) {
    val shape = RoundedCornerShape(20.dp)
    val paint = if (m.live) listOf(RedDeep, MuRed) else listOf(CaveBlack.copy(alpha = 0.62f), CaveBlack.copy(alpha = 0.62f))
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.horizontalGradient(paint)).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!m.live) {
                Kicker("TRẬN TỚI", Mute)
                Spacer(Modifier.width(10.dp))
            }
            Text(
                m.countdown, color = CaveBlack, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Gold).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable
            fun team(name: String) = Text(
                name, color = Color.White, fontSize = 20.sp, lineHeight = 24.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                // Chỉ tên đối thủ mới dài: nhường hết chỗ trống cho nó.
                modifier = if (name == "MU") Modifier else Modifier.weight(1f, fill = false),
            )
            team(m.teams.first)
            Text(
                m.between, color = if (m.live) Color.White else Gold, fontSize = if (m.live) 30.sp else 20.sp, lineHeight = 34.sp, maxLines = 1,
                fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold,
            )
            team(m.teams.second)
        }
        Text(m.detail, color = Ink.copy(alpha = 0.8f), fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

enum class GroupTask { RENAME, LEAVE, DELETE }

@Composable
private fun MenuItem(icon: String, text: String, color: Color = Ink, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, RockEdge, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, color = Ink, fontSize = 20.sp, modifier = Modifier.clearAndSetSemantics {})
        Spacer(Modifier.width(12.dp))
        Text(text, color = color, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GroupMenu(group: GroupDto, onPick: (GroupTask) -> Unit, onClose: () -> Unit) = BottomSheet(onClose) {
    Text(group.name, color = Ink, fontSize = 22.sp, lineHeight = 26.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold)
    if (group.isOwner) MenuItem("✏️", "Đổi tên") { onPick(GroupTask.RENAME) }
    if (group.status == "pending") MenuItem("✖️", "Huỷ yêu cầu") { onPick(GroupTask.LEAVE) }
    else MenuItem("🚪", "Rời hội") { onPick(GroupTask.LEAVE) }
    if (group.isOwner) MenuItem("🗑️", "Xoá hội", Warn) { onPick(GroupTask.DELETE) }
}

@Composable
private fun GroupTaskDialog(group: GroupDto, task: GroupTask, actions: UiActions, onClose: () -> Unit) {
    when (task) {
        GroupTask.RENAME -> TextDialog("Đổi tên hội", "Lưu", initial = group.name, max = GROUP_NAME_MAX, onDismiss = onClose) {
            actions.renameGroup(group.id, it); onClose()
        }
        GroupTask.LEAVE -> {
            val pending = group.status == "pending"
            ConfirmDialog(
                if (pending) "Huỷ yêu cầu vào hội \"${group.name}\"?" else "Rời hội \"${group.name}\"?",
                when {
                    !group.isOwner -> null
                    group.nextOwner != null -> "${group.nextOwner.nickname} sẽ làm chủ hội."
                    else -> "Hội sẽ bị xoá."
                },
                if (pending) "Huỷ yêu cầu" else "Rời hội", onDismiss = onClose,
            ) { actions.leaveGroup(group.id); onClose() }
        }
        GroupTask.DELETE -> ConfirmDialog(
            "Xoá hội \"${group.name}\"?", "Hội mất với tất cả mọi người, không lấy lại được.", "Xoá hội", onDismiss = onClose,
        ) { actions.deleteGroup(group.id); onClose() }
    }
}

@Composable
private fun InviteCode(group: GroupDto, code: String, onSent: () -> Unit = {}) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CaveBlack.copy(alpha = 0.5f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Kicker("🔑 MÃ MỜI", Mute)
            Text(code, color = Gold, fontSize = 28.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
        }
        GhostButton("📤 Gửi", onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(
                Intent.EXTRA_TEXT,
                "Vào hội \"${group.name}\" trên app Vào Hang nhé – MU thua thì cả hội vào hang 🔥\nMã mời: $code\n${BuildConfig.SERVER_URL.trimEnd('/')}/#ma=$code",
            )
            context.startActivity(Intent.createChooser(send, "Gửi mã mời"))
            onSent()
        })
    }
}

/** Việc của hội đang xem, nằm dưới cảnh. [named]: nhiều hội thì tên đã sáng ở hàng nút chọn hội. */
@Composable
private fun GroupPanel(
    group: GroupDto, named: Boolean, mood: CrewMood?, actions: UiActions, menuEnabled: Boolean, onMenu: () -> Unit, onReject: (Member) -> Unit,
) {
    val cave = group.cave
    val open = cave?.status == "OPEN"
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CaveMouth(open, Modifier.size(58.dp, 48.dp), ajar = !open && mood == CrewMood.WORRY)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (named) Text(group.name, color = Ink, fontSize = 22.sp, lineHeight = 26.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold)
                if (group.status == "pending") Text("⏳ Chờ duyệt", color = Mute, fontSize = 15.sp)
                else Text("👥 ${group.members.size}" + if (open) "" else "  ·  MU thua → 🔥", color = Mute, fontSize = 15.sp)
            }
            TextButton(onClick = onMenu, enabled = menuEnabled, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) {
                Text("⋯", color = Mute, fontSize = 26.sp, modifier = Modifier.clearAndSetSemantics { contentDescription = "Tuỳ chọn hội ${group.name}" })
            }
        }
        if (open && cave != null) {
            FireButton("🔥  Vào hang", onClick = { actions.openCave(cave.id) }, pulse = true, modifier = Modifier.fillMaxWidth())
        }
        // Hội mới có một mình thì mời anh em là việc chính; đông rồi thì mã nằm trong nút ＋.
        if (group.members.size < 2) group.inviteCode?.let { InviteCode(group, it) }
        group.pending.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caveman(p.nickname, p.id, width = 36.dp, showName = false)
                Text("${p.nickname} 🙋", color = Ink, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                TextButton(onClick = { onReject(p) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(48.dp)) {
                    Text("✕", color = Mute, fontSize = 18.sp, modifier = Modifier.clearAndSetSemantics { contentDescription = "Từ chối ${p.nickname}" })
                }
                FireButton("✓ Duyệt", onClick = { actions.approve(group.id, p.id) })
            }
        }
    }
}

/** Hàng nút chọn hội: 🔥 là hang đang mở, số đỏ là số người chờ duyệt. */
@Composable
private fun GroupTabs(groups: List<GroupDto>, chosen: Long?, onPick: (Long) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { g ->
            val on = g.id == chosen
            val shape = RoundedCornerShape(50)
            Row(
                Modifier.height(48.dp).clip(shape).background(if (on) RockLight else Rock)
                    .border(1.5.dp, if (on) Gold else Color.Transparent, shape)
                    .selectable(selected = on, role = Role.Tab) { onPick(g.id) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    (if (g.cave?.status == "OPEN") "🔥 " else "") + g.name, color = if (on) Gold else Mute, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp),
                )
                if (g.pending.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${g.pending.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(shape).background(MuRed).padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundButton(sign: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(CaveBlack.copy(alpha = 0.6f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(sign, color = Ink, fontSize = 22.sp, modifier = Modifier.clearAndSetSemantics { contentDescription = label }) }
}

private val CampHeight = 330.dp
private const val CAMP_SCALE = 0.86f

/** Nửa trên màn chính. Hang đóng: cả hội ngoài bãi cỏ. Hang mở: nhìn vào trong hang, lửa đang cháy. */
@Composable
private fun HomeScene(people: List<Member>, meId: Long, open: Boolean, mood: CrewMood?, modifier: Modifier = Modifier) {
    val now = rememberNow().toLocalDateTime()
    val daylight = Daylight.at(now.toLocalTime())
    BoxWithConstraints(modifier.clipToBounds()) {
        val fireY = (maxHeight - 148.dp) / maxHeight
        if (open) CaveBackdrop(fireOn = true, fireY = fireY, shadeEdges = false) {}
        else OutsideBackdrop(daylight, ajar = mood == CrewMood.WORRY, fireY = fireY, modifier = Modifier.matchParentSize())
        val floor = remember(maxWidth, maxHeight, open) { caveFloorTest(maxWidth.value, maxHeight.value, fireY, outside = !open) }
        CampScene(
            people, meId, burning = open, height = CampHeight, onFloor = floor, showFire = open, avatarScale = 0.92f,
            resting = if (open || mood != null) emptyMap() else ActivityRules.crew(people.map { it.id }, now),
            restHalfWidth = maxWidth.value / 2 - 6f, daylight = daylight, tapNames = true, mood = if (open) null else mood,
            // Gốc đống lửa của CampScene nằm ở 0,69 chiều cao khung: đặt trùng điểm giữa của ảnh nền, thu nhỏ quanh điểm đó.
            modifier = Modifier.offset(y = maxHeight * fireY - CampHeight * 0.69f)
                .graphicsLayer { scaleX = CAMP_SCALE; scaleY = CAMP_SCALE; transformOrigin = TransformOrigin(0.5f, 0.69f) },
        )
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(90.dp).background(Brush.verticalGradient(listOf(Color.Transparent, CaveBlack))))
    }
}

@Composable
private fun OfflineCard(onRetry: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(RockLight).border(1.5.dp, RockEdge, shape).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📡 Mất kết nối", color = Ink, fontSize = 18.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        GhostButton("Thử lại", onClick = onRetry)
    }
}

/** Chỗ của thẻ hội khi đang tải lần đầu. */
@Composable
private fun GhostCard() {
    val fade by rememberInfiniteTransition(label = "ghost").animateFloat(
        0.5f, 0.2f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "a",
    )
    Box(Modifier.fillMaxWidth().height(150.dp).alpha(fade).clip(RoundedCornerShape(24.dp)).background(RockLight))
}

/** [menuOf], [task], [addOpen]: mở sẵn menu, hộp hỏi của một hội hoặc nút ＋, cho ảnh chụp thử. */
@Composable
fun HomeScreen(state: UiState, actions: UiActions, menuOf: Long? = null, task: Pair<Long, GroupTask>? = null, addOpen: Boolean = false) {
    var creating by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(menuOf) }
    var asking by remember { mutableStateOf(task) }
    var rejecting by remember { mutableStateOf<Pair<Long, Member>?>(null) }
    var renaming by remember { mutableStateOf(false) }
    BackHandler(enabled = menu != null) { menu = null }
    // Tự tải lại khi app đang hiện, để thấy người xin vào, người được duyệt, hang vừa mở.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                actions.refreshGroupsQuietly()
                delay(15_000)
            }
        }
    }
    var chosen by remember { mutableStateOf<Long?>(null) }
    var adding by remember { mutableStateOf(addOpen) }
    BackHandler(enabled = adding) { adding = false }
    val newcomer = state.loaded && state.groups.isEmpty()
    // Hang đang mở thì xem hội đó trước; còn lại giữ hội đang chọn.
    val group = state.groups.firstOrNull { it.id == chosen } ?: state.groups.firstOrNull { it.cave?.status == "OPEN" } ?: state.groups.firstOrNull()
    val now = rememberNow()
    val match = state.nextMatch?.let { MatchLook(it, now) }
    val open = group?.cave?.status == "OPEN"
    val people = when {
        group != null -> group.members.ifEmpty { listOf(Member(state.meId, state.nickname ?: "Bạn")) }
        newcomer -> DemoCrew
        else -> emptyList()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(CaveBlack)) {
        val sceneHeight = maxOf(maxHeight * 0.62f, 500.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(sceneHeight)) {
                HomeScene(people, state.meId, open, match?.mood, Modifier.matchParentSize())
                Column(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Kicker("VÀO HANG")
                            Text(
                                "Chào ${state.nickname ?: "anh em"} 👋 ✏️", color = Ink, fontSize = 24.sp, lineHeight = 31.sp,
                                fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold,
                                style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 8f)),
                                modifier = Modifier.clickable(onClickLabel = "Đổi biệt danh") { renaming = true },
                            )
                        }
                        RoundButton("↻", "Tải lại", actions::refreshGroups)
                        if (!newcomer) RoundButton("＋", "Thêm hội") { adding = true }
                    }
                    match?.let { MatchBoard(it) }
                }
            }
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (state.offline) OfflineCard(actions::refreshGroups)
                if (newcomer) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FireButton("＋  Tạo hội", onClick = { creating = true }, modifier = Modifier.weight(1f))
                        GhostButton("🔑  Nhập mã", onClick = { joining = true }, modifier = Modifier.weight(1f))
                    }
                }
                if (state.groups.size > 1) GroupTabs(state.groups, group?.id) { chosen = it }
                if (group != null) {
                    GroupPanel(
                        group, named = state.groups.size == 1, mood = match?.mood, actions = actions, menuEnabled = !state.busy,
                        onMenu = { menu = group.id }, onReject = { rejecting = group.id to it },
                    )
                } else if (!state.loaded && !state.offline) GhostCard()
            }
        }
    }
    if (adding) {
        BottomSheet(onClose = { adding = false }) {
            group?.inviteCode?.let { code ->
                Text(group.name, color = Ink, fontSize = 22.sp, lineHeight = 26.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold)
                InviteCode(group, code) { adding = false }
            }
            MenuItem("＋", "Tạo hội") { adding = false; creating = true }
            MenuItem("🔑", "Nhập mã") { adding = false; joining = true }
        }
    }
    // Tìm lại theo id: hội vừa biến mất khỏi danh sách thì menu cũng tự đóng.
    state.groups.firstOrNull { it.id == menu }?.let { group ->
        GroupMenu(group, onPick = { asking = group.id to it; menu = null }, onClose = { menu = null })
    }
    asking?.let { (id, what) ->
        state.groups.firstOrNull { it.id == id }?.let { GroupTaskDialog(it, what, actions, onClose = { asking = null }) }
    }
    rejecting?.let { (groupId, who) ->
        ConfirmDialog("Từ chối ${who.nickname}?", null, "Từ chối", onDismiss = { rejecting = null }) {
            actions.reject(groupId, who.id); rejecting = null
        }
    }
    if (renaming) TextDialog("Biệt danh trong hang", "Lưu", initial = state.nickname.orEmpty(), onDismiss = { renaming = false }) {
        actions.changeNickname(it); renaming = false
    }
    if (creating) TextDialog("Đặt tên hội", "Tạo hội", max = GROUP_NAME_MAX, onDismiss = { creating = false }) { actions.createGroup(it); creating = false }
    if (joining) TextDialog("Mã mời (6 ký tự)", "Xin vào", code = true, onDismiss = { joining = false }) {
        actions.joinGroup(it); joining = false
    }
}

// ---- Trong hang ----------------------------------------------------------------------------

@Composable
private fun ScoreBoard(score: String) {
    Text(
        score, color = Color.White, fontSize = 20.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(RedDeep, MuRed)))
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

/** "Lửa còn cháy 23:14" + thanh lửa cạn dần. Hết giờ thì báo để tải lại màn hang. */
@Composable
private fun FireTimer(until: String?, onExpired: () -> Unit) {
    val end = remember(until) { until?.let { runCatching { Instant.parse(it) }.getOrNull() } } ?: return
    val source = LocalNowSource.current
    var now by remember { mutableStateOf(source().toInstant()) }
    LaunchedEffect(end) {
        while (now.isBefore(end)) {
            delay(1000)
            now = source().toInstant()
        }
        onExpired()
    }
    val left = Duration.between(now, end).let { if (it.isNegative) Duration.ZERO else it }
    val fraction = (left.seconds / (FIRE_MINUTES * 60f)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔥", fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text("%d:%02d".format(left.toMinutes(), left.seconds % 60), color = Ember, fontSize = 22.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold)
        }
        LinearProgressIndicator(
            progress = { fraction }, color = Ember, trackColor = RockLight,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun PatBubble(from: String, fromId: Long?, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Caveman(from, fromId ?: from.hashCode().toLong(), width = 34.dp, showName = false)
        Column(
            Modifier.clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                .background(RockLight).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(from, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("“$text”", color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun PatChoice(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Rock.copy(alpha = 0.9f))
            .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🍺", fontSize = 20.sp)
        Spacer(Modifier.width(12.dp))
        Text(text, color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
    }
}

/** Lửa tắt: chỉ hiện giờ báo thức nếu có, không cần thêm chữ. [preview]: câu có sẵn cho ảnh chụp thử. */
@Composable
private fun FireOutPanel(preview: String?) {
    val context = LocalContext.current
    val now = rememberNow()
    val alarm = preview ?: remember(now) {
        val app = context.applicationContext as? VaoHangApp
        app?.let { LightsOut.text(now.toInstant(), PresenceProbe(context, it.prefs).nextAlarm(), now.zone) }
    }
    alarm ?: return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Rock.copy(alpha = 0.85f)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⏰", fontSize = 30.sp)
        Spacer(Modifier.width(14.dp))
        Body(alarm, Gold)
    }
}

/** Độ cao (tỉ lệ màn hình) của đống lửa trên nền hang. */
private const val FIRE_Y = 0.6f
private val SceneHeight = 330.dp

/** Câu "Zô" gần nhất của mỗi người (tối đa 3 người), để hiện thành bong bóng trên đầu họ. */
private fun recentSayings(cave: CaveView): Map<Long, String> {
    val idByName = cave.inside.associate { it.nickname to it.id }
    val latest = LinkedHashMap<Long, String>()
    cave.pats.asReversed().forEach { p ->
        val id = p.fromId ?: idByName[p.from] ?: return@forEach
        if (cave.inside.none { it.id == id }) return@forEach
        if (id !in latest && latest.size < 3) latest[id] = p.text
    }
    return latest
}

@Composable
private fun ChoiceSheet(cave: CaveView, onPick: (Long) -> Unit, onClose: () -> Unit) = BottomSheet(onClose) {
    cave.choices.forEach { c -> PatChoice(c.text) { onPick(c.id) } }
    if (cave.pats.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        cave.pats.asReversed().forEach { PatBubble(it.from, it.fromId, it.text) }
    }
}

/** Xem trước ảnh hang vuông (không tên, không chữ) rồi lưu hoặc gửi sang app khác. */
@Composable
private fun SquareSheet(people: List<Member>, burning: Boolean, now: LocalDateTime, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    // Giữ giờ lúc mở bảng: ảnh lưu ra đúng là ảnh đang nhìn.
    val openedAt = remember { now }
    var saved by remember { mutableStateOf(false) }
    val canSwitch = remember(people.size, burning) { canSwitchSquare(context, people.size, burning) }
    // Hội nhỏ có ảnh vẽ sẵn: mỗi lần mở chọn ngẫu nhiên ảnh vẽ sẵn hoặc cảnh nhân vật thật.
    val painted = remember { Random.nextBoolean() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)).clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp)
                // Chặn chạm xuyên xuống lớp nền (chạm nền là đóng).
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FittedCaveSquare(
                people, burning, openedAt, layer = layer, painted = canSwitch && painted,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canSaveSquare) {
                    GhostButton(
                        if (saved) "✓  Đã lưu" else "⬇  Lưu vào máy",
                        onClick = { scope.launch { saved = runCatching { saveSquare(context, squareBitmap(layer)) }.getOrDefault(false) } },
                        modifier = Modifier.weight(1f),
                    )
                }
                FireButton(
                    "📤  Chia sẻ",
                    onClick = { scope.launch { runCatching { shareSquare(context, squareBitmap(layer)) } } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun CaveScreen(
    cave: CaveView, groupName: String?, meId: Long, actions: UiActions, showSquare: Boolean = false, alarmPreview: String? = null,
    offline: Boolean = false,
) {
    val context = LocalContext.current
    // Không chụp màn hình, không chuyển tiếp ra ngoài.
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    var choosing by remember { mutableStateOf(false) }
    var squaring by remember { mutableStateOf(showSquare) }
    BackHandler {
        when {
            squaring -> squaring = false
            choosing -> choosing = false
            else -> actions.home()
        }
    }
    // Tải lại đều đặn để thấy anh em mới vào và câu vỗ vai mới.
    LaunchedEffect(cave.id) {
        while (true) {
            delay(15_000)
            actions.refreshCaveQuietly(cave.id)
        }
    }
    val open = cave.status == "OPEN"
    val burning = open && cave.lights.on
    val now = rememberNow().toLocalDateTime()
    val daylight = Daylight.at(now.toLocalTime())
    CaveBackdrop(fireOn = burning, fireY = FIRE_Y, daylight = daylight) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Sân khấu: đống lửa đặt đúng vệt sáng trên nền hang, cả hội ngồi quanh.
            val fireBase = maxHeight * FIRE_Y
            val floor = remember(maxWidth, maxHeight) { caveFloorTest(maxWidth.value, maxHeight.value, FIRE_Y) }
            CampScene(
                cave.inside, meId, burning, said = if (burning) recentSayings(cave) else emptyMap(),
                height = SceneHeight, onFloor = floor, tapNames = true,
                resting = if (burning) emptyMap() else ActivityRules.crew(cave.inside.map { it.id }, now),
                restHalfWidth = maxWidth.value / 2 - 6f, daylight = daylight,
                modifier = Modifier.align(Alignment.TopCenter)
                    .offset(y = fireBase - SceneHeight / 2 - SceneHeight * 0.19f),
            )
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = actions::home, modifier = Modifier.weight(1f)) {
                        Text("‹  ${groupName ?: "Hội anh em"}", color = Ink.copy(alpha = 0.8f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                    }
                    if (open && cave.meInside) {
                        TextButton(onClick = { squaring = true }) { Text("📸  Ảnh hang", color = Gold, fontSize = 15.sp) }
                    }
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    cave.score?.let { ScoreBoard(it) }
                }
                if (burning) FireTimer(cave.lights.until, onExpired = { actions.refreshCaveQuietly(cave.id) })
                if (offline) {
                    Text(
                        "📡 Mất kết nối", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50))
                            .background(CaveBlack.copy(alpha = 0.85f)).padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    !open -> {}
                    !cave.meInside ->
                        FireButton("🔥  Vào hang", onClick = { actions.enterCave(cave.id) }, pulse = true, modifier = Modifier.fillMaxWidth())
                    burning -> {
                        FireButton("🍺  Zô!", onClick = { choosing = true }, pulse = cave.pats.isEmpty(), modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GhostButton("📣  Rủ anh em", onClick = { actions.invite(cave.id) }, modifier = Modifier.weight(1f))
                            GhostButton("🚪  Ra ngoài thôi!", onClick = { actions.leaveCave(cave.id) }, color = Mute, modifier = Modifier.weight(1f))
                        }
                    }
                    else -> {
                        FireOutPanel(alarmPreview)
                        GhostButton("🚪  Ra ngoài thôi!", onClick = { actions.leaveCave(cave.id) }, color = Mute, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (choosing && burning) {
                ChoiceSheet(cave, onPick = { id -> actions.pat(cave.id, id); choosing = false }, onClose = { choosing = false })
            }
            if (squaring) SquareSheet(cave.inside, burning, now, onClose = { squaring = false })
        }
    }
}

// ---- Ra khỏi hang --------------------------------------------------------------------------

@Composable
fun CelebrateScreen(onDone: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(
        if (shown) 1f else 0.6f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow), label = "pop",
    )
    val t by rememberInfiniteTransition(label = "jump").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "t",
    )
    // Lối ra hang ngập nắng; cả hội nhảy mừng ở cửa hang.
    Box(Modifier.fillMaxSize().background(CaveBlack)) {
        Image(
            painterResource(R.drawable.cave_exit), contentDescription = null, contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent, Color.Black.copy(alpha = 0.6f))),
            ),
        )
        Confetti(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row {
                listOf(-21L, -22L, -23L, -24L).forEachIndexed { i, seed ->
                    val jump = abs(sin((t + i * 0.27f) * PI)).toFloat() * 30f
                    Caveman("MU", seed, width = 72.dp, cheer = true, showName = false, modifier = Modifier.offset(y = (-jump).dp))
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "RA KHỎI HANG!", color = Color.White, fontSize = 48.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, modifier = Modifier.scale(pop),
                style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 4f), 14f)),
            )
            Spacer(Modifier.height(20.dp))
            ClayButton("🎉  Ăn mừng", onDone, Color.White, MuRed)
            Spacer(Modifier.height(24.dp))
        }
    }
}
