package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncUpdateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.withBody
import java.time.LocalDateTime
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat as assertThatObject
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat as assertThatEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

class SyncUpdateImprisonmentStatusTest : IntegrationTestBase() {
  private val imprisonmentStatusId = UUID.randomUUID()

  @Autowired
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @BeforeEach
  fun clearOffenderImprisonmentStatuses() {
    offenderImprisonmentStatusRepository.deleteAll()
  }

  @Test
  fun `should return unauthorized given no bearer token`() {
    // Given
    val requestBody = aSyncUpdateImprisonmentStatusRequest()

    // When
    webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // Given
    val requestBody = aSyncUpdateImprisonmentStatusRequest()

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_SOME_OTHER_ROLE")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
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
    // Given
    val requestBody = aSyncUpdateImprisonmentStatusRequest()

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RO")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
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
    val requestBody = aSyncUpdateImprisonmentStatusRequest()

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, malformedImprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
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
  fun `should return bad request given invalid request body`() {
    // Given
    val requestBody = aSyncUpdateImprisonmentStatusRequest(
      prisonNumber = "A malformed prison number",
      prisonId = "A malformed prison ID",
    )

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isBadRequest
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(400)
      .hasUserMessageContaining("Validation failures")
      .hasDeveloperMessageContaining("400 BAD_REQUEST Validation failures")
  }

  @Test
  fun `should return not found given imprisonment status with the specified id does not exist`() {
    // Given
    val requestBody = aSyncUpdateImprisonmentStatusRequest()

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isNotFound
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual).hasStatus(404)
    assertThatObject(offenderImprisonmentStatusRepository.count()).isZero()
  }

  @Test
  fun `should return bad request and not change the record given unknown Imprisonment Status value`() {
    // Given
    val existing = anExistingImprisonmentStatus()
    val requestBody = aSyncUpdateImprisonmentStatusRequest(status = "NOT_A_STATUS")

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, existing.id)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isBadRequest
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(400)
      .hasUserMessage("Validation failure: Unknown Imprisonment Status [NOT_A_STATUS]. Status must be a valid NOMIS Imprisonment Status value")

    val saved = offenderImprisonmentStatusRepository.findById(existing.id!!).orElseThrow()
    assertThatEntity(saved)
      .isForPrisonNumber("A1234BC")
      .hasImprisonmentStatus("RX")
      .hasComment("Old comment")
      .wasUpdatedBy("OLD_UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-01-11T10:45:00"))
  }

  @Test
  fun `should replace and return updated Imprisonment Status given bearer token with required role`() {
    // Given
    val existing = anExistingImprisonmentStatus()
    val requestBody = aSyncUpdateImprisonmentStatusRequest(
      prisonNumber = "B5678CD",
      prisonId = "MDI",
      status = "SENT03",
      comment = "New comment",
      createdBy = "CREATOR",
      createdAt = LocalDateTime.parse("2026-07-15T09:30:00.123456"),
      updatedBy = "UPDATER",
      updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
    )

    // When
    val response = webTestClient.put()
      .uri(SYNC_UPDATE_IMPRISONMENT_STATUS_URI_TEMPLATE, existing.id)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isOk
      .returnResult<ImprisonmentStatusResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasId(existing.id!!)
      .isForPrisonNumber("B5678CD")
      .hasPrisonId("MDI")
      .hasStatus("SENT03")
      .hasSource(ApiSourceSystem.DPS)
      .hasComment("New comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00.123456"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))

    val saved = offenderImprisonmentStatusRepository.findById(existing.id!!).orElseThrow()
    assertThatEntity(saved)
      .isForPrisonNumber("B5678CD")
      .hasPrisonId("MDI")
      .hasImprisonmentStatus("SENT03")
      .hasSource(SourceSystem.DPS)
      .hasComment("New comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00.123456"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    assertThatObject(offenderImprisonmentStatusRepository.count()).isOne()
  }

  private fun anExistingImprisonmentStatus() = offenderImprisonmentStatusRepository.saveAndFlush(
    anOffenderImprisonmentStatusEntity(
      prisonNumber = "A1234BC",
      prisonId = "BXI",
      imprisonmentStatus = "RX",
      source = SourceSystem.DPS,
      comment = "Old comment",
    ).withHistoricAuditValues(
      createdAt = LocalDateTime.parse("2026-01-10T09:30:00"),
      createdBy = "OLD_CREATOR",
      updatedAt = LocalDateTime.parse("2026-01-11T10:45:00"),
      updatedBy = "OLD_UPDATER",
    ),
  )
}
