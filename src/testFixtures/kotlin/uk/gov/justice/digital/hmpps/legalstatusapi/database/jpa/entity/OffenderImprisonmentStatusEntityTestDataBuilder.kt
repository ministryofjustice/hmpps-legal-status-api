package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity

import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

fun anOffenderImprisonmentStatusEntity(
  id: UUID? = null,
  prisonNumber: String = randomValidPrisonNumber(),
  prisonId: String = "BXI",
  imprisonmentStatus: String = "SENT03",
  source: SourceSystem = SourceSystem.DPS,
  comment: String? = null,
  createdAt: Instant = Instant.now().truncatedTo(ChronoUnit.MICROS),
  createdBy: String = "AUSER",
  updatedAt: Instant = createdAt,
  updatedBy: String = createdBy,
): OffenderImprisonmentStatusEntity = OffenderImprisonmentStatusEntity(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  imprisonmentStatus = imprisonmentStatus,
  source = source,
  comment = comment,
  createdAt = createdAt,
  createdBy = createdBy,
  updatedAt = updatedAt,
  updatedBy = updatedBy,
).apply {
  this.id = id
}
