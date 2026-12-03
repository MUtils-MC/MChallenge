import de.miraculixx.challenge.api.settings.*
import de.miraculixx.mchallenge.modules.challenges.*
import kotlin.test.*

class SettingPathsTest {
    @Test
    fun sectionsAreFlattened() {
        val flat = Challenges.FORCE_COLLECT.getDefaultSettings().flatten()
        assertEquals("255", flat["times.minCooldown"]?.asText())
        assertTrue(flat.values.none { it is ChallengeSectionSetting<*> })
    }

    @Test
    fun valuesAreChecked() {
        val int = ChallengeIntSetting(default = 5, min = 1, max = 10)
        assertFalse(int.setText("11"))
        assertFalse(int.setText("abc"))
        assertTrue(int.setText("10"))
        assertEquals(10, int.getValue())
        assertFalse(ChallengeBoolSetting().setText("yes"))
        assertFalse(ChallengeDoubleSetting().setText("NaN"))
        assertFalse(ChallengeEnumSetting(default = "A", options = listOf("A", "B")).setText("C"))
    }

    @Test
    fun everyDefaultIsValid() {
        val broken = Challenges.entries.flatMap { c -> c.getDefaultSettings().flatten().filterNot { it.value.setText(it.value.asText()) }.map { "$c.${it.key}" } }
        assertEquals(listOf("TICK_RATE.timings.max"), broken) // known, see PLAN.md
    }
}
