package uk.gov.justice.digital.hmpps.legalstatusapi.config

import org.awaitility.kotlin.await
import org.awaitility.kotlin.matches
import org.awaitility.kotlin.untilCallTo
import software.amazon.awssdk.services.sqs.model.PurgeQueueRequest
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest
import software.amazon.awssdk.services.sqs.model.SendMessageRequest
import software.amazon.awssdk.services.sqs.model.SendMessageResponse
import tools.jackson.databind.ObjectMapper
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.DOMAIN_EVENTS_QUEUE_ID
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.HmppsDomainEvent
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.SqsMessage
import uk.gov.justice.hmpps.sqs.HmppsQueueService
import uk.gov.justice.hmpps.sqs.MissingQueueException
import uk.gov.justice.hmpps.sqs.MissingTopicException
import uk.gov.justice.hmpps.sqs.countAllMessagesOnQueue
import java.time.Duration

class MessagingHelper(
  val hmppsQueueService: HmppsQueueService,
  val objectMapper: ObjectMapper,
) {
  val domainEventsTopic by lazy {
    hmppsQueueService.findByTopicId(DOMAIN_EVENTS_TOPIC_ID)
      ?: throw MissingTopicException("HmppsTopic $DOMAIN_EVENTS_TOPIC_ID not found")
  }

  /**
   * Test-only queue subscribed to the domain events topic. It receives the events that this service emits.
   */
  val outboundEventsQueue by lazy {
    hmppsQueueService.findByQueueId(OUTBOUND_EVENTS_QUEUE_ID)
      ?: throw MissingQueueException("HmppsQueue $OUTBOUND_EVENTS_QUEUE_ID not found")
  }

  val domainEventsQueue by lazy {
    hmppsQueueService.findByQueueId(DOMAIN_EVENTS_QUEUE_ID)
      ?: throw MissingQueueException("HmppsQueue $DOMAIN_EVENTS_QUEUE_ID not found")
  }

  val domainEventsQueueClient by lazy { domainEventsQueue.sqsClient }

  val domainEventsQueueDlqClient by lazy { domainEventsQueue.sqsDlqClient }

  fun purgeDomainEventsQueues() {
    domainEventsQueue.sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(domainEventsQueue.queueUrl).build()).get()
    domainEventsQueue.sqsDlqClient!!.purgeQueue(PurgeQueueRequest.builder().queueUrl(domainEventsQueue.dlqUrl).build()).get()
  }

  fun sendDomainEvent(
    message: SqsMessage,
    queueUrl: String = domainEventsQueue.queueUrl,
  ): SendMessageResponse = domainEventsQueueClient.sendMessage(
    SendMessageRequest.builder()
      .queueUrl(queueUrl)
      .messageBody(
        objectMapper.writeValueAsString(message),
      ).build(),
  ).get()

  fun messagesOnDomainEventsQueue(): Int = domainEventsQueueClient.countAllMessagesOnQueue(domainEventsQueue.queueUrl).get()

  fun purgeOutboundEventsQueue() {
    outboundEventsQueue.sqsClient.purgeQueue(PurgeQueueRequest.builder().queueUrl(outboundEventsQueue.queueUrl).build()).get()
  }

  fun messagesOnOutboundEventsQueue(): Int = outboundEventsQueue.sqsClient.countAllMessagesOnQueue(outboundEventsQueue.queueUrl).get()

  /**
   * Receives the messages on the outbound events test queue, deletes them, and returns the domain events inside the
   * SNS envelopes. Also returns the raw `Message` JSON, so that tests can check the exact wire format.
   */
  fun receiveOutboundEvents(): List<ReceivedDomainEvent> {
    val sqsClient = outboundEventsQueue.sqsClient
    val messages = sqsClient.receiveMessage(
      ReceiveMessageRequest.builder().queueUrl(outboundEventsQueue.queueUrl).maxNumberOfMessages(10).build(),
    ).get().messages()
    messages.forEach { message ->
      sqsClient.deleteMessage { it.queueUrl(outboundEventsQueue.queueUrl).receiptHandle(message.receiptHandle()) }.get()
    }
    return messages.map { message ->
      val rawEvent = objectMapper.readTree(message.body()).get("Message").asString()
      ReceivedDomainEvent(
        event = objectMapper.readValue(rawEvent, HmppsDomainEvent::class.java),
        rawJson = rawEvent,
      )
    }
  }

  /**
   * Asserts that no event reaches the outbound events test queue during [period]. A publish is asynchronous, so a
   * single check straight after the HTTP call would not prove anything.
   */
  fun assertNoOutboundEventsPublished(period: Duration = Duration.ofSeconds(2)) {
    await.during(period).atMost(period.plusSeconds(2)) untilCallTo { messagesOnOutboundEventsQueue() } matches { it == 0 }
  }

  fun messagesOnDomainEventsDlq(): Int = domainEventsQueueDlqClient!!.countAllMessagesOnQueue(domainEventsQueue.dlqUrl!!).get()
}

data class ReceivedDomainEvent(val event: HmppsDomainEvent, val rawJson: String)

const val DOMAIN_EVENTS_TOPIC_ID = "domainevents"
const val OUTBOUND_EVENTS_QUEUE_ID = "outboundevents"
