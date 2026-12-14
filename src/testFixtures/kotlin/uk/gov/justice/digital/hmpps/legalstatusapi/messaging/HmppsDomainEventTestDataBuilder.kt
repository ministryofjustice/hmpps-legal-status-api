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

fun aHmppsDomainEvent(
  prisonNumber: String = randomValidPrisonNumber(),
  eventType: EventType = IMPRISONMENT_STATUS_CHANGED,
  occurredAt: Instant = Instant.now().minusSeconds(10),
  description: String = "A prisoner's imprisonment status has been changed",
  detailUrl: String? = "https://localhost/$prisonNumber",
  version: Int = 1,
  additionalInformation: AdditionalInformation =
    when (eventType) {
      IMPRISONMENT_STATUS_CHANGED -> aValidImprisonmentStatusChangedAdditionalInformation()
      SENTENCE_INSERTED, SENTENCE_DELETED, SENTENCE_UPDATED -> aValidSentenceAdditionalInformation()
      CHARGE_INSERTED, CHARGE_DELETED, CHARGE_UPDATED -> aValidChargeAdditionalInformation()
      COURT_CASE_UPDATED -> aValidCourtCaseAdditionalInformation()
      IMPRISONMENT_STATUS_CREATED -> aValidImprisonmentStatusCreatedAdditionalInformation()
    },
): HmppsDomainEvent = HmppsDomainEvent(
  eventType = eventType,
  personReference = PersonReference(listOf(Identifier("NOMS", prisonNumber))),
  detailUrl = detailUrl,
  occurredAt = occurredAt,
  description = description,
  version = version,
  additionalInformation = jacksonObjectMapper().writeValueAsString(additionalInformation),
)
