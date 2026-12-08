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
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.time.LocalDateTime

class SyncMigrationGetImprisonmentStatusesTest : IntegrationTestBase() {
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
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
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
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, malformedPrisonNumber)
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
  fun `should return Imprisonment Statuses given bearer token with required role`() {
    // Given
    offenderImprisonmentStatusRepository.saveAllAndFlush(
      listOf(
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now(),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now(),
        ),
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now(),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now(),
        ),
        anOffenderImprisonmentStatusEntity(
          prisonNumber = "different",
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
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isOk
      .returnResult<ImprisonmentStatusesResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasNumberOfImprisonmentStatuses(2)
      .allImprisonmentStatuses {
        it.isForPrisonNumber(prisonNumber)
      }
  }

  @Test
  fun `should return an empty list of Imprisonment Statuses given no statuses matching prison id`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isOk
      .returnResult<ImprisonmentStatusesResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasNumberOfImprisonmentStatuses(0)
  }
}
