package io.github.deanalvero.peace.demoapp

import java.awt.EventQueue
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

class UiThreadRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            var result = Result.success(Unit)
            EventQueue.invokeAndWait { result = runCatching { base.evaluate() } }
            result.getOrThrow()
        }
    }
}
