package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.time.LocalDateTime
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem as EntitySourceSystem

class SyncDeleteImprisonmentStatusTest : IntegrationTestBase() {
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
    webTestClient.delete()
      .uri(SYNC_DELETE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // When
    val response = webTestClient.delete()
      .uri(SYNC_DELETE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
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
  fun `should return forbidden given bearer token with read only sync role`() {
    // When
    val response = webTestClient.delete()
      .uri(SYNC_DELETE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RO")))
      .exchange()
      .expectStatus()
      .isForbidden
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(403)
      .hasUserMessage("Forbidden: Access Denied")
  }

  @Test
  fun `should return bad request given malformed imprisonment status id`() {
    // Given
    val malformedImprisonmentStatusId = "not-a-uuid"

    // When
    val response = webTestClient.delete()
      .uri(SYNC_DELETE_IMPRISONMENT_STATUS_URI_TEMPLATE, malformedImprisonmentStatusId)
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
  fun `should return No Content given bearer token with required role and imprisonment status with the specified id exists`() {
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
    webTestClient.delete()
      .uri(SYNC_DELETE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isNoContent

    // Then
    val entity = offenderImprisonmentStatusRepository.findById(imprisonmentStatusId)
    assertTrue(entity.isEmpty)
  }

  @Test
  fun `should return not found given imprisonment status with the specified id does not exist`() {
    // Given
    val notFoundImprisonmentStatusId = UUID.randomUUID()

    // When
    val response = webTestClient.get()
      .uri(SYNC_DELETE_IMPRISONMENT_STATUS_URI_TEMPLATE, notFoundImprisonmentStatusId)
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
