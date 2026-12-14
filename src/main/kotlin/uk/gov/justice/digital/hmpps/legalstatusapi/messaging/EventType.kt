package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import com.fasterxml.jackson.annotation.JsonValue

/**
 * An enumeration of HMPPS Domain Events that this service consumes or emits.
 *
 * The service consumes the RaS and prison-offender-events types. It emits [IMPRISONMENT_STATUS_CREATED].
 */
enum class EventType(@JsonValue val eventType: String) {
  IMPRISONMENT_STATUS_CHANGED("prison-offender-events.prisoner.imprisonment-status-changed"),
  SENTENCE_INSERTED("sentence.inserted"),
  SENTENCE_DELETED("sentence.deleted"),
  SENTENCE_UPDATED("sentence.updated"),
  CHARGE_INSERTED("charge.inserted"),
  CHARGE_DELETED("charge.deleted"),
  CHARGE_UPDATED("charge.updated"),
  COURT_CASE_UPDATED("court-case.updated"),
  IMPRISONMENT_STATUS_CREATED("imprisonment-status.created"),
}
