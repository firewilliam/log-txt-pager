plugins {
    id("org.jetbrains.intellij.platform") version "2.20.1"
    id("java")
}

group = "com.example.logtxtpager"
version = "0.1.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    // 目标平台：默认 2024.3。若与本机 IDEA 版本不符，可改成：
    // intellijPlatform { local("D:/Program Files/JetBrains/IntelliJ IDEA <版本>") }
    intellijPlatform {
        intellijIdea("2024.3")
    }
}

tasks {
    compileJava {
        sourceCompatibility = "17"
        targetCompatibility = "17"
    }
}
