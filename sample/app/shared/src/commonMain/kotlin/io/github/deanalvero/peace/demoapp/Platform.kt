package io.github.deanalvero.peace.demoapp

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
