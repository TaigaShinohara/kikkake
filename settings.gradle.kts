pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    // Kotlin 2.4 のメタデータには R8 9.1.29 以上が必要。
    // AGP が対応版を同梱するようになったら、この上書きを外す。
    buildscript {
        repositories {
            google()
        }
        dependencies {
            classpath("com.android.tools:r8:9.1.57")
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "Kikkake"
include(":app")
