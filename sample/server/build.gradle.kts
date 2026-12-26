plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.ktor)
}

group = "io.github.deanalvero.peace.demoapp"
version = "1.0.0"
application {
    mainClass = "io.github.deanalvero.peace.demoapp.ApplicationKt"
}

dependencies {
    api(project(":sample:core"))
    implementation(project(":peace-components-creator"))
    implementation(libs.logback)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverNetty)
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.kotlin.testJunit)
}
