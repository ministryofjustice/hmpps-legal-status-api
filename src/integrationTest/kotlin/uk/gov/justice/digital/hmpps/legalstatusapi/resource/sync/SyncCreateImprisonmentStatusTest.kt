package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.Test
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.withBody

class SyncCreateImprisonmentStatusTest : IntegrationTestBase() {
  @Test
  fun `should return unauthorized given no bearer token`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest()

    // When
    webTestClient.post()
      .uri(SYNC_CREATE_IMPRISONMENT_STATUS_URI_TEMPLATE)
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest()

    // When
    val response = webTestClient.post()
      .uri(SYNC_CREATE_IMPRISONMENT_STATUS_URI_TEMPLATE)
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
  fun `should return bad request given invalid request body`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest(
      prisonNumber = "A malformed prison number",
      prisonId = "A malformed prison ID",
    )

    // When
    val response = webTestClient.post()
      .uri(SYNC_CREATE_IMPRISONMENT_STATUS_URI_TEMPLATE)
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
  fun `should return created Imprisonment Status`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest()

    // When
    val response = webTestClient.post()
      .uri(SYNC_CREATE_IMPRISONMENT_STATUS_URI_TEMPLATE)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isCreated
      .returnResult<ImprisonmentStatusResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .isForPrisonNumber("A1234BC")
  }
}
