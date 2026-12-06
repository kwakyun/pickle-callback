plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.kover)
}

dependencies {
    kover(project(":core:domain"))
    kover(project(":core:data"))
    kover(project(":feature:call-pipeline"))
    kover(project(":feature:ui"))
}

kover {
    reports {
        filters {
            excludes {
                classes(
                    "*_Factory*",
                    "*_MembersInjector*",
                    "*_Impl*",
                    "*_HiltModules*",
                    "Hilt_*",
                    "hilt_aggregated_deps.*",
                    "dagger.hilt.*",
                    "*.BuildConfig",
                    "*ComposableSingletons*",
                )
            }
        }
    }
}

subprojects {
    tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
        systemProperty(
            "robolectric.dependency.repo.url",
            "https://maven-central.storage-download.googleapis.com/maven2",
        )
        systemProperty("robolectric.dependency.repo.id", "google-maven-central")
    }
}
