import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework
import org.gradle.internal.os.OperatingSystem

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

if (OperatingSystem.current().isMacOsX) {
    apply(plugin = "co.touchlab.skie")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // Apple targets are registered so source sets & SKIE configuration stay tracked;
    // actual native linking runs on macOS hosts / GitHub Actions macos-latest CI.
    if (OperatingSystem.current().isMacOsX) {
        val xcf = XCFramework("SkillQuestShared")
        listOf(
            iosX64(),
            iosArm64(),
            iosSimulatorArm64()
        ).forEach { iosTarget ->
            iosTarget.binaries.framework {
                baseName = "SkillQuestShared"
                isStatic = true
                xcf.add(this)
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            api(libs.kotlinx.datetime)
            implementation(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        androidMain.dependencies {
            implementation(libs.sqldelight.android.driver)
        }
        if (OperatingSystem.current().isMacOsX) {
            val iosMain by creating {
                dependsOn(commonMain.get())
                dependencies {
                    implementation(libs.sqldelight.native.driver)
                }
            }
            named("iosX64Main") { dependsOn(iosMain) }
            named("iosArm64Main") { dependsOn(iosMain) }
            named("iosSimulatorArm64Main") { dependsOn(iosMain) }
        }
    }
}

android {
    namespace = "com.skillquest.shared"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        minSdk = 28
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

sqldelight {
    databases {
        create("SkillQuestDatabase") {
            packageName.set("com.skillquest.db")
            dialect(libs.sqldelight.dialect.sqlite338)
            verifyMigrations.set(true)
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
        }
    }
}
