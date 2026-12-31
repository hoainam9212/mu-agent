package vn.vaohang.core

/** Khung hình (dp) của một người: rộng, cao; đứng trên điểm chân ở giữa cạnh dưới. */
data class Box(val w: Float, val h: Float)

/** Chỗ của một người, tính bằng dp từ gốc đống lửa: [x] ngang, [feetY] chân (dương là về phía người xem). */
data class RestSeat(val x: Float, val feetY: Float, val width: Float, val behindFire: Boolean)

/**
 * Xếp chỗ khi lửa tắt. Mỗi chỗ vừa cho cả ba dáng (nằm rộng nhất, đứng cao nhất),
 * nên ai đổi việc cũng ở yên chỗ cũ và không đè lên người khác.
 */
object RestLayout {
    /** Chân hàng trước không thấp hơn mức này, để không chạm nút và bảng báo thức. */
    const val MAX_FEET_Y = 115f

    /** Nửa bề ngang nền đất cần có để giữ nguyên cỡ; hẹp hơn thì thu nhỏ. */
    const val FULL_HALF_WIDTH = 184f

    // Đống than và viền đá: nửa ngang, mép trên, mép dưới (đo trên ảnh chụp, tại chỗ người ngồi trước lửa).
    const val ASH_HALF_W = 58f
    const val ASH_TOP = -23f
    const val ASH_BOTTOM = 33f

    private class Spot(val x: Float, val y: Float)

    private val small = listOf(
        Spot(-112f, 115f), Spot(112f, 115f), Spot(96f, -76f), Spot(-96f, -76f), Spot(-124f, 20f), Spot(124f, 20f),
    )
    private val large = listOf(
        Spot(-46f, 115f), Spot(46f, 115f), Spot(50f, -40f), Spot(-50f, -40f), Spot(-135f, 38f), Spot(135f, 38f),
        Spot(-138f, 115f), Spot(138f, 115f), Spot(140f, -40f), Spot(-140f, -40f),
    )
    val MAX_PEOPLE = large.size

    /** Khung chiếm chỗ của nhân vật rộng [width] theo dáng. */
    fun box(pose: Pose, width: Float): Box = when (pose) {
        Pose.LYING -> Box(width * 1.8f, width * 0.9f)
        Pose.SITTING -> Box(width * 1.0f, width * 1.3f)
        Pose.STANDING -> Box(width * 1.0f, width * 1.4f)
    }

    /** Chỗ cho [ids] theo thứ tự danh sách; [halfWidth] là nửa bề ngang nền đất dùng được. */
    fun seats(ids: List<Long>, halfWidth: Float = FULL_HALF_WIDTH): List<RestSeat> {
        val few = ids.size <= small.size
        val spots = if (few) small else large
        val s = (halfWidth / FULL_HALF_WIDTH).coerceIn(0.5f, 1f)
        // Hội một, hai người chỉ dùng hàng trước nên nhân vật to hơn được.
        val width = s * if (ids.size <= 2) 78f else if (few) 62f else 48f
        return ids.mapIndexed { i, id ->
            val spot = spots[i % spots.size]
            // Lệch nhẹ cho tự nhiên; hội đông thì gần như không còn chỗ để lệch.
            val jx = (ActivityRules.mix(id, 0, 200) % 1000 / 999f * 2 - 1) * if (ids.size <= 2) 2f else if (few) 4f else 1f
            val jy = -(ActivityRules.mix(id, 0, 201) % 1000 / 999f) * if (few) 1f else 0f
            RestSeat((spot.x + jx) * s, spot.y + jy, width, behindFire = spot.y < 0f)
        }
    }
}
