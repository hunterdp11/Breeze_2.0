import org.gradle.api.artifacts.transform.InputArtifact
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import java.util.Properties
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-kapt")
    id("com.google.dagger.hilt.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.dpx.breeze"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dpx.breeze"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "2.0.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    signingConfigs {
        create("release") {
            enableV2Signing = true
            enableV3Signing = true
            val keystoreFile = file("breeze-release.jks")
            if (keystoreFile.exists()) {
                val signingProperties = Properties().apply {
                    file("keystore.properties").reader(Charsets.UTF_8).use { load(it) }
                }
                storeFile = keystoreFile
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = "breeze"
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                debugSymbolLevel = "NONE"
            }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-P", "plugin:androidx.compose.compiler.plugins.kotlin:strongSkipping=true")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.15"
    }

    packaging {
        resources {
            merges += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            merges += "/META-INF/DEPENDENCIES"
            merges += "/META-INF/LICENSE*"
            merges += "/META-INF/NOTICE*"
            excludes += "/META-INF/*.kotlin_module"
            excludes += "/DebugProbesKt.bin"
            excludes += "/kotlin/**/*.kotlin_builtins"
            excludes += "/kotlin-tooling-metadata.json"
            // Generated protobuf classes run without the source schemas.
            excludes += "/google/**/*.proto"
        }
    }
}

// AGP finalizes the transformed test classpath after variant registration.
afterEvaluate {
    tasks.withType<Test>().configureEach {
        if (name.endsWith("UnitTest")) {
            val variant = name.removePrefix("test").removeSuffix("UnitTest")
            val main = tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compile${variant}Kotlin")
            classpath += files(main.flatMap { it.destinationDirectory })
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.4")

    // Core Android
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")

    // Jetpack Compose (BOM)
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.1")

    // Media3 (ExoPlayer + OkHttp DataSource so playback shares NewPipe's OkHttp pool)
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")

    // Image Loading (Coil)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // HTTP Client
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-urlconnection:4.12.0")

    // Dependency Injection (Hilt)
    implementation("com.google.dagger:hilt-android:2.50")
    kapt("com.google.dagger:hilt-compiler:2.50")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // YouTube Extraction (NewPipeExtractor, GPLv3)
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")

    // Firebase Auth & Cloud Firestore
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Google Sign-In via Credential Manager (with Play Services fallback support)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
}

// protobuf-javalite 4.36+ (via NewPipeExtractor) bundles DescriptorProtos, duplicating
// protolite-well-known-types 18.0.0 (required by firebase-firestore for LatLng/Status).
// Strip only DescriptorProtos from protolite-well-known-types AAR at resolution time.
val descriptorProtosStripped = Attribute.of("descriptor-protos-stripped", Boolean::class.javaObjectType)

abstract class StripDescriptorProtosAarTransform : TransformAction<TransformParameters.None> {
    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val inputArtifact: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val input = inputArtifact.get().asFile
        if (!input.name.contains("protolite-well-known-types") || !input.isFile) {
            outputs.file(input)
            return
        }
        val outAar = outputs.file(input.name)
        ZipFile(input).use { zipIn ->
            ZipOutputStream(outAar.outputStream().buffered()).use { zipOut ->
                val entries = zipIn.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name == "classes.jar") {
                        val strippedJarBytes = ByteArrayOutputStream()
                        ZipInputStream(zipIn.getInputStream(entry).buffered()).use { jarIn ->
                            ZipOutputStream(strippedJarBytes).use { jarOut ->
                                var je = jarIn.nextEntry
                                while (je != null) {
                                    if (!je.name.startsWith("com/google/protobuf/DescriptorProtos")) {
                                        jarOut.putNextEntry(ZipEntry(je.name))
                                        if (!je.isDirectory) jarIn.copyTo(jarOut)
                                        jarOut.closeEntry()
                                    }
                                    je = jarIn.nextEntry
                                }
                            }
                        }
                        zipOut.putNextEntry(ZipEntry("classes.jar"))
                        zipOut.write(strippedJarBytes.toByteArray())
                        zipOut.closeEntry()
                    } else {
                        zipOut.putNextEntry(ZipEntry(entry.name))
                        if (!entry.isDirectory) {
                            zipIn.getInputStream(entry).use { it.copyTo(zipOut) }
                        }
                        zipOut.closeEntry()
                    }
                }
            }
        }
    }
}

dependencies.artifactTypes.maybeCreate("aar")
    .attributes.attribute(descriptorProtosStripped, false)
dependencies.artifactTypes.maybeCreate("jar")
    .attributes.attribute(descriptorProtosStripped, false)

dependencies.registerTransform(StripDescriptorProtosAarTransform::class.java) {
    from.attribute(Attribute.of("artifactType", String::class.java), "aar")
        .attribute(descriptorProtosStripped, false)
    to.attribute(Attribute.of("artifactType", String::class.java), "aar")
        .attribute(descriptorProtosStripped, true)
}

dependencies.registerTransform(StripDescriptorProtosAarTransform::class.java) {
    from.attribute(Attribute.of("artifactType", String::class.java), "jar")
        .attribute(descriptorProtosStripped, false)
    to.attribute(Attribute.of("artifactType", String::class.java), "jar")
        .attribute(descriptorProtosStripped, true)
}

configurations.configureEach {
    if (name.endsWith("Classpath", ignoreCase = true)) {
        attributes.attribute(descriptorProtosStripped, true)
    }
}
