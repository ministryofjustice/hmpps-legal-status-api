package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import org.assertj.core.api.AbstractAssert
import tools.jackson.databind.JsonNode
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.time.Instant

fun assertThat(actual: HmppsDomainEvent?) = HmppsDomainEventAssert(actual)

class HmppsDomainEventAssert(actual: HmppsDomainEvent?) : AbstractAssert<HmppsDomainEventAssert, HmppsDomainEvent?>(actual, HmppsDomainEventAssert::class.java) {

  private companion object {
    val jsonMapper = jacksonObjectMapper()
  }

  fun hasEventType(expected: EventType): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      if (eventType != expected) {
        failWithMessage("Expected eventType to be $expected, but was $eventType")
      }
    }
    return this
  }

  fun hasVersion(expected: Int): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      if (version != expected) {
        failWithMessage("Expected version to be $expected, but was $version")
      }
    }
    return this
  }

  fun hasDescription(expected: String): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      if (description != expected) {
        failWithMessage("Expected description to be $expected, but was $description")
      }
    }
    return this
  }

  /**
   * Asserts that the person reference has exactly one identifier, of type NOMS, with the given prison number.
   */
  fun isForPrisonNumber(expected: String): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      val expectedIdentifiers = listOf(Identifier("NOMS", expected))
      if (personReference.identifiers != expectedIdentifiers) {
        failWithMessage("Expected personReference identifiers to be $expectedIdentifiers, but was ${personReference.identifiers}")
      }
    }
    return this
  }

  fun hasDetailUrl(expected: String): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      if (detailUrl != expected) {
        failWithMessage("Expected detailUrl to be $expected, but was $detailUrl")
      }
    }
    return this
  }

  fun occurredBetween(start: Instant, end: Instant): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      if (occurredAt.isBefore(start) || occurredAt.isAfter(end)) {
        failWithMessage("Expected occurredAt to be between $start and $end, but was $occurredAt")
      }
    }
    return this
  }

  /**
   * Compares the raw `additionalInformation` JSON with the JSON form of [expected]. The order of the fields does not
   * matter.
   */
  fun hasAdditionalInformation(expected: AdditionalInformation): HmppsDomainEventAssert {
    isNotNull
    with(actual!!) {
      val actualJson = jsonMapper.readTree(additionalInformation)
      val expectedJson = jsonMapper.valueToTree<JsonNode>(expected)
      if (actualJson != expectedJson) {
        failWithMessage("Expected additionalInformation to be $expectedJson, but was $actualJson")
      }
    }
    return this
  }
}
