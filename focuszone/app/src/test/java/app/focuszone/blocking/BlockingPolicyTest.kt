package app.focuszone.blocking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingPolicyTest {
    private fun decide(
        packageName: String?,
        selected: Set<String> = setOf("com.example.social"),
        guard: Boolean = true,
        strict: Boolean = true,
        returnHome: Boolean = true,
        accessibility: Boolean = true,
    ) = BlockingPolicy.decide(
        packageName = packageName,
        selectedPackages = selected,
        sessionActive = true,
        appGuardEnabled = guard,
        strictMode = strict,
        returnHomeEnabled = returnHome,
        accessibilityEnabled = accessibility,
        ownPackage = "app.focuszone",
        launcherPackage = "com.example.launcher",
        essentialPackages = emptySet(),
    )

    @Test
    fun `selected distracting app is flagged in strict mode`() {
        val decision = decide("com.example.social")
        assertTrue(decision.shouldNotify)
        assertTrue(decision.shouldReturnHome)
    }

    @Test
    fun `standard mode never forces a home redirect`() {
        val decision = decide("com.example.social", strict = false)
        assertTrue(decision.shouldNotify)
        assertFalse(decision.shouldReturnHome)
    }

    @Test
    fun `home redirect requires accessibility and the setting`() {
        assertFalse(decide("com.example.social", accessibility = false).shouldReturnHome)
        assertFalse(decide("com.example.social", returnHome = false).shouldReturnHome)
    }

    @Test
    fun `unselected app is not touched`() {
        assertFalse(decide("com.example.notes").shouldNotify)
    }

    @Test
    fun `guard disabled or no packages selected does nothing`() {
        assertFalse(decide("com.example.social", guard = false).shouldNotify)
        assertFalse(decide("com.example.social", selected = emptySet()).shouldNotify)
    }

    @Test
    fun `emergency settings launcher and permission controller stay accessible`() {
        listOf(
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.android.settings",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.example.launcher",
            "app.focuszone",
        ).forEach { packageName ->
            assertFalse(packageName, decide(packageName).shouldNotify)
        }
    }

    @Test
    fun `own package and blank package are always protected`() {
        assertTrue(BlockingPolicy.isProtected("app.focuszone", "app.focuszone", null, emptySet()))
        assertTrue(BlockingPolicy.isProtected("", "app.focuszone", null, emptySet()))
    }
}
