package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonRawValue
import tools.jackson.databind.annotation.JsonDeserialize
import uk.gov.justice.digital.hmpps.legalstatusapi.config.RawJsonDeserializer
import java.time.Instant

/**
 * An HMPPS domain event (the SNS `Message`). Only the fields we currently use are mapped.
 *
 * [additionalInformation] holds raw JSON. [RawJsonDeserializer] reads the inbound JSON object into the string.
 * [JsonRawValue] writes the string back out as a JSON object, not as an escaped string.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class HmppsDomainEvent(
  val eventType: EventType,
  val personReference: PersonReference,
  val detailUrl: String?,
  @param:JsonDeserialize(using = RawJsonDeserializer::class) @get:JsonRawValue val additionalInformation: String,
  val occurredAt: Instant,
  val description: String,
  val version: Int,
) {
  fun prisonNumber(): String? = personReference.identifiers.firstOrNull { it.type == "NOMS" }?.value
}

data class PersonReference(val identifiers: List<Identifier>)

data class Identifier(val type: String, val value: String)
