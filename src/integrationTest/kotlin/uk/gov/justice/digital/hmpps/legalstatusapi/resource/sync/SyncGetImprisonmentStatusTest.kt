package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.Test
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.util.UUID

class SyncGetImprisonmentStatusTest : IntegrationTestBase() {
  private val imprisonmentStatusId = UUID.randomUUID()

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
  fun `should return forbidden given bearer token with read only sync role`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_GET_IMPRISONMENT_STATUS_URI_TEMPLATE, imprisonmentStatusId)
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
  fun `should return Imprisonment Status given bearer token with required role`() {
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
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("BXI")
      .hasStatus("SENT03")
      .hasSource(SourceSystem.DPS)
  }
}
