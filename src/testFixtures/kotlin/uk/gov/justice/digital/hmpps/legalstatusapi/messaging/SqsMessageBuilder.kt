package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import tools.jackson.module.kotlin.jacksonObjectMapper
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.CHARGE_DELETED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.CHARGE_INSERTED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.CHARGE_UPDATED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.COURT_CASE_UPDATED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.IMPRISONMENT_STATUS_CHANGED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.IMPRISONMENT_STATUS_CREATED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.SENTENCE_DELETED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.SENTENCE_INSERTED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.SENTENCE_UPDATED
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.Instant
import java.util.UUID

fun aValidHmppsDomainEventsSqsMessage(
  prisonNumber: String = randomValidPrisonNumber(),
  eventType: EventType = IMPRISONMENT_STATUS_CHANGED,
  detailUrl: String = "https://localhost/$prisonNumber",
  occurredAt: Instant = Instant.now().minusSeconds(10),
  description: String = "A prisoner's imprisonment status has been changed",
  version: Int = 1,
  bookingId: Long? = null,
  additionalInformation: AdditionalInformation =
    when (eventType) {
      IMPRISONMENT_STATUS_CHANGED -> aValidImprisonmentStatusChangedAdditionalInformation(bookingId = bookingId ?: 1240469)
      SENTENCE_INSERTED, SENTENCE_DELETED, SENTENCE_UPDATED -> aValidSentenceAdditionalInformation()
      CHARGE_INSERTED, CHARGE_DELETED, CHARGE_UPDATED -> aValidChargeAdditionalInformation()
      COURT_CASE_UPDATED -> aValidCourtCaseAdditionalInformation()
      IMPRISONMENT_STATUS_CREATED -> aValidImprisonmentStatusCreatedAdditionalInformation()
    },
): SqsMessage = SqsMessage(
  type = "Notification",
  message = """
        {
          "eventType": "${eventType.eventType}",
          "detailUrl": "$detailUrl",
          "personReference": { "identifiers": [ { "type": "NOMS", "value": "$prisonNumber" } ] },
          "occurredAt": "$occurredAt",
          "description": "$description",
          "version": $version,
          "additionalInformation": ${jacksonObjectMapper().writeValueAsString(additionalInformation)}
        }        
  """.trimIndent(),
  messageId = UUID.randomUUID(),
)
