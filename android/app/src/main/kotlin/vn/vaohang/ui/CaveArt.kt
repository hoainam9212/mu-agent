package vn.vaohang.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import vn.vaohang.Member
import vn.vaohang.R
import vn.vaohang.core.Activity
import vn.vaohang.core.Pose
import vn.vaohang.core.RestLayout
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

// ---- Nền hang ------------------------------------------------------------------------------

// Vị trí vệt sáng trên ảnh nền (đo từ ảnh): đống lửa đặt đúng chỗ này.
private const val GLOW_X = 0.5f
private const val GLOW_Y = 0.685f
private val FloorLit = Color(0xFF221717)
private val FloorDark = Color(0xFF0E0E15)
private val FloorDay = Color(0xFF3B2A1E)

private const val CAVE_W = 1536f
private const val CAVE_H = 2752f

// Vùng nền đất ngồi/nằm được trên ảnh hang (tỉ lệ x, y theo ảnh), đo bằng lưới trên ảnh;
// ngoài vùng này là vách hang và măng đá. Đáy kéo quá 1 vì phần dưới ảnh được tô tiếp màu nền đất.
private val FLOOR = floatArrayOf(
    0.12f, 0.54f, 0.88f, 0.54f, 0.95f, 0.60f, 0.97f, 1.3f, 0.03f, 1.3f, 0.05f, 0.60f,
)

/** Điểm (x, y) theo tỉ lệ ảnh có nằm trong đa giác [p] (x0, y0, x1, y1, …) không. */
fun inFloor(x: Float, y: Float, p: FloatArray): Boolean = inPolygon(x, y, p)

private fun inPolygon(x: Float, y: Float, p: FloatArray): Boolean {
    var inside = false
    var j = p.size - 2
    for (i in p.indices step 2) {
        val (xi, yi, xj, yj) = listOf(p[i], p[i + 1], p[j], p[j + 1])
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

/**
 * Hàm kiểm tra một điểm có nằm trên nền đất của ảnh hang không. Điểm tính bằng dp, lệch so với gốc đống lửa
 * (đặt ở giữa ngang, độ cao [fireY] của khung [screenW] x [screenH]) – cùng phép kéo ảnh với [CaveBackdrop].
 */
fun caveFloorTest(screenW: Float, screenH: Float, fireY: Float, outside: Boolean = false): (Float, Float) -> Boolean {
    val s = maxOf(screenW / CAVE_W, screenH / CAVE_H)
    val dw = CAVE_W * s
    val dh = CAVE_H * s
    val dx = (screenW / 2 - GLOW_X * dw).coerceIn(screenW - dw, 0f)
    val dy = minOf(fireY * screenH - GLOW_Y * dh, 0f)
    return { ox, oy -> inPolygon((screenW / 2 + ox - dx) / dw, (fireY * screenH + oy - dy) / dh, if (outside) GRASS else FLOOR) }
}

/**
 * Nền hang đất nặn: ảnh hang sáng lửa và ảnh hang tối, chuyển dần theo lửa.
 * Ảnh được kéo sao cho vệt sáng trên nền đất nằm ở [fireY] (tỉ lệ chiều cao màn hình);
 * phần dưới còn trống tô màu nền đất cho liền.
 */
@Composable
fun CaveBackdrop(
    fireOn: Boolean, modifier: Modifier = Modifier, fireY: Float = 0.62f, shadeEdges: Boolean = true,
    // Ánh sáng ngoài cửa hang (0 đêm, 1 ngày). Lửa đang cháy thì luôn là cảnh đêm bên lửa.
    daylight: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val litImage = ImageBitmap.imageResource(R.drawable.cave_lit)
    val darkImage = ImageBitmap.imageResource(R.drawable.cave_dark)
    val flicker by rememberInfiniteTransition(label = "torch").animateFloat(
        initialValue = 0.78f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "flicker",
    )
    val lit by animateFloatAsState(if (fireOn) 1f else 0f, tween(2000), label = "lit")
    val day by animateFloatAsState(if (fireOn) 0f else daylight, tween(2000), label = "day")
    // Ảnh lớn: chỉ nạp nền ngày khi cần tới.
    val dayImage = if ((!fireOn && daylight > 0f) || day > 0.01f) ImageBitmap.imageResource(R.drawable.cave_day) else null
    Box(
        modifier.fillMaxSize().drawBehind {
            val iw = litImage.width.toFloat()
            val ih = litImage.height.toFloat()
            val s = maxOf(size.width / iw, size.height / ih)
            val dw = iw * s
            val dh = ih * s
            val dx = (size.width / 2 - GLOW_X * dw).coerceIn(size.width - dw, 0f)
            val dy = minOf(fireY * size.height - GLOW_Y * dh, 0f)
            val floor = lerp(lerp(FloorDark, FloorDay, day), FloorLit, lit)
            drawRect(floor)
            val at = IntOffset(dx.roundToInt(), dy.roundToInt())
            val sz = IntSize(dw.roundToInt(), dh.roundToInt())
            drawImage(darkImage, dstOffset = at, dstSize = sz, filterQuality = FilterQuality.Medium)
            if (dayImage != null && day > 0.01f) drawImage(dayImage, dstOffset = at, dstSize = sz, alpha = day, filterQuality = FilterQuality.Medium)
            if (lit > 0.01f) drawImage(litImage, dstOffset = at, dstSize = sz, alpha = lit, filterQuality = FilterQuality.Medium)
            val bottom = dy + dh
            if (bottom < size.height) {
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, floor), startY = bottom - 160f, endY = bottom),
                    topLeft = Offset(0f, bottom - 160f), size = Size(size.width, 161f),
                )
            }
            // Ánh lửa bập bùng hắt lên vách.
            val fire = Offset(size.width / 2, fireY * size.height)
            drawCircle(
                Brush.radialGradient(listOf(Ember.copy(alpha = 0.22f * lit * flicker), Color.Transparent), center = fire, radius = size.width * 0.9f),
                radius = size.width * 0.9f, center = fire,
            )
            // Tối hai mép trên/dưới cho chữ và nút dễ đọc.
            if (shadeEdges) drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f + 0.2f * day), Color.Transparent), endY = size.height * 0.2f))
            if (shadeEdges) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)), startY = size.height * 0.78f))
        },
        content = content,
    )
}

/** Bãi cỏ trước cửa hang: đất trống từ chân cửa hang trở xuống, hết bề ngang. */
private val GRASS = floatArrayOf(0.02f, 0.57f, 0.98f, 0.57f, 0.98f, 1.3f, 0.02f, 1.3f)

/**
 * Hang đóng: cả hội ở bãi cỏ trước cửa hang, đá chắn cửa. [ajar]: MU đang thua, đá hé, ánh lửa hắt ra.
 * Ảnh cùng khổ và cùng điểm giữa ([GLOW_X], [GLOW_Y]) với ảnh trong hang; đáy mờ dần vào nền màn hình.
 */
@Composable
fun OutsideBackdrop(daylight: Float, ajar: Boolean, fireY: Float, modifier: Modifier = Modifier) {
    val open by animateFloatAsState(if (ajar) 1f else 0f, tween(2000), label = "ajar")
    // Ảnh lớn: chỉ nạp khi cần tới.
    val night = if (daylight < 1f) ImageBitmap.imageResource(R.drawable.outside_night) else null
    val day = if (daylight > 0f) ImageBitmap.imageResource(R.drawable.outside_day) else null
    val fire = if (ajar || open > 0.01f) ImageBitmap.imageResource(R.drawable.outside_ajar) else null
    Canvas(modifier) {
        val s = maxOf(size.width / CAVE_W, size.height / CAVE_H)
        val dw = CAVE_W * s
        val dh = CAVE_H * s
        val dx = (size.width / 2 - GLOW_X * dw).coerceIn(size.width - dw, 0f)
        val dy = minOf(fireY * size.height - GLOW_Y * dh, 0f)
        val at = IntOffset(dx.roundToInt(), dy.roundToInt())
        val sz = IntSize(dw.roundToInt(), dh.roundToInt())
        clipRect {
            night?.let { drawImage(it, dstOffset = at, dstSize = sz, filterQuality = FilterQuality.Medium) }
            day?.let { drawImage(it, dstOffset = at, dstSize = sz, alpha = daylight, filterQuality = FilterQuality.Medium) }
            fire?.let { drawImage(it, dstOffset = at, dstSize = sz, alpha = open, filterQuality = FilterQuality.Medium) }
        }
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), endY = size.height * 0.2f))
    }
}

// ---- Đống lửa ------------------------------------------------------------------------------

private val Stone = Color(0xFF5E5650)
private val Smoke = Color(0xFF9A948C)

private fun DrawScope.flame(color: Color, cx: Float, base: Float, w: Float, h: Float, sway: Float) {
    val p = Path().apply {
        moveTo(cx - w / 2, base)
        cubicTo(cx - w / 2, base - h * 0.45f, cx - w * 0.15f + sway, base - h * 0.75f, cx + sway, base - h)
        cubicTo(cx + w * 0.15f + sway, base - h * 0.75f, cx + w / 2, base - h * 0.45f, cx + w / 2, base)
        close()
    }
    drawPath(p, color)
}

/** Lửa trại đất nặn: lửa nhún nhảy, hắt sáng, tàn lửa bay; tắt thì còn than và khói. */
@Composable
fun Campfire(burning: Boolean, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "fire")
    val a by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t")
    val fire by animateFloatAsState(if (burning) 1f else 0f, tween(2500), label = "fire")
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width / 2, size.height * 0.55f)
            val r = size.width * 0.8f
            drawCircle(
                Brush.radialGradient(
                    listOf(Gold.copy(alpha = 0.45f * fire * (0.8f + 0.2f * a)), Ember.copy(alpha = 0.22f * fire), Color.Transparent),
                    center = c, radius = r,
                ),
                radius = r, center = c,
            )
        }
        if (fire < 0.99f) {
            Image(painterResource(R.drawable.fire_out), null, Modifier.matchParentSize(), contentScale = ContentScale.Fit, alpha = 1f - fire)
        }
        if (fire > 0.01f) {
            Image(
                painterResource(R.drawable.fire_burning), null, contentScale = ContentScale.Fit, alpha = fire,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    // lửa nhún lên xuống quanh gốc củi
                    scaleY = 1f + 0.04f * (a - 0.5f)
                    scaleX = 1f - 0.02f * (a - 0.5f)
                    transformOrigin = TransformOrigin(0.5f, 0.8f)
                },
            )
        }
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2
            val base = h * 0.62f
            if (fire > 0.01f) {
                for (i in 0 until 6) {
                    val p = (t + i / 6f) % 1f
                    val x = cx + sin((p * 3 + i) * 2 * PI).toFloat() * w * 0.14f
                    val y = base - h * 0.25f - p * h * 0.55f
                    drawCircle(Gold.copy(alpha = (1 - p) * fire), w * 0.012f * (1 + i % 2), Offset(x, y))
                }
            }
            val smoke = 1f - fire
            if (smoke > 0.01f) {
                for (i in 0 until 4) {
                    val p = (t + i * 0.25f) % 1f
                    val x = cx + sin((p * 2 + i) * PI).toFloat() * w * 0.08f
                    drawCircle(Smoke.copy(alpha = 0.25f * (1 - p) * smoke), w * (0.05f + p * 0.12f), Offset(x, base - h * 0.1f - p * h * 0.6f))
                }
            }
        }
    }
}

// ---- Người tối cổ mặc áo MU (chibi 2D) ----------------------------------------------------------

// 6 kiểu nhân vật, mỗi kiểu 4 tư thế (ngồi, nâng cốc "Zô", ngủ nằm, nhảy mừng). Mỗi người luôn giữ một kiểu (theo id).
private val SitSprites = intArrayOf(
    R.drawable.caveman_0_sit, R.drawable.caveman_1_sit, R.drawable.caveman_2_sit,
    R.drawable.caveman_3_sit, R.drawable.caveman_4_sit, R.drawable.caveman_5_sit,
)
private val SleepSprites = intArrayOf(
    R.drawable.caveman_0_sleep, R.drawable.caveman_1_sleep, R.drawable.caveman_2_sleep,
    R.drawable.caveman_3_sleep, R.drawable.caveman_4_sleep, R.drawable.caveman_5_sleep,
)
private val CheerSprites = intArrayOf(
    R.drawable.caveman_0_cheer, R.drawable.caveman_1_cheer, R.drawable.caveman_2_cheer,
    R.drawable.caveman_3_cheer, R.drawable.caveman_4_cheer, R.drawable.caveman_5_cheer,
)

// Nâng cốc "Zô!": cốc ở phía trái người xem (lật khi ngồi bên trái vòng để nâng cốc vào giữa).
private val ToastSprites = intArrayOf(
    R.drawable.caveman_0_toast, R.drawable.caveman_1_toast, R.drawable.caveman_2_toast,
    R.drawable.caveman_3_toast, R.drawable.caveman_4_toast, R.drawable.caveman_5_toast,
)

private val BallSprites = intArrayOf(
    R.drawable.caveman_0_ball, R.drawable.caveman_1_ball, R.drawable.caveman_2_ball,
    R.drawable.caveman_3_ball, R.drawable.caveman_4_ball, R.drawable.caveman_5_ball,
)
private val EatSprites = intArrayOf(
    R.drawable.caveman_0_eat, R.drawable.caveman_1_eat, R.drawable.caveman_2_eat,
    R.drawable.caveman_3_eat, R.drawable.caveman_4_eat, R.drawable.caveman_5_eat,
)

private val StretchSprites = intArrayOf(
    R.drawable.caveman_0_stretch, R.drawable.caveman_1_stretch, R.drawable.caveman_2_stretch,
    R.drawable.caveman_3_stretch, R.drawable.caveman_4_stretch, R.drawable.caveman_5_stretch,
)
private val TabletSprites = intArrayOf(
    R.drawable.caveman_0_tablet, R.drawable.caveman_1_tablet, R.drawable.caveman_2_tablet,
    R.drawable.caveman_3_tablet, R.drawable.caveman_4_tablet, R.drawable.caveman_5_tablet,
)

/** Ảnh của từng việc lúc lửa tắt. */
private val RestArt: Map<Activity, IntArray> = mapOf(
    Activity.SLEEP to SleepSprites,
    Activity.STRETCH to StretchSprites,
    Activity.EAT to EatSprites,
    Activity.BALL to BallSprites,
    Activity.TABLET to TabletSprites,
    Activity.SIT to SitSprites,
)

fun cavemanVariant(seed: Long): Int = Math.floorMod(seed, SitSprites.size.toLong()).toInt()

/** Kích thước khung vẽ một nhân vật (không kể tên), để đặt chân đúng chỗ trên nền. */
fun cavemanBox(width: Dp, pose: Pose): Pair<Dp, Dp> =
    RestLayout.box(pose, width.value).let { (if (pose == Pose.LYING) it.w.dp else width + 16.dp) to it.h.dp }

/**
 * Một anh em trong hang: người tối cổ chibi mặc áo đỏ MU, thở nhẹ.
 * [activity] việc đang làm khi lửa tắt (null: ngồi bên lửa); [cheer] nhảy mừng; [toasting] vừa nâng cốc "Zô!" ([flip] lật quay sang phải);
 * [me] có vầng sáng vàng dưới chân.
 */
@Composable
fun Caveman(
    name: String,
    seed: Long,
    modifier: Modifier = Modifier,
    width: Dp = 64.dp,
    me: Boolean = false,
    activity: Activity? = null,
    cheer: Boolean = false,
    showName: Boolean = true,
    toasting: Boolean = false,
    flip: Boolean = false,
    /** Nhảy mừng tại chỗ (cả hội ở màn chính lúc MU đang dẫn). */
    jumping: Boolean = false,
) {
    val v = cavemanVariant(seed)
    val asleep = activity == Activity.SLEEP
    val sprite = when {
        cheer -> CheerSprites[v]
        toasting -> ToastSprites[v]
        activity != null -> RestArt.getValue(activity)[v]
        else -> SitSprites[v]
    }
    val (boxW, boxH) = cavemanBox(width, activity?.pose ?: Pose.SITTING)
    // Một nhịp chuyển động cho mỗi người, chỉ đọc ở khâu vẽ nên không dựng lại giao diện từng khung hình.
    val beat = if (jumping) 420 else when (activity) {
        Activity.SLEEP -> 2600
        Activity.BALL -> 420
        Activity.EAT -> 650
        Activity.STRETCH -> 1500
        else -> 1700
    }
    val breathe by key(beat) { rememberInfiniteTransition(label = "breathe") }.animateFloat(
        0f, 1f,
        infiniteRepeatable(
            tween(beat, easing = FastOutSlowInEasing), RepeatMode.Reverse,
            initialStartOffset = StartOffset(v * 290),
        ),
        label = "b",
    )
    Column(modifier.width(boxW), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(boxW, boxH), contentAlignment = Alignment.BottomCenter) {
            if (me) {
                // Đang ngủ thì vầng sáng dịu lại (không thành "vũng vàng" dưới người nằm).
                val glow = if (asleep) 0.35f else if (activity != null) 0.6f else 0.9f
                Canvas(Modifier.matchParentSize()) {
                    val c = Offset(size.width / 2, size.height * 0.94f)
                    scale(1f, 0.32f, pivot = c) {
                        drawCircle(
                            Brush.radialGradient(listOf(Gold.copy(alpha = glow), Gold.copy(alpha = glow * 0.35f), Color.Transparent), center = c, radius = size.width * 0.62f),
                            radius = size.width * 0.62f, center = c,
                        )
                    }
                }
            }
            Image(
                painterResource(sprite), contentDescription = name, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // "Zô!": nhún người lên theo nhịp nâng cốc.
                    if (jumping) translationY = -14.dp.toPx() * breathe
                    if (toasting) translationY = -6.dp.toPx() * breathe
                    // Tâng bóng: nhún. Ăn: gật nhẹ quanh chỗ ngồi. Vươn vai: rướn cao hơn nhịp thở.
                    if (activity == Activity.BALL) translationY = -3.dp.toPx() * breathe
                    if (activity == Activity.EAT) rotationZ = 2f * breathe
                    scaleY = 1f + (if (activity == Activity.STRETCH) 0.06f else 0.025f) * breathe
                    scaleX = (1f - 0.01f * breathe) * if (flip) -1f else 1f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            )
        }
        if (showName) {
            Text(
                if (me) "Bạn" else name, color = if (me) Gold else Ink, fontSize = 12.sp,
                fontWeight = if (me) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Cả hội ở màn chính theo trận: ngồi chờ, nhảy mừng (MU dẫn), lo (MU thua, hang sắp mở). */
enum class CrewMood { WAIT, CHEER, WORRY }

private val Dirt = Color(0xFF2A1C12)

private data class Seat(
    val member: Member, val x: Float, val feetY: Float, val centerY: Float, val width: Float, val depth: Float, val tilt: Float = 0f,
    // Ảnh gốc hơi quay sang trái người xem; flip = quay sang phải (về phía giữa vòng).
    val flip: Boolean = x < 0f,
    val toasting: Boolean = false,
    /** Việc đang làm khi lửa tắt; null là đang ngồi bên lửa. */
    val activity: Activity? = null,
) {
    val pose: Pose get() = activity?.pose ?: Pose.SITTING
}

/** Vị trí đang chuyển động của một người: nhân vật và bóng dưới chân cùng đọc từ đây nên luôn đi với nhau. */
private class Spot(val seat: Seat, val x: State<Float>, val feetY: State<Float>, val shadow: State<Float>)

/**
 * Cả hội ngồi quanh đống lửa trên nền đất hắt sáng; mỗi người đổ bóng dài ra xa lửa.
 * Lửa tắt thì mỗi người làm việc của mình theo giờ ([resting], xem [vn.vaohang.core.ActivityRules]).
 * Người phía sau lửa vẽ trước, người phía trước vẽ đè lên.
 */
@Composable
fun CampScene(
    people: List<Member>,
    meId: Long,
    burning: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 330.dp,
    said: Map<Long, String> = emptyMap(),
    onFloor: ((Float, Float) -> Boolean)? = null,
    avatarScale: Float = 1f,
    // Nền đã vẽ sẵn đống lửa và ánh lửa trên đất (ảnh nền vuông) thì không vẽ thêm.
    showFire: Boolean = true,
    resting: Map<Long, Activity> = emptyMap(),
    // Nửa bề ngang nền đất (dp) dùng được khi lửa tắt.
    restHalfWidth: Float = RestLayout.FULL_HALF_WIDTH,
    daylight: Float = 0f,
    /** Chạm vào ai thì hiện tên người đó một lúc. */
    tapNames: Boolean = false,
    /** Lửa chưa cháy mà cả hội vẫn quây lại xem trận; null là mỗi người một việc. */
    mood: CrewMood? = null,
) {
    val round = burning || mood != null
    var named by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(named) {
        if (named != null) {
            delay(2500)
            named = null
        }
    }
    val lit by animateFloatAsState(if (burning) 1f else 0f, tween(2500), label = "ground")
    val n = people.size
    // Số người chẵn thì xoay nửa bước, để không ai ngồi chắn ngay trước đống lửa.
    val start = -PI / 2 + if (n % 2 == 0 && n > 0) PI / n else 0.0
    // Đông người thì nhân vật nhỏ lại và vòng ngồi rộng ra (tối đa 10 người một hội).
    val avatar = avatarScale * when {
        n <= 5 -> 84f
        n <= 7 -> 70f
        else -> 58f
    }
    // Vòng ngồi dẹt, tâm là gốc đống lửa, để ai cũng ngồi trên nền đất (không leo lên vách hang).
    val rx = if (n <= 6) 126f else 140f
    val ry = if (n <= 6) 58f else 66f
    val fireBase = height.value * 0.19f // gốc lửa, tính từ tâm khung
    // Kéo chỗ ngồi về phía đống lửa cho tới khi cả người (chân, hai bên) nằm trên nền đất, không trên vách hang.
    fun onGround(seat: Seat): Seat {
        val test = onFloor ?: return seat
        val dyCenter = seat.centerY - seat.feetY
        var t = 1f
        while (t > 0.35f) {
            val x = seat.x * t
            val fy = fireBase + (seat.feetY - fireBase) * t
            val half = seat.width * 0.45f
            if (test(x, fy - fireBase) && test(x - half, fy - fireBase) && test(x + half, fy - fireBase)) {
                return seat.copy(x = x, feetY = fy, centerY = fy + dyCenter)
            }
            t -= 0.05f
        }
        return seat
    }
    val seats = (if (round) {
        people.mapIndexed { i, m ->
            val angle = start + 2 * PI * i / n
            val depth = sin(angle).toFloat() // -1: phía sau lửa, 1: phía trước
            val w = avatar * (0.82f + 0.18f * (depth + 1) / 2) // người phía sau nhỏ hơn
            val (_, boxH) = cavemanBox(w.dp, Pose.SITTING)
            // Người phía trước to và thân chồm lên phía lửa, người phía sau thân hướng ra xa: lùi nửa vòng trước,
            // kéo nửa vòng sau lại gần, để nhìn vào ai cũng cách đống lửa như nhau. Ai ngồi ngay sau lửa thì
            // lùi ra một chút, để ngọn lửa không che người.
            val side = kotlin.math.abs(cos(angle)).toFloat()
            val feetY = fireBase + depth * ry * if (depth > 0f) 1.5f else 0.85f + 0.25f * (1f - side)
            Seat(m, (cos(angle) * rx).toFloat(), feetY, feetY - boxH.value / 2, w, depth)
        }
    } else {
        // Lửa tắt: mỗi người một việc theo giờ thật. Chỗ đủ rộng cho mọi dáng nên đổi việc vẫn ngồi yên chỗ cũ.
        val places = RestLayout.seats(people.map { it.id }, restHalfWidth)
        people.mapIndexed { i, m ->
            val p = places[i]
            val w = avatarScale * p.width
            val activity = resting[m.id] ?: Activity.SLEEP
            val feetY = fireBase + p.feetY
            val tilt = if (activity == Activity.SLEEP) (Random(m.id).nextFloat() - 0.5f) * 5f else 0f
            Seat(m, p.x, feetY, 0f, w, if (p.behindFire) -0.5f else p.feetY / 100f, tilt = tilt, activity = activity)
        }
    }).map { if (round) onGround(it) else it }.map { if (burning && it.member.id in said) it.copy(toasting = true) else it }
    val move = tween<Float>(700, easing = FastOutSlowInEasing)
    val spots = seats.map { seat ->
        key(seat.member.id) {
            Spot(
                seat,
                x = animateFloatAsState(seat.x, move, label = "x"),
                feetY = animateFloatAsState(seat.feetY, move, label = "feetY"),
                // người nằm thì bóng dài theo người
                shadow = animateFloatAsState(seat.width * if (seat.pose == Pose.LYING) 1.7f else 1f, move, label = "shadow"),
            )
        }
    }
    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize().zIndex(-1000f)) {
            val fire = center + Offset(0f, fireBase.dp.toPx())
            // Nền đất: vùng sáng cam quanh lửa (lửa tắt thì chỉ còn đất tối).
            val ground = 1f - 0.55f * daylight * (1f - lit) // ban ngày nền đất đã sáng, chỉ còn quầng tro nhạt
            val gx = (rx + 85f).dp.toPx()
            val gy = (ry + 45f).dp.toPx()
            if (showFire) scale(1f, gy / gx, pivot = fire) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(
                            lerp(Dirt, Gold, 0.55f * lit).copy(alpha = 0.9f * ground),
                            lerp(Dirt, Ember, 0.6f * lit).copy(alpha = 0.6f * ground),
                            Color.Transparent,
                        ),
                        center = fire, radius = gx,
                    ),
                    radius = gx, center = fire,
                )
            }
            spots.forEach { spot ->
                val seat = spot.seat
                val feet = center + Offset(spot.x.value.dp.toPx(), spot.feetY.value.dp.toPx())
                val w = spot.shadow.value.dp.toPx()
                // Bóng sát chỗ ngồi/nằm: người "chạm đất", không lơ lửng. Lửa tắt vẫn còn bóng mờ.
                scale(1f, 0.26f, pivot = feet) {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color.Black.copy(alpha = 0.3f + 0.25f * lit), Color.Black.copy(alpha = 0.15f + 0.12f * lit), Color.Transparent),
                            center = feet, radius = w * 0.55f,
                        ),
                        radius = w * 0.55f, center = feet,
                    )
                }
                // Bóng đổ ra xa đống lửa (chỉ khi lửa cháy): bầu dục mềm nối liền bóng dưới chân, mờ dần ra mép, không viền sắc.
                if (lit > 0.01f) {
                    val dir = feet - fire
                    val u = dir / dir.getDistance().coerceAtLeast(1f)
                    val len = seat.width.dp.toPx() * 1.1f
                    val wid = seat.width.dp.toPx() * 0.5f
                    val c = feet + u * (len * 0.3f)
                    val angle = Math.toDegrees(kotlin.math.atan2(u.y, u.x).toDouble()).toFloat()
                    rotate(angle, pivot = c) {
                        scale(1f, wid / len, pivot = c) {
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(Color.Black.copy(alpha = 0.3f * lit), Color.Black.copy(alpha = 0.12f * lit), Color.Transparent),
                                    center = c, radius = len / 2,
                                ),
                                radius = len / 2, center = c,
                            )
                        }
                    }
                }
            }
        }
        spots.forEach { spot ->
            val seat = spot.seat
            // Không hiện tên quanh lửa: hang đông thì tên đè nhau. Bạn có vầng sáng vàng.
            key(seat.member.id) {
                val boxH = cavemanBox(seat.width.dp, seat.pose).second
                Caveman(
                    seat.member.nickname, seat.member.id, width = seat.width.dp, me = seat.member.id == meId, activity = seat.activity, showName = false,
                    toasting = seat.toasting, flip = seat.flip, cheer = mood == CrewMood.CHEER, jumping = mood == CrewMood.CHEER,
                    modifier = Modifier.offset { IntOffset(spot.x.value.dp.roundToPx(), (spot.feetY.value.dp - boxH / 2).roundToPx()) }.zIndex(seat.depth).graphicsLayer { rotationZ = seat.tilt }
                        .clickable(enabled = tapNames, interactionSource = null, indication = null) { named = seat.member.id },
                )
                if (named == seat.member.id) {
                    Text(
                        if (seat.member.id == meId) "Bạn" else seat.member.nickname, color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.offset(seat.x.coerceIn(-110f, 110f).dp, (seat.feetY - 10f).dp).zIndex(3000f).widthIn(max = 130.dp)
                            .clip(RoundedCornerShape(50)).background(CaveBlack.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
        if (showFire) Campfire(burning, Modifier.size(height * 0.4f).offset(y = height * 0.1f).zIndex(0f))
        // Câu "Zô" hiện thành bong bóng ngay trên đầu người nói.
        seats.forEach { seat ->
            val text = said[seat.member.id] ?: return@forEach
            val x = seat.x
            val bx = x.coerceIn(-100f, 100f)
            // Người ngồi phía sau lửa: bong bóng trên đầu; người phía trước: bong bóng dưới chân, để không che ai.
            val above = seat.depth < 0.3f
            val tail: @Composable () -> Unit = {
                Canvas(Modifier.offset(x = (x - bx).dp).size(14.dp, 7.dp)) {
                    val p = if (above) Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }
                    else Path().apply { moveTo(0f, size.height); lineTo(size.width, size.height); lineTo(size.width / 2, 0f); close() }
                    drawPath(p, Ink.copy(alpha = 0.95f))
                }
            }
            val headTop = seat.feetY - seat.width * 1.3f
            val by = if (above) headTop - 26f else seat.feetY + 26f
            Column(Modifier.offset(bx.dp, by.dp).zIndex(2000f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!above) tail()
                Text(
                    text, color = CaveBlack, fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, maxLines = 3,
                    modifier = Modifier.widthIn(max = 150.dp).clip(RoundedCornerShape(14.dp)).background(Ink.copy(alpha = 0.95f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
                if (above) tail()
            }
        }
    }
}

// ---- Cửa hang (thẻ hội) ----------------------------------------------------------------------

/** Cửa hang nhỏ: mở thì lửa bập bùng bên trong, đóng thì tảng đá chắn cửa; [ajar]: đá hé ra, thấy ánh lửa. */
@Composable
fun CaveMouth(open: Boolean, modifier: Modifier = Modifier, ajar: Boolean = false) {
    val a by rememberInfiniteTransition(label = "mouth").animateFloat(
        0f, 1f, infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Reverse), label = "a",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val hill = Path().apply {
            moveTo(0f, h)
            cubicTo(0f, h * 0.05f, w, h * 0.05f, w, h)
            close()
        }
        drawPath(hill, RockLight)
        drawCircle(RockEdge, w * 0.04f, Offset(w * 0.18f, h * 0.62f))
        drawCircle(RockEdge, w * 0.03f, Offset(w * 0.84f, h * 0.70f))
        drawCircle(RockEdge, w * 0.025f, Offset(w * 0.30f, h * 0.30f))
        val mouth = Path().apply {
            moveTo(w * 0.30f, h)
            lineTo(w * 0.30f, h * 0.62f)
            cubicTo(w * 0.30f, h * 0.28f, w * 0.70f, h * 0.28f, w * 0.70f, h * 0.62f)
            lineTo(w * 0.70f, h)
            close()
        }
        drawPath(mouth, CaveBlack)
        if (open || ajar) {
            drawCircle(
                Brush.radialGradient(listOf(Ember.copy(alpha = 0.55f + 0.2f * a), Color.Transparent), center = Offset(w / 2, h * 0.86f), radius = w * 0.24f),
                radius = w * 0.24f, center = Offset(w / 2, h * 0.86f),
            )
            flame(MuRed, w / 2, h * 0.97f, w * 0.16f, h * 0.36f * (0.85f + 0.15f * a), (a - 0.5f) * w * 0.02f)
            flame(Gold, w / 2, h * 0.97f, w * 0.08f, h * 0.18f * (0.8f + 0.2f * a), (0.5f - a) * w * 0.02f)
        }
        if (ajar) drawCircle(Stone, w * 0.17f, Offset(w * 0.74f, h * 0.80f))
        if (!open && !ajar) {
            drawCircle(Stone, w * 0.19f, Offset(w * 0.5f, h * 0.80f))
            drawCircle(Color.White.copy(alpha = 0.10f), w * 0.07f, Offset(w * 0.44f, h * 0.72f))
        }
    }
}

// ---- Pháo giấy ------------------------------------------------------------------------------

private data class Flake(val x: Float, val speed: Float, val w: Float, val color: Color, val phase: Float, val spin: Float)

/** Pháo giấy đỏ – vàng – trắng cho màn ra khỏi hang. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val flakes = remember {
        val palette = listOf(MuRed, Gold, Color.White, RedDeep)
        Random(42).let { rnd ->
            List(90) {
                Flake(
                    rnd.nextFloat(), 0.6f + rnd.nextFloat(), 6f + rnd.nextFloat() * 10f, palette[rnd.nextInt(palette.size)],
                    rnd.nextFloat(), 180f + rnd.nextFloat() * 360f,
                )
            }
        }
    }
    val t by rememberInfiniteTransition(label = "confetti").animateFloat(
        0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "t",
    )
    Canvas(modifier) {
        flakes.forEach { f ->
            val progress = (t * f.speed + f.phase) % 1f
            val y = progress * (size.height + 60f) - 30f
            val x = f.x * size.width + sin((progress * 4 + f.phase) * 2 * PI).toFloat() * 24f
            rotate(progress * f.spin, pivot = Offset(x, y)) {
                drawRect(f.color, topLeft = Offset(x - f.w / 2, y - f.w / 4), size = Size(f.w, f.w / 2))
            }
        }
    }
}
