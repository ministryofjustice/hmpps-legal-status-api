package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.junit.jupiter.api.Test
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationBulkCreateImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusesRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.withBody

class SyncMigrationCreateImprisonmentStatusesTest : IntegrationTestBase() {
  private val prisonNumber = randomValidPrisonNumber()

  @Test
  fun `should return unauthorized given no bearer token`() {
    // Given
    val requestBody = aSyncMigrationImprisonmentStatusesRequest()

    // When
    webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .withBody(requestBody)
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `should return forbidden given bearer token without required role`() {
    // Given
    val requestBody = aSyncMigrationImprisonmentStatusesRequest()

    // When
    val response = webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .withBody(requestBody)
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
    // Given
    val requestBody = aSyncMigrationImprisonmentStatusesRequest()

    // When
    val response = webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .withBody(requestBody)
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
    val requestBody = aSyncMigrationImprisonmentStatusesRequest()

    // Given
    val malformedPrisonNumber = "not-a-prn"

    // When
    val response = webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, malformedPrisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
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
  fun `should return SyncMigrationBulkCreateImprisonmentStatusesResponse given bearer token with required role`() {
    // Given
    val requestBody = aSyncMigrationImprisonmentStatusesRequest(
      imprisonmentStatuses = listOf(
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 1),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 2),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 567890, nomisSequenceNumber = 1),
      ),
    )

    // When
    val response = webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .exchange()
      .expectStatus()
      .isCreated
      .returnResult<SyncMigrationBulkCreateImprisonmentStatusesResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasNumberOfCreatedIdMappings(3)
      .idMapping(1) {
        it.hasNomisBookingId(123456)
          .hasNomisSequenceNumber(1)
      }
      .idMapping(2) {
        it.hasNomisBookingId(123456)
          .hasNomisSequenceNumber(2)
      }
      .idMapping(3) {
        it.hasNomisBookingId(567890)
          .hasNomisSequenceNumber(1)
      }
  }
}
