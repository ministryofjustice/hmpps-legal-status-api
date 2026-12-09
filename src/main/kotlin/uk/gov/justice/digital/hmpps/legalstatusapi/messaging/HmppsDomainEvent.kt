package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import tools.jackson.databind.annotation.JsonDeserialize
import uk.gov.justice.digital.hmpps.legalstatusapi.config.RawJsonDeserializer
import java.time.Instant

/**
 * An HMPPS domain event (the SNS `Message`). Only the fields we currently use are mapped.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class HmppsDomainEvent(
  val eventType: EventType,
  val personReference: PersonReference,
  val detailUrl: String?,
  @param:JsonDeserialize(using = RawJsonDeserializer::class) val additionalInformation: String,
  val occurredAt: Instant,
  val description: String,
  val version: Int,
) {
  fun prisonNumber(): String? = personReference.identifiers.firstOrNull { it.type == "NOMS" }?.value
}

data class PersonReference(val identifiers: List<Identifier>)

data class Identifier(val type: String, val value: String)
