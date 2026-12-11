package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.time.LocalDateTime

class SyncMigrationGetLatestImprisonmentStatusTest : IntegrationTestBase() {
  private val prisonNumber = randomValidPrisonNumber()

  @Autowired
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @BeforeEach
  fun clearOffenderImprisonmentStatuses() {
    offenderImprisonmentStatusRepository.deleteAll()
  }

  @Test
  fun `should return unauthorized given no bearer token`() {
    // When
    webTestClient.get()
      .uri(SYNC_MIGRATION_GET_LATEST_IMPRISONMENT_STATUS_URI_TEMPLATE, prisonNumber)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_LATEST_IMPRISONMENT_STATUS_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_SOME_OTHER_ROLE")))
      .exchange()
      .expectStatus()
      .isForbidden
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(403)
      .hasUserMessage("Forbidden: Access Denied")
      .hasDeveloperMessage("Access Denied")
  }

  @Test
  fun `should return bad request given malformed prison number`() {
    // Given
    val malformedPrisonNumber = "not-a-prn"

    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_LATEST_IMPRISONMENT_STATUS_URI_TEMPLATE, malformedPrisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isBadRequest
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(400)
      .hasUserMessageContaining("Validation failure")
  }

  @Test
  fun `should return latest Imprisonment Status for prisoner given bearer token with required role`() {
    // Given
    offenderImprisonmentStatusRepository.saveAllAndFlush(
      listOf(
        // same prisoner, older date
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
          prisonId = "BXI",
          imprisonmentStatus = "SENT03",
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now().minusMinutes(2),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now().minusMinutes(2),
        ),
        // same prisoner, newer date
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
          prisonId = "MDI",
          imprisonmentStatus = "TRL",
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now().minusMinutes(1),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now().minusMinutes(1),
        ),
        // different prisoner, latest date
        anOffenderImprisonmentStatusEntity(
          prisonNumber = "different",
          prisonId = "LFI",
          imprisonmentStatus = "AFIXED",
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now(),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now(),
        ),
      ),
    )

    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_LATEST_IMPRISONMENT_STATUS_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isOk
      .returnResult<ImprisonmentStatusResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .isForPrisonNumber(prisonNumber)
      .hasPrisonId("MDI")
      .hasStatus("TRL")
  }

  @Test
  fun `should return not found given no imprisonment status for the specified prisoner exists`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_LATEST_IMPRISONMENT_STATUS_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isNotFound
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(404)
  }
}
