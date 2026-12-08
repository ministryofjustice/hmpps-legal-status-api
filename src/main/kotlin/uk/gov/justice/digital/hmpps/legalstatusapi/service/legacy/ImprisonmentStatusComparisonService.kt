package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.legalstatusapi.client.slack.SlackApiClient
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.ImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatusMismatchEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.repository.ImprisonmentStatusMismatchRepository
import java.time.Clock
import java.time.Instant
import java.util.UUID

private val log = KotlinLogging.logger {}

/**
 * Compares the Imprisonment Status we calculate for a prisoner with the one NOMIS holds. When they differ, the mismatch
 * is recorded in IMPRISONMENT_STATUS_MISMATCH with a snapshot of the data used, and the development team is notified
 * on Slack with the ID of that record.
 *
 * The NOMIS Imprisonment Status comes from Prisoner Search, which is updated from NOMIS asynchronously. If it is read
 * soon after NOMIS recalculates the status it may not have been updated yet, which will show as a mismatch.
 *
 * Only recording the mismatch and notifying Slack happen in a transaction, so that a database connection is not held
 * while the status is calculated. If Slack cannot be notified the mismatch is rolled back
 * and the error thrown, so that the caller (e.g. the message listener) can retry the whole comparison.
 *
 * Slack notifications can be turned off with `slack.enabled`, e.g. until the webhook URL is available. The mismatch is
 * still recorded.
 *
 * If the status was not calculated (RaS returned no charges, IS-181), there is nothing to compare. The row is recorded
 * in IMPRISONMENT_STATUS_MISMATCH flagged with a NOT_CALCULATED_REASON, with no DPS status, and Slack is not notified.
 * No exception is thrown, so that the message is not retried or sent to the DLQ.
 */
@Service
class ImprisonmentStatusComparisonService(
  private val legacyDataService: LegacyDataService,
  private val offenceSeverityProvider: OffenceSeverityProvider,
  private val imprisonmentStatusRepository: ImprisonmentStatusRepository,
  private val imprisonmentStatusMismatchRepository: ImprisonmentStatusMismatchRepository,
  private val slackApiClient: SlackApiClient,
  private val transactionTemplate: TransactionTemplate,
  private val clock: Clock,
  @param:Value("\${slack.enabled}") private val slackEnabled: Boolean,
) {

  /**
   * Calculates the prisoner's Imprisonment Status and compares it with the one NOMIS holds.
   *
   * Errors calculating the status (e.g. from Prisoner Search or RaS) or notifying Slack are thrown to the caller. Nothing
   * is recorded when an error is thrown.
   *
   * @param prisonNumber The prison number of the prisoner.
   * @param nomisCalculatedAt When NOMIS calculated its Imprisonment Status, if known (e.g. the event's occurredAt).
   */
  fun compare(
    prisonNumber: String,
    nomisCalculatedAt: Instant? = null,
  ): ImprisonmentStatusComparisonResult {
    log.info { "Starting Imprisonment Status comparison for prisoner $prisonNumber]" }

    val result = legacyDataService.calculate(prisonNumber)
    val nomisStatus = result.nomisImprisonmentStatus

    if (nomisStatus == null) {
      log.warn { "Not comparing Imprisonment Status for prisoner [$prisonNumber] as Prisoner Search has no NOMIS Imprisonment Status" }
      return ImprisonmentStatusComparisonResult.NoNomisStatus
    }

    val calculation = result.calculation
      ?: return recordNotCalculated(
        result = result,
        nomisStatus = nomisStatus,
        nomisCalculatedAt = nomisCalculatedAt,
        reason = result.notCalculatedReason!!,
      )
    val dpsStatus = calculation.imprisonmentStatus.nomisCode

    if (nomisStatus == dpsStatus) {
      log.info { "Imprisonment Status [$dpsStatus] for prisoner [$prisonNumber] matches NOMIS" }
      return ImprisonmentStatusComparisonResult.Match(dpsStatus)
    }

    // The calculator does not return the severities it used, so they are looked up again (before the transaction starts,
    // as it calls Manage Offences). They are very unlikely to have changed since the calculation.
    val offenceSeverities = offenceSeverityProvider.getSeverities(result.sentencingData.offenceCodes())

    val mismatchId = transactionTemplate.execute {
      // Flushed so that any database error is thrown before Slack is notified, rather than when the transaction commits
      val mismatch = imprisonmentStatusMismatchRepository.saveAndFlush(
        ImprisonmentStatusMismatchEntity(
          prisonNumber = prisonNumber,
          bookingId = result.bookingId,
          receptionDate = result.receptionDate,
          previousPeriodConcludedAt = result.previousPeriodConcludedAt,
          currentPeriodConcludedAt = result.currentPeriodConcludedAt,
          chargesWindowStart = result.chargesWindowStart,
          nomisImprisonmentStatus = nomisStatus,
          nomisCalculatedAt = nomisCalculatedAt,
          dpsImprisonmentStatus = imprisonmentStatusRepository.getReferenceById(dpsStatus),
          dpsMainOffenceCode = calculation.mainOffenceCode,
          dpsCalculatedFrom = calculation.calculatedFrom,
          dpsCalculatedAt = result.calculatedAt,
          rasData = result.rasData,
          offenceSeverities = offenceSeverities,
          // TODO - Record the NOMIS sentence and offence data, once we know which API to get it from
          nomisData = "{}",
          createdAt = Instant.now(clock),
        ),
      )
      mismatch.id!!.also { notifySlack(prisonNumber, nomisStatus, dpsStatus, it) }
    }
    log.info { "Imprisonment Status [$dpsStatus] for prisoner [$prisonNumber] does not match NOMIS [$nomisStatus], recorded as mismatch [$mismatchId]" }

    return ImprisonmentStatusComparisonResult.Mismatch(mismatchId, nomisStatus, dpsStatus)
  }

  /**
   * Records a calculation that was not done as a flagged row in IMPRISONMENT_STATUS_MISMATCH, with no DPS status. It is
   * not a mismatch, so Slack is not notified.
   */
  private fun recordNotCalculated(
    result: LegacyImprisonmentStatusResult,
    nomisStatus: String,
    nomisCalculatedAt: Instant?,
    reason: NotCalculatedReason,
  ): ImprisonmentStatusComparisonResult.NotCalculated {
    val prisonNumber = result.prisonNumber
    val recordId = transactionTemplate.execute {
      imprisonmentStatusMismatchRepository.saveAndFlush(
        ImprisonmentStatusMismatchEntity(
          prisonNumber = prisonNumber,
          bookingId = result.bookingId,
          receptionDate = result.receptionDate,
          previousPeriodConcludedAt = result.previousPeriodConcludedAt,
          chargesWindowStart = result.chargesWindowStart,
          nomisImprisonmentStatus = nomisStatus,
          nomisCalculatedAt = nomisCalculatedAt,
          dpsImprisonmentStatus = null,
          dpsMainOffenceCode = null,
          dpsCalculatedFrom = null,
          dpsCalculatedAt = result.calculatedAt,
          notCalculatedReason = reason,
          rasData = result.rasData,
          offenceSeverities = emptyMap(),
          nomisData = "{}",
          createdAt = Instant.now(clock),
        ),
      ).id!!
    }
    log.warn { "Imprisonment Status for prisoner [$prisonNumber] not calculated ([$reason]). NOMIS Imprisonment Status is [$nomisStatus]. Recorded as not calculated [$recordId]" }

    return ImprisonmentStatusComparisonResult.NotCalculated(recordId, nomisStatus, reason)
  }

  private fun notifySlack(prisonNumber: String, nomisStatus: String, dpsStatus: String, mismatchId: UUID) {
    if (!slackEnabled) {
      log.info { "Slack notifications are disabled, so not notifying Slack of Imprisonment Status mismatch [$mismatchId] for prisoner [$prisonNumber]" }
      return
    }
    slackApiClient.postToSlackApp(prisonNumber = prisonNumber, nomisStatus = nomisStatus, dpsStatus = dpsStatus, dbReference = mismatchId)
  }

  private fun LegacySentencingData.offenceCodes(): List<String> = sentences.map { it.offence.offenceCode } + unSentencedOffences.map { it.offenceCode }
}
