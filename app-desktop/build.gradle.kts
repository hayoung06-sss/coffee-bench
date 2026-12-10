import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":render2d"))
    implementation(compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "com.hayoung.coffeebench.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "CoffeeBench"
            packageVersion = "1.0.0"
            // WiX(MSI)가 en-us 코드페이지(1252)로 빌드해서 한글을 넣으면 light.exe가 실패한다(오류 311).
            description = "Real-size layout and check tool for electronics projects"
            vendor = "hayoung"
            // ./gradlew :app-desktop:suggestRuntimeModules 결과
            modules("java.instrument", "jdk.unsupported")

            // 아이콘 파일은 tools/icon/apply-icon.ps1이 만든다.
            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menu = true
                menuGroup = "CoffeeBench"
                shortcut = true
                dirChooser = true
                // 바꾸면 새 버전이 기존 설치를 업그레이드하지 못한다. 고정값 유지.
                upgradeUuid = "b1a2e16c-b4e7-46ce-b57d-d2fa3567b817"
            }
            linux {
                iconFile.set(project.file("icons/icon.png"))
            }
        }
    }
}
