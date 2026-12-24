package io.github.deanalvero.peace.session

@RequiresOptIn(message = "This API is for tools that replay recorded sessions, such as peace-analytics.")
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY)
public annotation class PeaceReplayApi
