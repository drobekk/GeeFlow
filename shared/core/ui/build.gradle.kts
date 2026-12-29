plugins {
    id("kmp.compose")
}

compose.resources {
    publicResClass = true
    generateResClass = auto
}

kotlin {
    sourceSets {
        androidMain.get().kotlin.srcDir("src/mobileMain/kotlin")
        iosMain.get().kotlin.srcDir("src/mobileMain/kotlin")
        commonMain.dependencies {
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.compose.material3.adaptive)
            implementation(libs.jetbrains.material3.adaptiveNavigation3)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.filekit.coil)
            implementation(libs.coil.compose)
            implementation(libs.materialKolor)
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            implementation(libs.androidx.appcompat)
        }
        jvmTest.dependencies {
            implementation(libs.compose.uiTest)
            implementation(compose.desktop.currentOs)
        }
    }
}
