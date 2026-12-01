package uk.gov.justice.digital.hmpps.legalstatusapi.resource.model

import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Default times are truncated to microseconds, because Postgres stores microseconds.
 */
fun aSyncCreateImprisonmentStatusRequest(
  prisonNumber: String = randomValidPrisonNumber(),
  prisonId: String = "BXI",
  status: String = "SENT03",
  comment: String? = null,
  createdBy: String = "AUSER",
  createdAt: LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS),
  updatedBy: String = "AUSER",
  updatedAt: LocalDateTime = createdAt,
): SyncCreateImprisonmentStatusRequest = SyncCreateImprisonmentStatusRequest(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  status = status,
  createdBy = createdBy,
  createdAt = createdAt,
  updatedBy = updatedBy,
  updatedAt = updatedAt,
  comment = comment,
)
