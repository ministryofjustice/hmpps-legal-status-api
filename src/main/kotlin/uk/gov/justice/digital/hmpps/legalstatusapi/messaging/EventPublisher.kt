package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import mu.KotlinLogging
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder
import software.amazon.awssdk.services.sns.model.PublishRequest
import tools.jackson.databind.json.JsonMapper
import uk.gov.justice.digital.hmpps.legalstatusapi.config.properties.ServiceProperties
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.AdditionalInformation.ImprisonmentStatusCreatedAdditionalInformation
import uk.gov.justice.hmpps.sqs.HmppsQueueService
import uk.gov.justice.hmpps.sqs.HmppsTopic
import uk.gov.justice.hmpps.sqs.eventTypeMessageAttributes
import java.time.Clock
import java.time.Instant
import java.util.UUID

private val log = KotlinLogging.logger {}

@Component
class EventPublisher(
  private val hmppsQueueService: HmppsQueueService,
  private val jsonMapper: JsonMapper,
  private val serviceProperties: ServiceProperties,
  private val clock: Clock,
) {
  private val eventTopic by lazy { hmppsQueueService.findByTopicId("domainevents") as HmppsTopic }

  /**
   * Publishes an [EventType.IMPRISONMENT_STATUS_CREATED] event. The `detailUrl` points to the public
   * `GET /imprisonment-status/{imprisonmentStatusId}` endpoint.
   *
   * Call this only after the transaction that saved the record has committed. Otherwise consumers can get an event for
   * a record that does not exist.
   */
  fun publishImprisonmentStatusCreated(imprisonmentStatusId: UUID, prisonNumber: String, source: MessageSource) = createAndPublishEvent(
    prisonNumber = prisonNumber,
    occurredAt = Instant.now(clock),
    eventType = EventType.IMPRISONMENT_STATUS_CREATED,
    description = "An imprisonment status record has been created",
    detailUrl = constructDetailUrl("/imprisonment-status/$imprisonmentStatusId"),
    additionalInformation = ImprisonmentStatusCreatedAdditionalInformation(
      imprisonmentStatusId = imprisonmentStatusId,
      source = source,
    ),
  )

  private fun constructDetailUrl(detailPath: String): String = UriComponentsBuilder.fromUri(serviceProperties.baseUrl)
    .path(detailPath)
    .build()
    .toUriString()

  private fun createAndPublishEvent(
    prisonNumber: String,
    occurredAt: Instant,
    eventType: EventType,
    description: String,
    detailUrl: String,
    additionalInformation: AdditionalInformation,
    version: Int = 1,
  ) {
    val event = HmppsDomainEvent(
      version = version,
      eventType = eventType,
      description = description,
      detailUrl = detailUrl,
      occurredAt = occurredAt,
      personReference = PersonReference(identifiers = listOf(Identifier("NOMS", prisonNumber))),
      additionalInformation = jsonMapper.writeValueAsString(additionalInformation),
    )
    publishEvent(event)
  }

  private fun publishEvent(event: HmppsDomainEvent) {
    log.info("Publishing event of type ${event.eventType} for person reference ${event.personReference.identifiers}")
    eventTopic.snsClient.publish(
      event.toPublishRequest(eventTopic.arn, jsonMapper)
        .also { log.info("Published event $event to outbound topic") },
    ).get()
  }
}

/**
 * Builds the SNS [PublishRequest] for a domain event.
 *
 * The `eventType` message attribute is the wire value (e.g. `sentence.inserted`), not the enum name. Subscribers filter
 * on this attribute, so the enum name would not match any filter.
 */
internal fun HmppsDomainEvent.toPublishRequest(topicArn: String, jsonMapper: JsonMapper): PublishRequest = PublishRequest.builder()
  .topicArn(topicArn)
  .message(jsonMapper.writeValueAsString(this))
  .eventTypeMessageAttributes(eventType.eventType)
  .build()
