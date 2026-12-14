package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import tools.jackson.module.kotlin.jacksonMapperBuilder
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.SENTENCE_INSERTED

class EventPublisherTest {

  private val jsonMapper = jacksonMapperBuilder().build()

  @Test
  fun `should set the eventType message attribute to the event type value, not the enum name`() {
    // Given
    val event = aHmppsDomainEvent(eventType = SENTENCE_INSERTED)

    // When
    val actual = event.toPublishRequest("arn:aws:sns:eu-west-2:000000000000:a-topic", jsonMapper)

    // Then
    assertThat(actual.topicArn()).isEqualTo("arn:aws:sns:eu-west-2:000000000000:a-topic")
    assertThat(actual.messageAttributes()["eventType"]!!.stringValue()).isEqualTo("sentence.inserted")
  }

  @Test
  fun `should write additionalInformation in the message as a JSON object, not as an escaped string`() {
    // Given
    val additionalInformation = aValidSentenceAdditionalInformation()
    val event = aHmppsDomainEvent(eventType = SENTENCE_INSERTED, additionalInformation = additionalInformation)

    // When
    val actual = event.toPublishRequest("arn:aws:sns:eu-west-2:000000000000:a-topic", jsonMapper)

    // Then
    val message = jsonMapper.readTree(actual.message())
    assertThat(message.get("eventType").asString()).isEqualTo("sentence.inserted")
    assertThat(message.get("additionalInformation").isObject).isTrue()
    assertThat(message.get("additionalInformation")).isEqualTo(jsonMapper.valueToTree(additionalInformation))
  }

  @Test
  fun `should write a message that this service can read back as the same event`() {
    // Given
    val event = aHmppsDomainEvent(eventType = SENTENCE_INSERTED)

    // When
    val message = event.toPublishRequest("arn:aws:sns:eu-west-2:000000000000:a-topic", jsonMapper).message()
    val actual = jsonMapper.readValue(message, HmppsDomainEvent::class.java)

    // Then
    assertThat(actual.eventType).isEqualTo(event.eventType)
    assertThat(actual.prisonNumber()).isEqualTo(event.prisonNumber())
    assertThat(jsonMapper.readTree(actual.additionalInformation)).isEqualTo(jsonMapper.readTree(event.additionalInformation))
  }
}
