package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.test.web.reactive.server.expectBodyList
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat

class SyncMigrationGetImprisonmentStatusesTest : IntegrationTestBase() {
  private val prisonNumber = randomValidPrisonNumber()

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
  fun `should return forbidden given bearer token with read only sync role`() {
    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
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
    // When
    val response = webTestClient.get()
      .uri(SYNC_MIGRATION_GET_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .exchange()
      .expectStatus()
      .isOk
      .expectBodyList<ImprisonmentStatusResponse>()
      .returnResult()

    // Then
    val actual = response.responseBody!!
    assertThat(actual).hasSize(2)
    actual.forEach { assertThat(it).isForPrisonNumber(prisonNumber) }
  }
}
