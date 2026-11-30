package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.Test
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncUpdateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.withBody
import java.util.UUID

class SyncUpdateImprisonmentStatusTest : IntegrationTestBase() {
  private val imprisonmentStatusId = UUID.randomUUID()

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
  fun `should return updated Imprisonment Status given bearer token with required role`() {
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
      .isOk
      .returnResult<ImprisonmentStatusResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasId(imprisonmentStatusId)
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("BXI")
      .hasStatus("SENT03")
      .hasSource(SourceSystem.DPS)
  }
}
