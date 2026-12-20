plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}
android {
    namespace = "com.plad.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.plad.app"
        minSdk = 29
        targetSdk = 35
        // O CI passa o número da execução (sempre cresce), então cada versão publicada é mais nova que a anterior e o Android aceita a atualização.
        // Fora do CI fica 1 (build local).
        val code = (System.getenv("PLAD_VERSION_CODE") ?: "1").toInt()
        versionCode = code
        versionName = "0.1.$code"
    }
    // Chave fixa de uso pessoal (senha no repositório de propósito): mantém a assinatura igual em todo build, então cada APK instala por cima do anterior.
    signingConfigs {
        create("plad") { storeFile = rootProject.file("keystore/plad.jks"); storePassword = "plad-app"; keyAlias = "plad"; keyPassword = "plad-app" }
    }
    buildTypes {
        debug { signingConfig = signingConfigs.getByName("plad") }
        release { signingConfig = signingConfigs.getByName("plad") }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    sourceSets["main"].java.srcDir("src/main/java")
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui); implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview); implementation(libs.compose.icons)
    implementation(libs.activity.compose); implementation(libs.lifecycle.vm.compose)
    implementation(libs.lifecycle.runtime.compose); implementation(libs.navigation.compose)
    implementation(libs.room.runtime); implementation(libs.room.ktx); ksp(libs.room.compiler)
    implementation(libs.work.runtime); implementation(libs.datastore)
    implementation(libs.glance); implementation(libs.glance.m3)
    implementation(libs.security.crypto); implementation(libs.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.play.auth)
    implementation(libs.biometric)
    testImplementation(libs.kotlin.test); testImplementation(libs.robolectric)
    testImplementation(libs.room.testing); testImplementation(libs.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    // Task 5 (UI): testes de tela com Robolectric
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
