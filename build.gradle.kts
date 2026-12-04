// Copyright (C) 2026 Zac Sweers
// SPDX-License-Identifier: Apache-2.0
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import kotlinx.validation.ExperimentalBCVApi
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinBasePlugin
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootPlugin
import org.jetbrains.kotlin.gradle.targets.js.npm.NpmExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

buildscript {
  dependencies {
    // Include our included build
    classpath("dev.zacsweers.redacted:redacted-compiler-plugin-gradle")
  }
}

plugins {
  alias(libs.plugins.kotlin.jvm) apply false
  alias(libs.plugins.kotlin.multiplatform) apply false
  alias(libs.plugins.dokka)
  alias(libs.plugins.mavenPublish) apply false
  alias(libs.plugins.binaryCompatibilityValidator)
  alias(libs.plugins.buildConfig) apply false
}

apiValidation {
  ignoredProjects += listOf("sample", "sample-jvm")
  @OptIn(ExperimentalBCVApi::class)
  klib {
    // This is only really possible to run on macOS
    //    strictValidation = true
    enabled = true
  }
}

dokka {
  dokkaPublications.html {
    outputDirectory.set(rootDir.resolve("docs/api/1.x"))
    includes.from(project.layout.projectDirectory.file("README.md"))
  }
}

subprojects {
  group = project.property("GROUP") as String
  version = project.property("VERSION_NAME") as String

  pluginManager.withPlugin("java") {
    configure<JavaPluginExtension> {
      toolchain { languageVersion.set(libs.versions.jdk.map(JavaLanguageVersion::of)) }
    }
    tasks.withType<JavaCompile>().configureEach {
      options.release.set(libs.versions.jvmTarget.map(String::toInt))
    }
  }

  plugins.withType<KotlinBasePlugin> {
    project.tasks.withType<KotlinCompilationTask<*>>().configureEach {
      compilerOptions {
        progressiveMode.set(true)
        if (this is KotlinJvmCompilerOptions) {
          if (project.name != "sample") {
            jvmTarget.set(libs.versions.jvmTarget.map(JvmTarget::fromTarget))
          }
          jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
        }
      }
    }
    if ("sample" !in project.path) {
      configure<KotlinProjectExtension> { explicitApi() }
    }
  }

  pluginManager.withPlugin("org.jetbrains.dokka") {
    configure<DokkaExtension> {
      basePublicationsDirectory.set(layout.buildDirectory.dir("dokkaDir"))
      dokkaSourceSets.configureEach {
        skipDeprecated.set(true)
        documentedVisibilities.add(VisibilityModifier.Public)

        sourceLink {
          localDirectory.set(layout.projectDirectory.dir("src"))
          val relPath = rootProject.projectDir.toPath().relativize(projectDir.toPath())
          remoteUrl(
            providers.gradleProperty("POM_SCM_URL").map { scmUrl ->
              "$scmUrl/tree/main/$relPath/src"
            }
          )
          remoteLineSuffix.set("#L")
        }
      }
    }
  }

  plugins.withId("com.vanniktech.maven.publish") {
    configure<MavenPublishBaseExtension> { publishToMavenCentral(automaticRelease = true) }

    // configuration required to produce unique META-INF/*.kotlin_module file names
    tasks.withType<KotlinCompile>().configureEach {
      compilerOptions { moduleName.set(project.property("POM_ARTIFACT_ID") as String) }
    }
  }
}

dependencies { dokka(project(":redacted-compiler-plugin-annotations")) }

// Force patched versions of transitive npm dependencies from the Kotlin/JS test toolchain (karma,
// mocha, webpack). Dependabot and `npm audit` flag these in kotlin-js-store/package-lock.json. Keys
// with a `@major` suffix only override that major line so other dependents keep their compatible
// version.
// diff 7.x, glob 10.x, minimatch 9.x, and serialize-javascript 6.x have no patched release, so they
// move to the next patched major.
plugins.withType<NodeJsRootPlugin> {
  configure<NpmExtension> {
    override("body-parser@1", "^1.20.9")
    override("body-parser@2", "^2.4.0")
    override("brace-expansion@1", "^1.1.21")
    override("brace-expansion@2", "^2.1.7")
    override("compression", "^1.8.2")
    override("cross-spawn", "^7.1.0")
    override("diff@7", "^8.0.3")
    override("engine.io", "^6.6.7")
    override("fast-uri", "^3.1.9")
    override("flatted", "^3.4.2")
    override("follow-redirects", "^1.15.12")
    override("glob@10", "^14.0.6")
    override("http-proxy-middleware", "^4.2.1")
    override("js-yaml", "^4.3.2")
    override("launch-editor", "^2.14.2")
    override("lodash", "^4.17.24")
    override("minimatch@9", "^11.0.8")
    override("picomatch@2", "^2.3.2")
    override("proxy-addr", "^2.0.8")
    override("qs", "^6.16.1")
    override("serialize-javascript", "^7.1.3")
    override("shell-quote", "^1.11.0")
    override("socket.io-parser", "^4.2.7")
    override("source-map-js", "^1.2.2")
    override("terser", "^5.51.3")
    override("tmp", "^0.2.6")
    override("ua-parser-js@0", "^0.7.33")
    override("webpack-dev-middleware", "^8.3.0")
    override("ws@8", "^8.21.0")
  }
}
