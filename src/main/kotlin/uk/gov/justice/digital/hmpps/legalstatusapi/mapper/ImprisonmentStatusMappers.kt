package uk.gov.justice.digital.hmpps.legalstatusapi.mapper

import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncUpdateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy.ImprisonmentStatusCalculation
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem as EntitySourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

/**
 * Maps a sync create request from NOMIS to a new entity.
 *
 * The source is always LEGACY, because the record comes from NOMIS. The audit values from the request are historic
 * values, so Spring Data auditing does not replace them. The date-times are UK local time and are copied as they are.
 */
fun SyncCreateImprisonmentStatusRequest.toEntity(): OffenderImprisonmentStatusEntity = OffenderImprisonmentStatusEntity(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  imprisonmentStatus = status,
  source = EntitySourceSystem.LEGACY,
  comment = comment,
).withHistoricAuditValues(
  createdAt = createdAt,
  createdBy = createdBy,
  updatedAt = updatedAt,
  updatedBy = updatedBy,
)

/**
 * Maps a sync migration create request from NOMIS to a new entity.
 *
 * The source is always LEGACY, because the record comes from NOMIS. The audit values from the request are historic
 * values, so Spring Data auditing does not replace them. The date-times are UK local time and are copied as they are.
 */
fun SyncMigrationCreateImprisonmentStatusRequest.toEntity(prisonNumber: String): OffenderImprisonmentStatusEntity = OffenderImprisonmentStatusEntity(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  imprisonmentStatus = status,
  source = EntitySourceSystem.LEGACY,
  comment = comment,
).withHistoricAuditValues(
  createdAt = createdAt,
  createdBy = createdBy,
  updatedAt = updatedAt,
  updatedBy = updatedBy,
)

/**
 * Replaces the values of an existing entity with the values of a sync update request from NOMIS.
 *
 * "Update" means "replace": all fields come from the request, and a null comment clears the stored comment. The id and
 * the source do not change, because the source is the system that originally created the record. The audit values from
 * the request are historic values, so Spring Data auditing does not replace them. The date-times are UK local time and
 * are copied as they are.
 */
fun OffenderImprisonmentStatusEntity.replaceWith(request: SyncUpdateImprisonmentStatusRequest): OffenderImprisonmentStatusEntity = apply {
  prisonNumber = request.prisonNumber
  prisonId = request.prisonId
  imprisonmentStatus = request.status
  comment = request.comment
}.withHistoricAuditValues(
  createdAt = request.createdAt,
  createdBy = request.createdBy,
  updatedAt = request.updatedAt,
  updatedBy = request.updatedBy,
)

/**
 * Maps a saved entity to the API response. The entity must have an ID and audit values.
 */
fun OffenderImprisonmentStatusEntity.toImprisonmentStatusResponse(): ImprisonmentStatusResponse = ImprisonmentStatusResponse(
  id = checkNotNull(id) { "Cannot map an Imprisonment Status that has no id" },
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  status = imprisonmentStatus,
  source = source.toApiSourceSystem(),
  comment = comment,
  createdBy = checkNotNull(createdBy) { "Cannot map an Imprisonment Status that has no createdBy" },
  createdAt = checkNotNull(createdAt) { "Cannot map an Imprisonment Status that has no createdAt" },
  updatedBy = checkNotNull(updatedBy) { "Cannot map an Imprisonment Status that has no updatedBy" },
  updatedAt = checkNotNull(updatedAt) { "Cannot map an Imprisonment Status that has no updatedAt" },
)

fun EntitySourceSystem.toApiSourceSystem(): ApiSourceSystem = when (this) {
  EntitySourceSystem.DPS -> ApiSourceSystem.DPS
  EntitySourceSystem.LEGACY -> ApiSourceSystem.LEGACY
}

fun ImprisonmentStatusCalculation.toEntity(prisonNumber: String, prisonId: String): OffenderImprisonmentStatusEntity = OffenderImprisonmentStatusEntity(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  imprisonmentStatus = imprisonmentStatus.nomisCode,
  source = EntitySourceSystem.DPS,
  comment = null,
)
