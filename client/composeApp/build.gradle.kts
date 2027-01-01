import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "dev.quando.client"
        compileSdk {
            version = release(37) {
                minorApiLevel = 1
            }
        }
        minSdk = 26
        withHostTest {}
    }



    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "quando-client.js"
            }
        }
        outputModuleName.set("quando-client")
        binaries.executable()
    }

    // Opts out of the beta-status warning for expect/actual classes so the
    // shared seams (AddressPersistence, WebSocket, HTTP) compile silently.
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            dependencies {
                implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
                implementation("org.jetbrains.compose.material3:material3:1.13.0")
                implementation("org.jetbrains.compose.ui:ui:1.13.0")
                implementation("org.jetbrains.compose.components:components-resources:1.13.0")
                implementation(libs.kotlinx.serialization.json)
            }
        }
        // Shared JVM code (OkHttp-backed seams) for android and desktop. The
        // default hierarchy template has no JVM group covering both targets,
        // so this intermediate set is wired manually; the template is
        // disabled in gradle.properties to match.
        val jvmMain = create("jvmMain") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.okhttp)
            }
        }
        val androidMain = getByName("androidMain") {
            dependsOn(jvmMain)
        }

        val wasmJsMain = getByName("wasmJsMain") {
            dependsOn(commonMain)
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-browser:0.3.0")
            }
        }
        val commonTest = getByName("commonTest") {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}



// Stages the production browser bundle into the Go server's web root so the
// server can serve it at /client. The destination is gitignored (see the
// repository root .gitignore); run this task whenever the served bundle
// should reflect the latest client sources.
val copyWebClient = tasks.register<Copy>("copyWebClient") {
    group = "distribution"
    description = "Copies the wasmJs browser distribution into ../../web/client for the Go server"
    dependsOn("wasmJsBrowserDistribution")
    from(layout.buildDirectory.dir("dist/wasmJs/productionExecutable"))
    into(layout.projectDirectory.dir("../../web/client"))
}