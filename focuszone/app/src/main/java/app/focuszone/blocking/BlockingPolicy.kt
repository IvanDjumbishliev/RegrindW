package app.focuszone.blocking

data class BlockingDecision(
    val shouldNotify: Boolean,
    val shouldReturnHome: Boolean,
)

/**
 * Pure decision logic for the optional app guard. Emergency dialers, SMS, settings, launchers,
 * system UI, permission controllers and the Focus Zone app itself are always exempt.
 */
object BlockingPolicy {
    private val protectedPrefixes = listOf(
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.settings",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.samsung.android.app.telephonyui",
        "com.samsung.android.emergency",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.android.contacts",
        "com.samsung.android.app.contacts",
        "com.android.incallui",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.launcher",
        "com.android.providers.settings",
        "com.android.shell",
    )

    fun isProtected(
        packageName: String,
        ownPackage: String,
        launcherPackage: String?,
        essentialPackages: Set<String>,
    ): Boolean {
        if (packageName.isBlank() || packageName == ownPackage) return true
        if (packageName == launcherPackage) return true
        if (packageName in essentialPackages) return true
        return protectedPrefixes.any { packageName == it || packageName.startsWith("$it.") }
    }

    fun decide(
        packageName: String?,
        selectedPackages: Set<String>,
        sessionActive: Boolean,
        appGuardEnabled: Boolean,
        strictMode: Boolean,
        returnHomeEnabled: Boolean,
        accessibilityEnabled: Boolean,
        ownPackage: String,
        launcherPackage: String?,
        essentialPackages: Set<String>,
    ): BlockingDecision {
        if (!sessionActive || !appGuardEnabled || selectedPackages.isEmpty()) {
            return BlockingDecision(false, false)
        }
        if (packageName.isNullOrBlank() || packageName !in selectedPackages) {
            return BlockingDecision(false, false)
        }
        if (isProtected(packageName, ownPackage, launcherPackage, essentialPackages)) {
            return BlockingDecision(false, false)
        }
        return BlockingDecision(
            shouldNotify = true,
            shouldReturnHome = strictMode && returnHomeEnabled && accessibilityEnabled,
        )
    }
}
