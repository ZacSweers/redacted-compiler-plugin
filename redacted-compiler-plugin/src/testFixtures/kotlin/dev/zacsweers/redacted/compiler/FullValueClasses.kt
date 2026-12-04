// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.redacted.compiler

import org.jetbrains.kotlin.config.KotlinCompilerVersion
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.test.builders.TestConfigurationBuilder
import org.jetbrains.kotlin.test.directives.LanguageSettingsDirectives.LANGUAGE
import org.jetbrains.kotlin.test.services.MetaTestConfigurator
import org.jetbrains.kotlin.test.services.TestServices

/**
 * True if the test compiler is Kotlin 2.5.0+ and has the `FullValueClasses` language feature. It
 * enables value classes with multiple properties.
 *
 * The CI matrix also runs tests against older compilers. The test framework fails on unknown `//
 * LANGUAGE:` features before it checks skips, so test data must not declare this feature. Kotlin
 * 2.4.20 has an earlier, experimental version of the feature. These tests target 2.5.0+.
 */
private val SUPPORTS_FULL_VALUE_CLASSES: Boolean = run {
  // Drop prerelease suffixes like "-Beta1" or "-dev-1234".
  val (major, minor) =
    KotlinCompilerVersion.VERSION.substringBefore('-').split('.').map(String::toInt)
  KotlinVersion(major, minor).isAtLeast(2, 5) &&
    LanguageFeature.entries.any { it.name == "FullValueClasses" }
}

/**
 * Enables `FullValueClasses` for every test in this configuration. On compilers without the
 * feature, skips every test instead.
 */
fun TestConfigurationBuilder.configureFullValueClasses() {
  if (SUPPORTS_FULL_VALUE_CLASSES) {
    defaultDirectives { LANGUAGE.with("+FullValueClasses") }
  } else {
    useMetaTestConfigurators(::SkipWithoutFullValueClasses)
  }
}

private class SkipWithoutFullValueClasses(testServices: TestServices) :
  MetaTestConfigurator(testServices) {
  override fun shouldSkipTest(): Boolean = true
}

/** Box tests for value classes with multiple properties. Requires Kotlin 2.5.0+. */
open class AbstractFullValueClassesJvmBoxTest : AbstractJvmBoxTest() {
  override fun configure(builder: TestConfigurationBuilder) {
    super.configure(builder)
    builder.configureFullValueClasses()
  }
}

/** Diagnostic tests for value classes with multiple properties. Requires Kotlin 2.5.0+. */
open class AbstractFullValueClassesDiagnosticTest : AbstractDiagnosticTest() {
  override fun configure(builder: TestConfigurationBuilder) {
    super.configure(builder)
    builder.configureFullValueClasses()
  }
}
