plugins {
    id("com.android.application")
}

android {
    namespace = "de.uekala.spotlight"
    compileSdk = 37

    defaultConfig {
        applicationId = "de.uekala.bildfenster"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        // Version steht in gradle.properties (appVersion); ein Release-Tag vX.Y.Z muss dazu passen.
        versionName = providers.gradleProperty("appVersion").get()
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Bleibt unsigniert: Die CI signiert mit dem dauerhaften Schlüssel (tools/sign-release.sh).
        }
        debug {
            // Testversion: eigene App neben der echten, mit dem Debug-Schlüssel – überschreibt sie nie.
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = true
        // Versionen von Abhängigkeiten und Werkzeugen hält Dependabot aktuell.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

dependencies {
    // QR-Code zur Einrichtungsseite am Fernseher
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}
