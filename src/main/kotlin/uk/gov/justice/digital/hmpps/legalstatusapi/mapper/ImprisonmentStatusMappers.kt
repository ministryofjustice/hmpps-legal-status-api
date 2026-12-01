package uk.gov.justice.digital.hmpps.legalstatusapi.mapper

import uk.gov.justice.digital.hmpps.legalstatusapi.config.EUROPE_LONDON
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncCreateImprisonmentStatusRequest
import java.time.Instant
import java.time.LocalDateTime
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem as EntitySourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

/**
 * Maps a sync create request from NOMIS to a new entity.
 *
 * The source is always LEGACY, because the record comes from NOMIS. The audit values are copied from the request.
 */
fun SyncCreateImprisonmentStatusRequest.toEntity(): OffenderImprisonmentStatusEntity = OffenderImprisonmentStatusEntity(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  imprisonmentStatus = status,
  source = EntitySourceSystem.LEGACY,
  comment = comment,
  createdAt = createdAt.toInstantInLondon(),
  createdBy = createdBy,
  updatedAt = updatedAt.toInstantInLondon(),
  updatedBy = updatedBy,
)

/**
 * Maps a saved entity to the API response. The entity must have an ID.
 */
fun OffenderImprisonmentStatusEntity.toImprisonmentStatusResponse(): ImprisonmentStatusResponse = ImprisonmentStatusResponse(
  id = checkNotNull(id) { "Cannot map an Imprisonment Status that has no ID" },
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  status = imprisonmentStatus,
  source = ApiSourceSystem.valueOf(source.name),
  comment = comment,
  createdBy = createdBy,
  createdAt = createdAt.toLocalDateTimeInLondon(),
  updatedBy = updatedBy,
  updatedAt = updatedAt.toLocalDateTimeInLondon(),
)

/**
 * Converts a UK local date-time to an Instant.
 *
 * At the autumn clock change a local time can occur two times. Then the earlier offset (BST) is used.
 * At the spring clock change a local time can be missing. Then the time moves forward by the length of the gap.
 */
internal fun LocalDateTime.toInstantInLondon(): Instant = atZone(EUROPE_LONDON).toInstant()

internal fun Instant.toLocalDateTimeInLondon(): LocalDateTime = LocalDateTime.ofInstant(this, EUROPE_LONDON)
