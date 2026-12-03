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
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem as EntitySourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

class SyncGetImprisonmentStatusTest : IntegrationTestBase() {
  private val imprisonmentStatusId = UUID.randomUUID()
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
      .uri(SYNC_GET_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_GET_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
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
  fun `should return bad request given malformed imprisonment status id`() {
    // Given
    val malformedImprisonmentStatusId = "not-a-uuid"

    // When
    val response = webTestClient.get()
      .uri(SYNC_GET_IMPRISONMENT_STATUS_URI_TEMPLATE, malformedImprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isBadRequest
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(400)
      .hasUserMessageContaining("java.util.UUID")
  }

  @Test
  fun `should return not found given imprisonment status with the specified id does not exist`() {
    // Given
    val notFoundImprisonmentStatusId = UUID.randomUUID()

    // When
    val response = webTestClient.get()
      .uri(SYNC_GET_IMPRISONMENT_STATUS_URI_TEMPLATE, notFoundImprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isNotFound
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(404)
//      .hasUserMessageContaining("java.util.UUID")

    println(actual)
  }

  @Test
  fun `should return Imprisonment Status given bearer token with required role`() {
    // Given
    val imprisonmentStatusId = offenderImprisonmentStatusRepository.saveAndFlush(
      anOffenderImprisonmentStatusEntity(
        prisonNumber = prisonNumber,
        prisonId = "BXI",
        imprisonmentStatus = "SENT03",
        source = EntitySourceSystem.DPS,
      ).withHistoricAuditValues(
        createdBy = "AUSER",
        createdAt = LocalDateTime.now(),
        updatedBy = "AUSER",
        updatedAt = LocalDateTime.now(),
      ),
    ).id!!

    // When
    val response = webTestClient.get()
      .uri(SYNC_GET_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isOk
      .returnResult<ImprisonmentStatusResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasId(imprisonmentStatusId)
      .isForPrisonNumber(prisonNumber)
      .hasPrisonId("BXI")
      .hasStatus("SENT03")
      .hasSource(ApiSourceSystem.DPS)
  }
}
