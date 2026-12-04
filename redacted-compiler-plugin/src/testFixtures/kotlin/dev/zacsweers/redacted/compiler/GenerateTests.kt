// Copyright (C) 2025 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.redacted.compiler

import org.jetbrains.kotlin.generators.dsl.junit5.generateTestGroupSuiteWithJUnit5

fun main() {
  generateTestGroupSuiteWithJUnit5 {
    testGroup(
      testDataRoot = "redacted-compiler-plugin/testData",
      testsRoot = "redacted-compiler-plugin/test-gen/java",
    ) {
      testClass<AbstractJvmBoxTest> { model("box") }
      testClass<AbstractDiagnosticTest> { model("diagnostic") }
      // Kept outside "box" and "diagnostic" because those models include subdirectories.
      testClass<AbstractFullValueClassesJvmBoxTest> { model("fullValueClassesBox") }
      testClass<AbstractFullValueClassesDiagnosticTest> { model("fullValueClassesDiagnostic") }
    }
  }
}
