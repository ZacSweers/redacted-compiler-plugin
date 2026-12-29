// Copyright (C) 2022 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.redacted.compiler.fir

import dev.zacsweers.metro.compiler.compat.CompatContext
import dev.zacsweers.metro.compiler.compat.DiagnosticPosition
import dev.zacsweers.redacted.compiler.fir.RedactedDiagnostics.REDACTED_ERROR
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap
import org.jetbrains.kotlin.diagnostics.KtDiagnosticsContainer
import org.jetbrains.kotlin.diagnostics.Severity
import org.jetbrains.kotlin.diagnostics.rendering.BaseDiagnosticRendererFactory
import org.jetbrains.kotlin.diagnostics.rendering.CommonRenderers.STRING
import org.jetbrains.kotlin.psi.KtElement

internal object RedactedDiagnostics : KtDiagnosticsContainer() {
  val compat = CompatContext.create()
  val REDACTED_ERROR by errorFactory()

  private fun errorFactory() =
    with(compat) {
      diagnosticFactory1Compat<String>(
        Severity.ERROR,
        DiagnosticPosition.NAME_IDENTIFIER,
        KtElement::class,
      )
    }

  override fun getRendererFactory(): BaseDiagnosticRendererFactory {
    return RedactedErrorMessages
  }
}

internal object RedactedErrorMessages : BaseDiagnosticRendererFactory() {
  override val MAP by
    KtDiagnosticFactoryToRendererMap("Redacted") { map -> map.put(REDACTED_ERROR, "{0}", STRING) }
}
