package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity

import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.LocalDateTime
import java.util.UUID

fun anOffenderImprisonmentStatusEntity(
  id: UUID? = null,
  prisonNumber: String = randomValidPrisonNumber(),
  prisonId: String = "BXI",
  imprisonmentStatus: String = "SENT03",
  source: SourceSystem = SourceSystem.DPS,
  comment: String? = null,
  createdAt: LocalDateTime? = null,
  createdBy: String? = null,
  updatedAt: LocalDateTime? = null,
  updatedBy: String? = null,
): OffenderImprisonmentStatusEntity = OffenderImprisonmentStatusEntity(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  imprisonmentStatus = imprisonmentStatus,
  source = source,
  comment = comment,
).apply {
  this.id = id
  this.createdAt = createdAt
  this.createdBy = createdBy
  this.updatedAt = updatedAt
  this.updatedBy = updatedBy
}
