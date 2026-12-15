plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

tasks.register("verifyChange") {
    group = "verification"
    description = "Pre-push gate: unit tests, Android lint and a debug APK assembly."
    dependsOn(":app:test", ":app:lintDebug", ":app:assembleDebug")
}
