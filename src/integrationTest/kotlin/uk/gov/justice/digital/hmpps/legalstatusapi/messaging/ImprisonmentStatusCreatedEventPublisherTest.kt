package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import org.assertj.core.api.Assertions.assertThat
import org.awaitility.kotlin.await
import org.awaitility.kotlin.matches
import org.awaitility.kotlin.untilCallTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.reactive.server.returnResult
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.net.URI
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.assertThat as assertThatEvent

class ImprisonmentStatusCreatedEventPublisherTest : IntegrationTestBase() {

  @Autowired
  private lateinit var eventPublisher: EventPublisher

  @Autowired
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @BeforeEach
  fun setUp() {
    offenderImprisonmentStatusRepository.deleteAll()
    messagingHelper.purgeOutboundEventsQueue()
  }

  @Test
  fun `should publish imprisonment-status created event to the domain events topic`() {
    // Given
    val imprisonmentStatusId = UUID.randomUUID()
    val before = Instant.now()

    // When
    eventPublisher.publishImprisonmentStatusCreated(imprisonmentStatusId, "A1234BC", MessageSource.NOMIS)

    // Then
    await untilCallTo { messagingHelper.messagesOnOutboundEventsQueue() } matches { it == 1 }
    val (event, rawJson) = messagingHelper.receiveOutboundEvents().single()

    assertThatEvent(event)
      .hasEventType(EventType.IMPRISONMENT_STATUS_CREATED)
      .hasVersion(1)
      .hasDescription("An imprisonment status record has been created")
      .isForPrisonNumber("A1234BC")
      .hasDetailUrl("http://localhost:8081/imprisonment-status/$imprisonmentStatusId")
      .occurredBetween(before, Instant.now())
      .hasAdditionalInformation(
        aValidImprisonmentStatusCreatedAdditionalInformation(imprisonmentStatusId = imprisonmentStatusId, source = MessageSource.NOMIS),
      )

    // Check the wire format: eventType is the dotted name, and additionalInformation is a JSON object
    val wireJson = objectMapper.readTree(rawJson)
    assertThat(wireJson.get("eventType").asString()).isEqualTo("imprisonment-status.created")
    assertThat(wireJson.get("additionalInformation").isObject).isTrue()
  }

  @Test
  fun `should publish a detailUrl that returns the Imprisonment Status`() {
    // Given
    val saved = offenderImprisonmentStatusRepository.saveAndFlush(
      anOffenderImprisonmentStatusEntity(prisonNumber = "A1234BC", prisonId = "BXI", imprisonmentStatus = "SENT03")
        .withHistoricAuditValues(
          createdBy = "AUSER",
          createdAt = LocalDateTime.now(),
          updatedBy = "AUSER",
          updatedAt = LocalDateTime.now(),
        ),
    )
    eventPublisher.publishImprisonmentStatusCreated(saved.id!!, saved.prisonNumber, MessageSource.NOMIS)

    await untilCallTo { messagingHelper.messagesOnOutboundEventsQueue() } matches { it == 1 }
    val detailUrl = URI(messagingHelper.receiveOutboundEvents().single().event.detailUrl!!)

    // When
    // The test server runs on a random port, so follow only the path of the detailUrl
    val actual = webTestClient.get()
      .uri(detailUrl.path)
      .headers(setAuthorisation(roles = listOf("ROLE_LEGAL_STATUS__IMPRISONMENT_STATUS__RO")))
      .exchange()
      .expectStatus()
      .isOk
      .returnResult<ImprisonmentStatusResponse>()
      .responseBody.blockFirst()

    // Then
    assertThat(actual)
      .hasId(saved.id!!)
      .isForPrisonNumber("A1234BC")
      .hasPrisonId("BXI")
      .hasStatus("SENT03")
  }
}
