import org.jlleitschuh.gradle.ktlint.tasks.KtLintCheckTask
import org.jlleitschuh.gradle.ktlint.tasks.KtLintFormatTask
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
  id("uk.gov.justice.hmpps.gradle-spring-boot") version "11.1.5"
  kotlin("plugin.spring") version "2.5.0"
  kotlin("plugin.jpa") version "2.5.0"

  id("org.openapi.generator") version "7.28.0"

  id("name.remal.integration-tests") version "5.0.10"
  `java-test-fixtures`
}

val buildDirectory: Directory = layout.buildDirectory.get()

val postgresqlVersion = "42.7.15"
val kotlinLoggingVersion = "3.0.5"
val testContainersVersion = "2.0.5"
val springdocOpenapiVersion = "3.3.0"
val hmppsKotlinSpringBootStarterVersion = "3.1.0"
val awaitilityVersion = "4.4.1"
val swaggerParserVersion = "2.1.49"
val wiremockVersion = "3.13.3"
val hmppsSqsStarterVersion = "7.7.0"
val sentryVersion = "8.69.0"

dependencies {
  implementation("uk.gov.justice.service.hmpps:hmpps-kotlin-spring-boot-starter:$hmppsKotlinSpringBootStarterVersion")
  implementation("uk.gov.justice.service.hmpps:hmpps-sqs-spring-boot-starter:$hmppsSqsStarterVersion")
  implementation("org.springframework.boot:spring-boot-starter-webflux")
  implementation("org.springframework.boot:spring-boot-starter-webclient")
  implementation("org.springframework.boot:spring-boot-starter-cache")
  implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:$springdocOpenapiVersion")

  implementation("org.springframework.boot:spring-boot-starter-data-jpa")
  implementation("org.springframework.boot:spring-boot-starter-flyway")

  implementation("io.github.microutils:kotlin-logging:$kotlinLoggingVersion")

  implementation("io.sentry:sentry-spring-boot-4:$sentryVersion")

  runtimeOnly("org.flywaydb:flyway-database-postgresql")
  runtimeOnly("org.postgresql:postgresql:$postgresqlVersion")

  // Integration test dependencies
  integrationTestImplementation("uk.gov.justice.service.hmpps:hmpps-kotlin-spring-boot-starter-test:$hmppsKotlinSpringBootStarterVersion")
  integrationTestImplementation("org.springframework.boot:spring-boot-starter-webflux-test")
  integrationTestImplementation("org.awaitility:awaitility-kotlin:$awaitilityVersion")
  integrationTestImplementation("org.wiremock:wiremock-standalone:$wiremockVersion")
  integrationTestImplementation("org.testcontainers:testcontainers-postgresql:$testContainersVersion")
  integrationTestImplementation("io.swagger.parser.v3:swagger-parser:$swaggerParserVersion") {
    exclude(group = "io.swagger.core.v3")
  }

  // Test fixtures dependencies
  testFixturesImplementation("org.assertj:assertj-core")
  testFixturesImplementation("org.springframework.boot:spring-boot-starter-test")
  testFixturesImplementation("io.projectreactor:reactor-core")
  testFixturesImplementation("tools.jackson.module:jackson-module-kotlin")
}

kotlin {
  jvmToolchain(25)
}

tasks {
  withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25
  }
}

tasks.named<Jar>("jar") {
  enabled = true
}

tasks.register<Test>("initialiseDatabase") {
  val integrationTest = tasks.named<Test>("integrationTest").get()
  testClassesDirs = integrationTest.testClassesDirs
  classpath = integrationTest.classpath
  include("**/InitialiseDatabase.class")
  onlyIf { gradle.startParameter.taskNames.contains("initialiseDatabase") }
}

tasks.named("check") {
  dependsOn("integrationTest")
}

tasks.named<Test>("integrationTest") {
  dependsOn("copyAgent")
}

// ADR-0007: run all tests in the same time zone as the runtime (Europe/London), not the time zone of the build machine
tasks.withType<Test> {
  systemProperty("user.timezone", "Europe/London")
}

// Properties for all instances of the OpenAPI code generation task. Tasks for specific swagger specs can override and add properties as necessary
tasks.withType(GenerateTask::class) {
  dependsOn("processResources")
  group = "openapi tools"
  validateSpec.set(true)
  generatorName.set("kotlin-spring")
  outputDir.set("$buildDirectory/generated")
  configOptions.set(
    mapOf(
      "dateLibrary" to "java8",
      "serializationLibrary" to "jackson",
      "useBeanValidation" to "true",
      "useSpringBoot4" to "true",
      "useJackson3" to "true",
      "openApiNullable" to "false",
      "enumPropertyNaming" to "UPPERCASE",
    ),
  )
  globalProperties.set(
    mapOf(
      "models" to "",
    ),
  )
  typeMappings.set(
    mapOf(
      "DateTime" to "LocalDateTime",
    ),
  )
}

tasks.register<GenerateTask>("buildLegalStatusApiModel") {
  description = "Generate model from Legal Status API definition"
  inputSpec.set("$projectDir/src/main/resources/static/openapi/legal-status-api.yml")
  modelPackage.set("uk.gov.justice.digital.hmpps.legalstatusapi.resource.model")
}

tasks.register<GenerateTask>("buildManageOffencesApiModel") {
  description = "Generate model from Manage Offences API definition"
  inputSpec.set("$projectDir/src/main/resources/static/openapi/manage-offences-api-2026-10-15.json")
  modelPackage.set("uk.gov.justice.digital.hmpps.manageoffences.resource.model")
}

tasks.register<GenerateTask>("buildRemandAndSentencingApiModel") {
  description = "Generate model from Remand and Sentencing API definition"
  inputSpec.set("$projectDir/src/main/resources/static/openapi/remand-and-sentencing-api-2026-11-12.json")
  modelPackage.set("uk.gov.justice.digital.hmpps.remandandsentencing.resource.model")
}

tasks.register<GenerateTask>("buildPrisonerSearchApiModel") {
  description = "Generate model from Prisoner Search API definition"
  inputSpec.set("$projectDir/src/main/resources/static/openapi/prisoner-search-api-2026-10-13.json")
  modelPackage.set("uk.gov.justice.digital.hmpps.prisonersearch.resource.model")
  globalProperties.set(
    mapOf(
      "models" to "Prisoner, PersonalCareNeed, Language, PrisonerAlias, PrisonerAlert, MainOffence, Offence, CurrentIncentive, IncentiveLevel, BodyPartDetail, Address, EmailAddress, PhoneNumber, Identifier",
    ),
  )
}

tasks.register<GenerateTask>("buildPersonLocationApiModel") {
  description = "Generate model from Person Location API definition"
  inputSpec.set("$projectDir/src/main/resources/static/openapi/person-location-api-2026-11-04.json")
  modelPackage.set("uk.gov.justice.digital.hmpps.personlocation.resource.model")
  globalProperties.set(
    mapOf(
      // Only the models used by the periods-of-custody endpoints. The spec's polymorphic sync models are not needed.
      "models" to "PeriodOfCustody, PeriodsOfCustody, CodedDescription, PreviousPeriod, ErrorResponse",
    ),
  )
}

tasks {
  withType<KtLintCheckTask> {
    // We must declare the dependency here, even if we're not going to be linting the model
    mustRunAfter("buildLegalStatusApiModel", "buildManageOffencesApiModel", "buildRemandAndSentencingApiModel", "buildPrisonerSearchApiModel", "buildPersonLocationApiModel")
  }
  withType<KtLintFormatTask> {
    // We must declare the dependency here, even if we're not going to be linting the model
    mustRunAfter("buildLegalStatusApiModel", "buildManageOffencesApiModel", "buildRemandAndSentencingApiModel", "buildPrisonerSearchApiModel", "buildPersonLocationApiModel")
  }
}

tasks.named("compileKotlin") {
  dependsOn("buildLegalStatusApiModel", "buildManageOffencesApiModel", "buildRemandAndSentencingApiModel", "buildPrisonerSearchApiModel", "buildPersonLocationApiModel")
}

tasks.named("test") {
  dependsOn("copyAgent")
}

kotlin {
  sourceSets["main"].apply {
    kotlin.srcDir("$buildDirectory/generated/src/main/kotlin")
  }
}

// Exclude generated code from linting
ktlint {
  filter {
    exclude { projectDir.toURI().relativize(it.file.toURI()).path.contains("/generated/") }
  }
}
