import java.time.Duration

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.ktlint) apply false
}

// Зависший тест должен падать, а не ждать: Gradle снимает forked-процесс
// теста по таймауту всей задачи. 2 минуты — с запасом для локальных runs
// (warm-прогон полного :app:testDebugUnitTest занимает ~15 c).
subprojects {
    tasks.withType<Test>().configureEach {
        timeout.set(Duration.ofMinutes(2))
    }
}
