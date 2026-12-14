package uk.gov.justice.digital.hmpps.legalstatusapi.messaging

import io.sentry.Sentry
import mu.KotlinLogging
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT
import org.springframework.transaction.event.TransactionalEventListener
import java.util.UUID

private val log = KotlinLogging.logger {}

/**
 * Spring application event. A service raises it when it creates an Imprisonment Status record inside a transaction.
 *
 * This is not the HMPPS domain event. [ImprisonmentStatusCreatedEventListener] turns it into the domain event after the
 * transaction commits.
 */
data class ImprisonmentStatusCreatedEvent(
  val imprisonmentStatusId: UUID,
  val prisonNumber: String,
  val source: MessageSource,
)

/**
 * Publishes the `imprisonment-status.created` HMPPS domain event after the transaction commits.
 *
 * If the transaction rolls back, Spring does not call this listener, so no event goes out for a record that does not
 * exist.
 *
 * If the publish fails, the listener logs the error and sends it to Sentry. It does not throw. The record is already
 * saved, so an error response would make the caller retry and create a duplicate record. The cost is that the event
 * can be lost.
 */
@Component
class ImprisonmentStatusCreatedEventListener(
  private val eventPublisher: EventPublisher,
) {

  @TransactionalEventListener(phase = AFTER_COMMIT)
  fun onImprisonmentStatusCreated(event: ImprisonmentStatusCreatedEvent) {
    try {
      eventPublisher.publishImprisonmentStatusCreated(event.imprisonmentStatusId, event.prisonNumber, event.source)
    } catch (e: Exception) {
      log.error(e) {
        "Failed to publish ${EventType.IMPRISONMENT_STATUS_CREATED.eventType} event for Imprisonment Status " +
          "[${event.imprisonmentStatusId}], prisoner [${event.prisonNumber}]"
      }
      Sentry.captureException(e)
    }
  }
}
