package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import org.assertj.core.api.Assertions.assertThat
import org.awaitility.kotlin.await
import org.awaitility.kotlin.matches
import org.awaitility.kotlin.untilCallTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.MessageSource
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.aValidImprisonmentStatusCreatedAdditionalInformation
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ErrorResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.withBody
import java.time.LocalDateTime
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat as assertThatEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.assertThat as assertThatEvent
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

class SyncCreateImprisonmentStatusTest : IntegrationTestBase() {

  @Autowired
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @BeforeEach
  fun clearOffenderImprisonmentStatuses() {
    offenderImprisonmentStatusRepository.deleteAll()
    messagingHelper.purgeOutboundEventsQueue()
  }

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
      .hasUserMessage(
        """
        |Validation failures: 
        |prisonId must match "^[A-Z]{3,6}$"
        |prisonNumber must match "^[A-Z]\d{4}[A-Z]{2}$"
        |
        """.trimMargin(),
      )
      .hasDeveloperMessage(
        """
        |400 BAD_REQUEST Validation failures: 
        |prisonId must match "^[A-Z]{3,6}$"
        |prisonNumber must match "^[A-Z]\d{4}[A-Z]{2}$"
        |
        """.trimMargin(),
      )
  }

  @Test
  fun `should return bad request and save nothing given unknown Imprisonment Status value`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest(status = "NOT_A_STATUS")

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
      .hasUserMessage("Validation failure: status must be a valid NOMIS Imprisonment Status value")
    assertThat(offenderImprisonmentStatusRepository.count()).isZero()
    messagingHelper.assertNoOutboundEventsPublished()
  }

  @Test
  fun `should save and return created Imprisonment Status`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest(
      prisonNumber = "A1234BC",
      prisonId = "BXI",
      status = "SENT03",
      comment = "A comment",
      createdBy = "CREATOR",
      createdAt = LocalDateTime.parse("2026-07-15T09:30:00.123456"),
      updatedBy = "UPDATER",
      updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
    )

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
    val actual = response.responseBody.blockFirst()!!
    assertThat(actual)
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("BXI")
      .hasStatus("SENT03")
      .hasSource(ApiSourceSystem.LEGACY)
      .hasComment("A comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00.123456"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))

    val saved = offenderImprisonmentStatusRepository.findById(actual.id).orElse(null)
    assertThatEntity(saved)
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("BXI")
      .hasImprisonmentStatus("SENT03")
      .hasSource(SourceSystem.LEGACY)
      .hasComment("A comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00.123456"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    assertThat(offenderImprisonmentStatusRepository.count()).isOne()
  }

  @Test
  fun `should save and return created Imprisonment Status given prisoner is in the ghost prison ID`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest(
      prisonNumber = "A1234BC",
      prisonId = "ZZGHI",
      status = "SENT03",
      comment = "A comment",
      createdBy = "CREATOR",
      createdAt = LocalDateTime.parse("2026-07-15T09:30:00.123456"),
      updatedBy = "UPDATER",
      updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
    )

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
    val actual = response.responseBody.blockFirst()!!
    assertThat(actual)
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("ZZGHI")
      .hasStatus("SENT03")
      .hasSource(ApiSourceSystem.LEGACY)
      .hasComment("A comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00.123456"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))

    val saved = offenderImprisonmentStatusRepository.findById(actual.id).orElse(null)
    assertThatEntity(saved)
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("ZZGHI")
      .hasImprisonmentStatus("SENT03")
      .hasSource(SourceSystem.LEGACY)
      .hasComment("A comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00.123456"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    assertThat(offenderImprisonmentStatusRepository.count()).isOne()
  }

  @Test
  fun `should publish imprisonment-status created domain event with source NOMIS after the record is saved`() {
    // Given
    val requestBody = aSyncCreateImprisonmentStatusRequest(prisonNumber = "A1234BC", status = "SENT03")

    // When
    val created = webTestClient.post()
      .uri(SYNC_CREATE_IMPRISONMENT_STATUS_URI_TEMPLATE)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__SYNC__RW")))
      .withBody(requestBody)
      .contentType(APPLICATION_JSON)
      .exchange()
      .expectStatus()
      .isCreated
      .returnResult<ImprisonmentStatusResponse>()
      .responseBody.blockFirst()!!

    // Then
    await untilCallTo { messagingHelper.messagesOnOutboundEventsQueue() } matches { it == 1 }
    assertThatEvent(messagingHelper.receiveOutboundEvents().single().event)
      .hasEventType(EventType.IMPRISONMENT_STATUS_CREATED)
      .isForPrisonNumber("A1234BC")
      .hasDetailUrl("http://localhost:8081/imprisonment-status/${created.id}")
      .hasAdditionalInformation(
        aValidImprisonmentStatusCreatedAdditionalInformation(imprisonmentStatusId = created.id, source = MessageSource.NOMIS),
      )
  }
}
