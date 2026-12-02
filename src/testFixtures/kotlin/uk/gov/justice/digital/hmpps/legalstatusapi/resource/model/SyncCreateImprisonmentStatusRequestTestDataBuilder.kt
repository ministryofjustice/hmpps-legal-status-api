package uk.gov.justice.digital.hmpps.legalstatusapi.resource.model

import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Times are truncated to microseconds, because Postgres stores microseconds. This includes times that the caller gives.
 */
fun aSyncCreateImprisonmentStatusRequest(
  prisonNumber: String = randomValidPrisonNumber(),
  prisonId: String = "BXI",
  status: String = "SENT03",
  comment: String? = null,
  createdBy: String = "AUSER",
  createdAt: LocalDateTime = LocalDateTime.now(),
  updatedBy: String = "AUSER",
  updatedAt: LocalDateTime = createdAt,
): SyncCreateImprisonmentStatusRequest = SyncCreateImprisonmentStatusRequest(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  status = status,
  createdBy = createdBy,
  createdAt = createdAt.truncatedTo(ChronoUnit.MICROS),
  updatedBy = updatedBy,
  updatedAt = updatedAt.truncatedTo(ChronoUnit.MICROS),
  comment = comment,
)
