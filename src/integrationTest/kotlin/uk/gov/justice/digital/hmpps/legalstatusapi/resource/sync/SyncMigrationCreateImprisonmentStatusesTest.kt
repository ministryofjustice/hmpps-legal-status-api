package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationBulkCreateImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusesRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.withBody
import java.time.LocalDateTime
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem as EntitySourceSystem

class SyncMigrationCreateImprisonmentStatusesTest : IntegrationTestBase() {
  private val prisonNumber = randomValidPrisonNumber()

  @MockitoSpyBean
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @BeforeEach
  fun clearOffenderImprisonmentStatuses() {
    offenderImprisonmentStatusRepository.deleteAll()
    messagingHelper.purgeOutboundEventsQueue()
  }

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
  fun `should replace all Imprisonment Statuses for a prisoner`() {
    // Given
    offenderImprisonmentStatusRepository.saveAllAndFlush(
      listOf(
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
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
          prisonId = "BXI",
          imprisonmentStatus = "TRL",
          source = EntitySourceSystem.DPS,
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now().minusDays(1),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now().minusDays(1),
        ),
      ),
    )
    val originalIds = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber).mapNotNull { it.id }
    // Assert that there are 2 records before we begin
    assertThat(originalIds).hasSize(2)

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
          .dpsIdIsNotOneOf(originalIds)
      }
      .idMapping(2) {
        it.hasNomisBookingId(123456)
          .hasNomisSequenceNumber(2)
          .dpsIdIsNotOneOf(originalIds)
      }
      .idMapping(3) {
        it.hasNomisBookingId(567890)
          .hasNomisSequenceNumber(1)
          .dpsIdIsNotOneOf(originalIds)
      }

    // Assert that there are now 3 records and that their IDs are not the original ones
    val newIds = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber).mapNotNull { it.id }
    assertThat(newIds).hasSize(3)
      .doesNotContainAnyElementsOf(originalIds)
  }

  @Test
  fun `should effectively delete all Imprisonment Statuses for a prisoner given a request containing no Imprisonment Statuses to create`() {
    // Given
    offenderImprisonmentStatusRepository.saveAllAndFlush(
      listOf(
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
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
          prisonId = "BXI",
          imprisonmentStatus = "TRL",
          source = EntitySourceSystem.DPS,
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now().minusDays(1),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now().minusDays(1),
        ),
      ),
    )
    // Assert that there are 2 records before we begin
    assertThat(offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber)).hasSize(2)

    val requestBody = aSyncMigrationImprisonmentStatusesRequest(
      imprisonmentStatuses = emptyList(),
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
      .hasNumberOfCreatedIdMappings(0)

    // Assert that there are now no records
    assertThat(offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber)).isEmpty()
  }

  @Test
  fun `should rollback and return server error given database error midway through`() {
    // Given
    offenderImprisonmentStatusRepository.saveAllAndFlush(
      listOf(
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
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
          prisonId = "BXI",
          imprisonmentStatus = "TRL",
          source = EntitySourceSystem.DPS,
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now().minusDays(1),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now().minusDays(1),
        ),
      ),
    )
    val originalIds = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber).mapNotNull { it.id }
    // Assert that there are 2 records before we begin
    assertThat(originalIds).hasSize(2)

    val requestBody = aSyncMigrationImprisonmentStatusesRequest(
      imprisonmentStatuses = listOf(
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 1),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 2),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 567890, nomisSequenceNumber = 1),
      ),
    )

    doAnswer {
      (it.arguments[0] as OffenderImprisonmentStatusEntity).apply {
        id = UUID.randomUUID()
      }
    }
      .doThrow(DataIntegrityViolationException("Some database error when writing a record"))
      .`when`(offenderImprisonmentStatusRepository).save(any())

    // When
    val response = webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .exchange()
      .expectStatus()
      .is5xxServerError
      .returnResult<ErrorResponse>()

    // Then
    val actual = response.responseBody.blockFirst()
    assertThat(actual)
      .hasStatus(500)
      .hasUserMessage("Unexpected error")
      .hasDeveloperMessageContaining("SyncMigrationBulkCreateException: ")

    // Assert that the original records are still there
    val idsNow = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber).mapNotNull { it.id }
    // Assert that there are 2 records before we begin
    assertThat(idsNow).containsExactlyElementsOf(originalIds)
  }

  @Test
  fun `should return bad request and replace nothing given unknown Imprisonment Status value`() {
    // Given
    offenderImprisonmentStatusRepository.saveAllAndFlush(
      listOf(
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
        anOffenderImprisonmentStatusEntity(
          prisonNumber = prisonNumber,
          prisonId = "BXI",
          imprisonmentStatus = "TRL",
          source = EntitySourceSystem.DPS,
        ).withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now().minusDays(1),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now().minusDays(1),
        ),
      ),
    )
    val originalIds = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber).mapNotNull { it.id }
    // Assert that there are 2 records before we begin
    assertThat(originalIds).hasSize(2)

    val requestBody = aSyncMigrationImprisonmentStatusesRequest(
      imprisonmentStatuses = listOf(
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 1, status = "NOT_A_STATUS"),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 2, status = "SENT03"),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 567890, nomisSequenceNumber = 1, status = "ANOTHER_INVALID_STATUS"),
      ),
    )

    // When
    val response = webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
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
      .hasUserMessage(
        "Validation failures: \n" +
          "imprisonmentStatuses[0].status must be a valid NOMIS Imprisonment Status value\n" +
          "imprisonmentStatuses[2].status must be a valid NOMIS Imprisonment Status value\n",
      )
      .hasDeveloperMessage(
        "400 BAD_REQUEST Validation failures: \n" +
          "imprisonmentStatuses[0].status must be a valid NOMIS Imprisonment Status value\n" +
          "imprisonmentStatuses[2].status must be a valid NOMIS Imprisonment Status value\n",
      )

    // Assert that the original records are still there
    val idsNow = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber).mapNotNull { it.id }
    // Assert that there are 2 records before we begin
    assertThat(idsNow).containsExactlyElementsOf(originalIds)
  }

  @Test
  fun `should not publish any domain event given Imprisonment Statuses are created by migration`() {
    // Given
    val requestBody = aSyncMigrationImprisonmentStatusesRequest(
      imprisonmentStatuses = listOf(
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 1),
        aSyncMigrationImprisonmentStatusRequest(nomisBookingId = 123456, nomisSequenceNumber = 2),
      ),
    )

    // When
    webTestClient.post()
      .uri(SYNC_MIGRATION_CREATE_IMPRISONMENT_STATUSES_URI_TEMPLATE, prisonNumber)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .exchange()
      .expectStatus()
      .isCreated

    // Then
    assertThat(offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber)).hasSize(2)
    messagingHelper.assertNoOutboundEventsPublished()
  }
}
