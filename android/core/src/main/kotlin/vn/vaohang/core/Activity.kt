package vn.vaohang.core

import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.ln

/** Dáng người, quyết định khung hình chiếm chỗ trên nền hang. */
enum class Pose { LYING, SITTING, STANDING }

/** Việc nhân vật đang làm khi lửa tắt. Chỉ để trang trí theo đồng hồ, không phải trạng thái thật của ai. */
enum class Activity(val pose: Pose) {
    SLEEP(Pose.LYING),
    STRETCH(Pose.SITTING),
    EAT(Pose.SITTING),
    BALL(Pose.STANDING),
    TABLET(Pose.SITTING),
    SIT(Pose.SITTING),
}

/** Khung giờ trong ngày: tính cả giờ đầu, không tính giờ cuối. Số đi kèm là tỉ lệ từng việc. */
enum class DayPart(val weights: Map<Activity, Int>) {
    NIGHT(mapOf(Activity.SLEEP to 100)),
    MORNING(mapOf(Activity.STRETCH to 55, Activity.EAT to 45)),
    DAY(mapOf(Activity.BALL to 30, Activity.TABLET to 25, Activity.SIT to 25, Activity.EAT to 20)),
    NOON(mapOf(Activity.EAT to 55, Activity.SLEEP to 45)),
    EVENING(mapOf(Activity.EAT to 30, Activity.SIT to 30, Activity.BALL to 20, Activity.TABLET to 20)),
    ;

    companion object {
        fun at(t: LocalTime): DayPart {
            val m = t.hour * 60 + t.minute
            return when {
                m < 6 * 60 || m >= 23 * 60 -> NIGHT
                m < 8 * 60 -> MORNING
                m < 12 * 60 -> DAY
                m < 13 * 60 + 30 -> NOON
                m < 18 * 60 -> DAY
                else -> EVENING
            }
        }
    }
}

/**
 * Luật "nhân vật sống theo giờ thật": id + ngày giờ địa phương của người xem → việc đang làm.
 * Cùng đầu vào luôn ra cùng kết quả. Mỗi người đổi việc 30 phút một lần, lệch nhau theo id.
 */
object ActivityRules {
    const val SLOT_MINUTES = 30
    private const val NIGHT_OWL_FROM = 4
    private const val NIGHT_OWL_ONE_IN = 3
    private const val LIE_IN_FROM = 2
    private const val LIE_IN_ONE_IN = 2

    // Muối riêng cho từng loại quyết định (việc của từng người dùng 0..5 = thứ tự trong [Activity]).
    private const val SALT_OFFSET = 100
    private const val SALT_NIGHT_OWL = 101
    private const val SALT_LIE_IN = 102
    private const val SALT_ODD_ONE = 103

    /**
     * Trộn số 32-bit (bước cuối của MurmurHash3), viết tay để bản web chép lại được y hệt bằng JS (`Math.imul`, `>>>`).
     * Kết quả 0 .. 2^32-1.
     */
    fun mix(id: Long, slot: Int, salt: Int): Long {
        var h = fmix(id.toInt() xor fmix((id ushr 32).toInt() + 0x9E3779B9.toInt()))
        h = fmix(h xor slot)
        h = fmix(h xor (salt * 0x5BD1E995))
        return h.toLong() and 0xFFFFFFFFL
    }

    private fun fmix(x: Int): Int {
        var h = x
        h = (h xor (h ushr 16)) * 0x85EBCA6B.toInt()
        h = (h xor (h ushr 13)) * 0xC2B2AE35.toInt()
        return h xor (h ushr 16)
    }

    /** Độ lệch 0–29 phút của mỗi người, để cả hội không đổi việc cùng một lúc. */
    fun offsetOf(id: Long): Int = (mix(id, 0, SALT_OFFSET) % SLOT_MINUTES).toInt()

    /** Số thứ tự lượt 30 phút, đếm liên tục qua ngày nên nửa đêm không bị cắt. */
    private fun slot(at: LocalDateTime, offset: Int): Int {
        val minutes = at.toLocalDate().toEpochDay() * 1440 + at.hour * 60 + at.minute + offset
        return Math.floorDiv(minutes, SLOT_MINUTES.toLong()).toInt()
    }

    /**
     * Các việc [part] cho phép, việc được chọn đứng đầu. Mỗi việc có một số ngẫu nhiên không phụ thuộc khung giờ,
     * nên sang khung mới mà việc cũ còn hợp thì thường vẫn giữ.
     */
    private fun ranked(id: Long, at: LocalDateTime, weights: Map<Activity, Int>): List<Activity> {
        val s = slot(at, offsetOf(id))
        return weights.keys.sortedByDescending { a ->
            ln((mix(id, s, a.ordinal) + 1) / 4294967297.0) / weights.getValue(a)
        }
    }

    /** Việc của một người, chưa xét tới cả hội. */
    fun of(id: Long, at: LocalDateTime): Activity = ranked(id, at, DayPart.at(at.toLocalTime()).weights).first()

    /** Việc của từng người trong hội; thứ tự danh sách không ảnh hưởng kết quả. */
    fun crew(ids: Collection<Long>, at: LocalDateTime): Map<Long, Activity> {
        val members = ids.distinct().sorted()
        val part = DayPart.at(at.toLocalTime())
        val out = members.associateWithTo(LinkedHashMap()) { of(it, at) }
        // Thỉnh thoảng cả hội có một người khác: chọn theo lượt 30 phút chung của hội.
        val crewId = members.fold(0L) { acc, id -> acc + mix(id, 0, 0) }
        val s = slot(at, offsetOf(crewId))
        fun pick(salt: Int, oneIn: Int): Long? =
            if (mix(crewId, s, salt) % oneIn != 0L) null else members.maxByOrNull { mix(it, s, salt) }

        when (part) {
            DayPart.NIGHT -> if (members.size >= NIGHT_OWL_FROM) {
                pick(SALT_NIGHT_OWL, NIGHT_OWL_ONE_IN)?.let {
                    out[it] = ranked(it, at, mapOf(Activity.SIT to 1, Activity.TABLET to 1)).first()
                }
            }
            DayPart.MORNING -> if (members.size >= LIE_IN_FROM) {
                pick(SALT_LIE_IN, LIE_IN_ONE_IN)?.let { out[it] = Activity.SLEEP }
            }
            else -> {}
        }
        // Ngoài giờ đêm không để cả hội làm y hệt nhau: một người (cố định) lấy việc hạng nhì.
        if (part != DayPart.NIGHT && members.size >= 2 && out.values.distinct().size == 1) {
            val odd = members.maxBy { mix(it, 0, SALT_ODD_ONE) }
            out[odd] = ranked(odd, at, part.weights)[1]
        }
        return out
    }
}

/** Ánh sáng ngoài cửa hang: 0 là đêm, 1 là ban ngày. Mốc cố định, không cần xin vị trí. */
object Daylight {
    private const val DAWN = 5 * 60 + 30f
    private const val DAY = 7 * 60f
    private const val DUSK = 17 * 60f
    private const val DARK = 18 * 60 + 30f

    fun at(t: LocalTime): Float {
        val m = t.hour * 60 + t.minute + t.second / 60f
        val x = if (m < 12 * 60) (m - DAWN) / (DAY - DAWN) else (DARK - m) / (DARK - DUSK)
        return x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    }
}

/** Đồng hồ giao diện: còn bao lâu nữa tới đầu phút kế tiếp. */
object MinuteTick {
    fun millisToNext(t: LocalTime): Long = 60_000L - (t.second * 1000L + t.nano / 1_000_000L)
}
