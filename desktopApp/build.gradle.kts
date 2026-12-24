import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "com.navifonium.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            modules(
                "java.base",
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.net.http",
                "java.prefs",
                "java.sql",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.unsupported"
            )
            packageName = "Navifonium"
            packageVersion = "1.0.2"
            description = "Multiplatform Navidrome & OpenSubsonic audiophile music player"
            vendor = "Navifonium"

            macOS {
                bundleID = "com.navifonium.desktop"
                iconFile.set(project.file("src/main/resources/icons/navifonium.icns"))
            }

            windows {
                iconFile.set(project.file("src/main/resources/icons/navifonium.ico"))
                menuGroup = "Navifonium"
                shortcut = true
            }

            linux {
                iconFile.set(project.file("src/main/resources/icons/navifonium.png"))
            }
        }
    }
}
