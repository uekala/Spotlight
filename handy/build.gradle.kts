plugins {
    id("com.android.application")
}

// Fernbedienung fürs Handy: eigene App, gleiche Versionsnummer wie die App auf dem Stick.
android {
    namespace = "de.uekala.spotlight.handy"
    compileSdk = 37

    defaultConfig {
        applicationId = "de.uekala.bildfenster.handy"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = providers.gradleProperty("appVersion").get()
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Bleibt unsigniert: Die CI signiert mit dem dauerhaften Schlüssel (tools/sign-release.sh).
        }
        debug {
            // Testversion: eigene App neben der echten, mit dem Debug-Schlüssel.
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
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
