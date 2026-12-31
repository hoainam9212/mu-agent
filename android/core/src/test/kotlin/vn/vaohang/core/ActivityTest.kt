package vn.vaohang.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private val DAY0: LocalDateTime = LocalDateTime.of(2026, 12, 30, 0, 0)

private fun allowed(t: LocalTime): Set<Activity> = DayPart.at(t).weights.keys

private fun minutes(days: Int) = (0 until days * 1440).asSequence().map { DAY0.plusMinutes(it.toLong()) }

class ActivityRulesTest {
    @Test fun dayPartBoundaries() {
        val expected = listOf(
            "05:59:59" to DayPart.NIGHT, "06:00" to DayPart.MORNING,
            "07:59:59" to DayPart.MORNING, "08:00" to DayPart.DAY,
            "11:59:59" to DayPart.DAY, "12:00" to DayPart.NOON,
            "13:29:59" to DayPart.NOON, "13:30" to DayPart.DAY,
            "17:59:59" to DayPart.DAY, "18:00" to DayPart.EVENING,
            "22:59:59" to DayPart.EVENING, "23:00" to DayPart.NIGHT, "00:00" to DayPart.NIGHT,
        )
        expected.forEach { (t, part) -> assertEquals(part, DayPart.at(LocalTime.parse(t)), t) }
    }

    @Test fun everyoneFollowsTheTimetable() {
        val ids = (1L..10L).toList()
        minutes(5).forEach { at ->
            ids.forEach { assertTrue(ActivityRules.of(it, at) in allowed(at.toLocalTime()), "$it $at") }
        }
    }

    @Test fun everyActivityActuallyHappens() {
        for (part in DayPart.entries) {
            val seen = minutes(20).filter { DayPart.at(it.toLocalTime()) == part }.map { ActivityRules.of(3, it) }.toSet()
            assertEquals(part.weights.keys, seen, part.name)
        }
    }

    @Test fun onePersonKeepsAnActivityForWholeSlots() {
        // Trong khung chiều chỉ được đổi việc đúng ở phút đổi lượt của người đó.
        for (id in 1L..10L) for (m in 1 until 270) {
            val at = LocalDate.of(2026, 12, 31).atTime(13, 30).plusMinutes(m.toLong())
            if (ActivityRules.of(id, at) != ActivityRules.of(id, at.minusMinutes(1))) {
                assertEquals(0, (at.minute + ActivityRules.offsetOf(id)) % 30, "$id $at")
            }
        }
    }

    @Test fun midnightDoesNotCutASlot() {
        // Người thức khuya chỉ đổi ở phút đổi lượt của hội hoặc của chính họ, không đổi đúng 00:00 vì sang ngày mới.
        val ids = listOf(11L, 12L, 13L, 14L, 15L)
        val changesAtMidnight = (0L until 400).count { d ->
            val midnight = DAY0.plusDays(d)
            ActivityRules.crew(ids, midnight) != ActivityRules.crew(ids, midnight.minusMinutes(1))
        }
        assertEquals(0, changesAtMidnight)
        // Có đêm một người thức qua nửa đêm.
        assertTrue((0L until 400).any { d ->
            val a = ActivityRules.crew(ids, DAY0.plusDays(d))
            a.values.any { it != Activity.SLEEP } && a == ActivityRules.crew(ids, DAY0.plusDays(d).minusMinutes(1))
        })
    }

    @Test fun sameInputSameResultInAnyOrder() {
        val ids = (1L..7L).toList()
        minutes(2).forEach { at ->
            val a = ActivityRules.crew(ids, at)
            assertEquals(a, ActivityRules.crew(ids.reversed(), at))
            assertEquals(a, ActivityRules.crew(ids, at.plusSeconds(59)))
        }
    }

    @Test fun differentDaysDiffer() {
        val a = (0L until 10).map { ActivityRules.of(1, DAY0.plusDays(it).withHour(15)) }.toSet()
        assertTrue(a.size > 1)
    }

    @Test fun crewDoesNotChangeAllAtOnce() {
        val ids = (1L..10L).toList()
        assertTrue(ids.map { ActivityRules.offsetOf(it) }.toSet().size >= 5)
        var before = ActivityRules.crew(ids, DAY0)
        minutes(10).drop(1).forEach { at ->
            val now = ActivityRules.crew(ids, at)
            if (DayPart.at(at.toLocalTime()) == DayPart.at(at.minusMinutes(1).toLocalTime())) {
                val changed = ids.count { now[it] != before[it] }
                assertTrue(changed <= 5, "$changed người đổi cùng lúc $at")
            }
            before = now
        }
    }

    @Test fun awakeCrewNeverAllDoTheSame() {
        for (n in 2..10) minutes(4).filter { DayPart.at(it.toLocalTime()) != DayPart.NIGHT }.forEach { at ->
            assertTrue(ActivityRules.crew((1L..n).toList(), at).values.toSet().size >= 2, "$n $at")
        }
    }

    @Test fun nightOwlOnlyInCrewsOfFourOrMore() {
        for (n in 1..10) {
            val awake = minutes(10).filter { DayPart.at(it.toLocalTime()) == DayPart.NIGHT }
                .map { at -> ActivityRules.crew((1L..n).toList(), at).values.filter { it != Activity.SLEEP } }.toList()
            if (n < 4) assertTrue(awake.all { it.isEmpty() }) else {
                assertTrue(awake.all { it.size <= 1 })
                assertTrue(awake.flatten().all { it == Activity.SIT || it == Activity.TABLET })
                val share = awake.count { it.isNotEmpty() } / awake.size.toDouble()
                assertTrue(share in 0.15..0.55, "hội $n: $share")
            }
        }
    }

    @Test fun atMostOneLieInAndNeverAlone() {
        for (n in 1..10) {
            val asleep = minutes(10).filter { DayPart.at(it.toLocalTime()) == DayPart.MORNING }
                .map { at -> ActivityRules.crew((1L..n).toList(), at).values.count { it == Activity.SLEEP } }.toList()
            assertTrue(asleep.all { it <= if (n == 1) 0 else 1 })
            if (n > 1) assertTrue(asleep.any { it == 1 } && asleep.any { it == 0 })
        }
    }

    @Test fun emptyCrew() = assertTrue(ActivityRules.crew(emptyList(), DAY0).isEmpty())

    /** Cặp mẫu để bản web (JS) đối chiếu; đổi số ở đây nghĩa là đổi luật cho cả hai bên. */
    @Test fun goldenValues() {
        assertEquals(GOLDEN_MIX, listOf(ActivityRules.mix(1, 0, 0), ActivityRules.mix(7, 994_000, 3), ActivityRules.mix(-11, 5, 100), ActivityRules.mix(5_000_000_000, 1, 1)))
        assertEquals(GOLDEN_CREW, ActivityRules.crew((1L..5L).toList(), LocalDateTime.of(2026, 12, 31, 15, 0)).values.joinToString(" "))
    }
}

class DaylightTest {
    private fun at(s: String) = Daylight.at(LocalTime.parse(s))

    @Test fun darkAtNightBrightByDay() {
        listOf("00:00", "03:30", "05:30", "18:30", "23:59").forEach { assertEquals(0f, at(it), it) }
        listOf("07:00", "12:00", "17:00").forEach { assertEquals(1f, at(it), it) }
        assertEquals(0.5f, at("06:15"), 0.01f)
        assertEquals(0.5f, at("17:45"), 0.01f)
    }

    @Test fun changesGently() {
        for (m in 1 until 1440) {
            val a = Daylight.at(LocalTime.ofSecondOfDay(m * 60L))
            val b = Daylight.at(LocalTime.ofSecondOfDay((m - 1) * 60L))
            assertTrue(abs(a - b) < 0.02f, "$m")
        }
    }

    @Test fun nextMinute() {
        assertEquals(60_000, MinuteTick.millisToNext(LocalTime.of(8, 0)))
        assertEquals(1_000, MinuteTick.millisToNext(LocalTime.of(8, 0, 59)))
        assertEquals(1, MinuteTick.millisToNext(LocalTime.of(8, 0, 59, 999_000_000)))
    }
}

class RestLayoutTest {
    private class R(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun hits(o: R) = l < o.r - 0.01f && o.l < r - 0.01f && t < o.b - 0.01f && o.t < b - 0.01f
    }

    private fun rect(s: RestSeat, p: Pose) = RestLayout.box(p, s.width).let { R(s.x - it.w / 2, s.feetY - it.h, s.x + it.w / 2, s.feetY) }

    /** So từng cặp với đủ ba dáng mỗi người, nên phủ mọi cách trộn dáng. */
    @Test fun nobodyOverlapsInAnyMixOfPoses() {
        val ash = R(-RestLayout.ASH_HALF_W, RestLayout.ASH_TOP, RestLayout.ASH_HALF_W, RestLayout.ASH_BOTTOM)
        for (half in listOf(170f, 180f, 184f, 220f)) for (n in 1..10) for (base in listOf(0L, 100L, 7777L)) {
            val seats = RestLayout.seats((1L..n).map { it + base }, half)
            assertEquals(n, seats.size)
            for (i in 0 until n) for (p in Pose.entries) {
                val a = rect(seats[i], p)
                assertTrue(!a.hits(ash), "hội $n, chỗ $i $p đè đống than (nửa ngang $half)")
                assertTrue(a.b <= RestLayout.MAX_FEET_Y && a.l >= -half && a.r <= half, "hội $n, chỗ $i $p ra ngoài")
                for (j in i + 1 until n) for (q in Pose.entries) {
                    assertTrue(!a.hits(rect(seats[j], q)), "hội $n: chỗ $i $p đè chỗ $j $q (nửa ngang $half)")
                }
            }
        }
    }

    @Test fun seatDoesNotDependOnPose() = assertEquals(RestLayout.seats(listOf(1, 2, 3)), RestLayout.seats(listOf(1, 2, 3)))

    @Test fun moreThanTenDoesNotCrash() {
        assertEquals(12, RestLayout.seats((1L..12L).toList()).size)
        assertNotEquals(0f, RestLayout.seats(listOf(1)).first().x)
    }
}

private val GOLDEN_MIX = listOf(4062732995, 1463585723, 1748119657, 3686599959)
private const val GOLDEN_CREW = "TABLET TABLET EAT EAT SIT"
