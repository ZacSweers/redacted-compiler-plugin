// Copyright (C) 2022 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
package dev.zacsweers.redacted.compiler.fir

import dev.zacsweers.metro.compiler.compat.CompatContext
import dev.zacsweers.redacted.compiler.firstNotNullResult
import dev.zacsweers.redacted.compiler.unsafeLazy
import org.jetbrains.kotlin.descriptors.isEnumEntry
import org.jetbrains.kotlin.descriptors.isObject
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.DeclarationCheckers
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirClassChecker
import org.jetbrains.kotlin.fir.analysis.extensions.FirAdditionalCheckersExtension
import org.jetbrains.kotlin.fir.declarations.FirClass
import org.jetbrains.kotlin.fir.declarations.FirDeclarationOrigin
import org.jetbrains.kotlin.fir.declarations.FirDeclarationStatus
import org.jetbrains.kotlin.fir.declarations.getAnnotationByClassId
import org.jetbrains.kotlin.fir.declarations.processAllDeclarations
import org.jetbrains.kotlin.fir.declarations.toAnnotationClassIdSafe
import org.jetbrains.kotlin.fir.declarations.utils.fromPrimaryConstructor
import org.jetbrains.kotlin.fir.declarations.utils.isEnumClass
import org.jetbrains.kotlin.fir.declarations.utils.isExpect
import org.jetbrains.kotlin.fir.declarations.utils.isExtension
import org.jetbrains.kotlin.fir.declarations.utils.isExternal
import org.jetbrains.kotlin.fir.declarations.utils.isFinal
import org.jetbrains.kotlin.fir.declarations.utils.nameOrSpecialName
import org.jetbrains.kotlin.fir.expressions.FirAnnotation
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.resolve.toSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirNamedFunctionSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirPropertySymbol
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeErrorType
import org.jetbrains.kotlin.fir.types.FirTypeRef
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.coneTypeOrNull
import org.jetbrains.kotlin.fir.types.isString
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.util.OperatorNameConventions

public class RedactedFirExtensionRegistrar(
  private val redactedAnnotations: Set<ClassId>,
  private val unRedactedAnnotations: Set<ClassId>,
) : FirExtensionRegistrar() {
  override fun ExtensionRegistrarContext.configurePlugin() {
    +RedactedFirBuiltIns.getFactory(redactedAnnotations, unRedactedAnnotations)
    +::FirRedactedCheckers
  }
}

internal class FirRedactedCheckers(session: FirSession) : FirAdditionalCheckersExtension(session) {
  override val declarationCheckers: DeclarationCheckers =
    object : DeclarationCheckers() {
      override val classCheckers: Set<FirClassChecker>
        get() = setOf(FirRedactedDeclarationChecker)
    }
}

internal object FirRedactedDeclarationChecker :
  FirClassChecker(MppCheckerKind.Common), CompatContext by RedactedDiagnostics.compat {
  private class RedactedSupertype(
    val ref: FirTypeRef,
    val clazz: ConeClassLikeType,
    val redactedClassId: ClassId,
  )

  context(context: CheckerContext, reporter: DiagnosticReporter)
  override fun check(declaration: FirClass) {
    val classRedactedAnnotations =
      context.session.redactedAnnotations.mapNotNull { classId ->
        declaration.getAnnotationByClassId(classId, context.session)?.let { it to classId }
      }
    val classUnRedactedAnnotations =
      context.session.unRedactedAnnotations.mapNotNull { classId ->
        declaration.getAnnotationByClassId(classId, context.session)?.let { it to classId }
      }
    val classIsRedacted = classRedactedAnnotations.isNotEmpty()
    val classIsUnRedacted = classUnRedactedAnnotations.isNotEmpty()
    val redactedSupertype: RedactedSupertype? by unsafeLazy {
      for (ref in declaration.superTypeRefs) {
        val supertype = ref.coneTypeOrNull ?: continue
        if (supertype is ConeErrorType) continue
        if (supertype !is ConeClassLikeType) continue
        val redactedAnnotation =
          supertype.classId.toSymbol()?.resolvedAnnotationClassIds?.firstOrNull {
            it in context.session.redactedAnnotations
          }
        if (redactedAnnotation != null) {
          return@unsafeLazy RedactedSupertype(ref, supertype, redactedAnnotation)
        }
      }
      null
    }

    val redactedProperties = mutableMapOf<FirPropertySymbol, Pair<FirAnnotation, ClassId>>()
    val unredactedProperties = mutableMapOf<FirPropertySymbol, Pair<FirAnnotation, ClassId>>()

    val properties = mutableListOf<FirPropertySymbol>()
    var customToStringFunction: FirNamedFunctionSymbol? = null
    declaration.processAllDeclarations(context.session) { symbol ->
      if (symbol is FirPropertySymbol) {
        properties += symbol
      } else if (symbol is FirNamedFunctionSymbol) {
        if (
          symbol.isToStringFromAny(context.session) && symbol.origin == FirDeclarationOrigin.Source
        ) {
          customToStringFunction = symbol
        }
      }
    }
    for (prop in properties) {
      prop.redactedAnnotation(context.session)?.let { redactedProperties[prop] = it }
      prop.unredactedAnnotation(context.session)?.let { unredactedProperties[prop] = it }
    }
    val anyRedacted = redactedProperties.isNotEmpty()
    val anyUnredacted = unredactedProperties.isNotEmpty()

    val redactedName = {
      redactedProperties.values.firstOrNull()?.second?.shortClassName?.asString()
        ?: classRedactedAnnotations.firstOrNull()?.second?.shortClassName?.asString()
    }

    val unRedactedName = {
      unredactedProperties.values.firstOrNull()?.second?.shortClassName?.asString()
        ?: classUnRedactedAnnotations.firstOrNull()?.second?.shortClassName?.asString()
    }

    if (classIsRedacted || redactedSupertype != null || classIsUnRedacted || anyRedacted) {
      if (customToStringFunction != null) {
        reporter.reportOnCompat(
          customToStringFunction.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${redactedName()} is only supported on data or value classes that do *not* have a custom toString() function. Please remove the function or remove the @${redactedName()} annotations.",
        )
        return
      }
      if (
        declaration.isInstantiableEnum ||
          declaration.isEnumClass ||
          declaration.classKind.isEnumEntry
      ) {
        reporter.reportOnCompat(
          declaration.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${redactedName()} does not support enum classes or entries!",
        )
        return
      }
      if (declaration.isFinal && !(declaration.isDataCompat || declaration.isValueCompat)) {
        reporter.reportOnCompat(
          declaration.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${redactedName()} is only supported on data or value classes!",
        )
        return
      }
      if (declaration.hasRedundantValuePropertyAnnotation(classIsRedacted, anyRedacted, properties)) {
        reporter.reportOnCompat(
          declaration.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${redactedName()} is redundant on value class properties, just annotate the class instead.",
        )
        return
      }
      if (declaration.classKind.isObject) {
        if (redactedSupertype == null) {
          val classAnnotation = classRedactedAnnotations.first().first
          reporter.reportOnCompat(
            classAnnotation.source,
            RedactedDiagnostics.REDACTED_ERROR,
            "@${classAnnotation.toAnnotationClassIdSafe(context.session)?.shortClassName?.asString()} is useless on object classes.",
          )
          return
        } else if (classIsUnRedacted) {
          reporter.reportOnCompat(
            classUnRedactedAnnotations.firstOrNull()?.first?.source,
            RedactedDiagnostics.REDACTED_ERROR,
            "@${unRedactedName()} is useless on object classes.",
          )
          return
        }
      }
      if (classIsRedacted && classIsUnRedacted) {
        reporter.reportOnCompat(
          declaration.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${redactedName()} and @${unRedactedName()} cannot be applied to a single class.",
        )
        return
      }
      if (classIsUnRedacted && redactedSupertype == null) {
        reporter.reportOnCompat(
          declaration.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${unRedactedName()} cannot be applied to a class unless a supertype is marked @${redactedName()}.",
        )
        return
      }
      if (anyUnredacted && (!classIsRedacted && redactedSupertype == null)) {
        reporter.reportOnCompat(
          declaration.source,
          RedactedDiagnostics.REDACTED_ERROR,
          "@${unRedactedName()} should only be applied to properties in a class or a supertype is marked @${redactedName()}.",
        )
        return
      }
      if (!(classIsRedacted xor anyRedacted xor (redactedSupertype != null))) {
        val redactedName =
          redactedProperties.values.firstOrNull()?.second
            ?: classRedactedAnnotations
              .firstOrNull()
              ?.first
              ?.toAnnotationClassIdSafe(context.session)
            ?: redactedSupertype?.redactedClassId
            ?: error("Not possible!")

        val message = buildString {
          appendLine("@${redactedName.shortClassName.asString()} detected on multiple targets:")
          if (classIsRedacted) {
            appendLine("class: '${declaration.nameOrSpecialName.asString()}'")
          }
          if (anyRedacted) {
            appendLine(
              "properties: ${redactedProperties.keys.joinToString(", ") { "'${it.name.asString()}'" }}"
            )
          }
          redactedSupertype?.clazz?.let { appendLine("supertype: ${it.classId}") }
        }

        if (classIsRedacted) {
          reporter.reportOnCompat(
            classRedactedAnnotations.first().first.source,
            RedactedDiagnostics.REDACTED_ERROR,
            message,
          )
        } else {
          // Supertype
          reporter.reportOnCompat(
            redactedSupertype?.ref?.source,
            RedactedDiagnostics.REDACTED_ERROR,
            message,
          )
        }
        for ((_, annotationAndId) in redactedProperties) {
          reporter.reportOnCompat(
            annotationAndId.first.source,
            RedactedDiagnostics.REDACTED_ERROR,
            message,
          )
        }
        return
      }
      // Rest filled in by the IR plugin
    }
  }

  private fun FirNamedFunctionSymbol.isToStringFromAny(session: FirSession): Boolean =
    name == OperatorNameConventions.TO_STRING &&
      dispatchReceiverType != null &&
      !isExtension &&
      valueParameterSymbols.isEmpty() &&
      resolvedReturnType.fullyExpandedType(session).isString

  private fun FirPropertySymbol.redactedAnnotation(
    session: FirSession
  ): Pair<FirAnnotation, ClassId>? = resolvedAnnotationsWithClassIds.firstNotNullResult {
    val classId = it.toAnnotationClassIdSafe(session)
    if (classId != null && classId in session.redactedAnnotations) {
      it to classId
    } else {
      null
    }
  }

  private fun FirPropertySymbol.unredactedAnnotation(
    session: FirSession
  ): Pair<FirAnnotation, ClassId>? = resolvedAnnotationsWithClassIds.firstNotNullResult {
    val classId = it.toAnnotationClassIdSafe(session)
    if (classId != null && classId in session.unRedactedAnnotations) {
      it to classId
    } else {
      null
    }
  }

  /**
   * True if this is a single-property value class with `@Redacted` on its property. That class
   * prints only the one property, so annotating the class does the same thing. Value classes with
   * multiple properties (Kotlin 2.5.0+) can redact properties individually.
   */
  private fun FirClass.hasRedundantValuePropertyAnnotation(
    classIsRedacted: Boolean,
    anyPropertyRedacted: Boolean,
    properties: List<FirPropertySymbol>,
  ): Boolean {
    if (!isValueCompat) return false
    if (classIsRedacted) return false
    if (!anyPropertyRedacted) return false
    val constructorPropertyCount = properties.count { it.fromPrimaryConstructor }
    return constructorPropertyCount == 1
  }

  // Kotlin 2.5.20 moved class flags to FirClassLikeDeclarationStatus.
  private val legacyStatus =
    FirDeclarationStatus::class.java.declaredMethods.associateBy { it.name }

  private val FirClass.isDataCompat: Boolean
    get() = legacyStatus["isData"]?.invoke(symbol.rawClassStatusCompat) as Boolean? ?: status.isData

  private val FirClass.isValueCompat: Boolean
    get() {
      val isValue = legacyStatus["isValue"] ?: return status.isValue
      val flags = symbol.rawClassStatusCompat
      return isValue.invoke(flags) as Boolean ||
        legacyStatus.getValue("isInline").invoke(flags) as Boolean
    }

  private val FirClass.isInstantiableEnum: Boolean
    get() = isEnumClass && !isExpect && !isExternal
}
