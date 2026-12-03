package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import jakarta.validation.Valid
import jakarta.validation.constraints.Pattern
import org.springframework.http.HttpStatus.CREATED
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.HAS_SYNC_RO
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.HAS_SYNC_RW
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.PRISON_NUMBER_PATTERN
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusIdMapping
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationBulkCreateImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationCreateImprisonmentStatusesRequest
import java.time.LocalDateTime
import java.util.UUID

@RestController
@RequestMapping(value = ["/sync/migration"])
class ImprisonmentStatusMigrationResource {

  @GetMapping("/{prisonNumber}")
  @PreAuthorize(HAS_SYNC_RO)
  fun syncMigrationGetImprisonmentStatuses(
    @PathVariable @Pattern(regexp = PRISON_NUMBER_PATTERN, message = "prisonNumber must be a valid prison number") prisonNumber: String,
  ): ImprisonmentStatusesResponse {
    // TODO - replace with real implementation: return all Imprisonment Statuses for the prisoner, or an empty list if there are none
    val now = LocalDateTime.now()
    val imprisonmentStatuses = listOf(
      ImprisonmentStatusResponse(
        id = UUID.randomUUID(),
        prisonNumber = prisonNumber,
        prisonId = "BXI",
        status = "SENT03",
        source = SourceSystem.DPS,
        comment = "A comment",
        createdBy = "AUSER",
        createdAt = now,
        updatedBy = "AUSER",
        updatedAt = now,
      ),
      ImprisonmentStatusResponse(
        id = UUID.randomUUID(),
        prisonNumber = prisonNumber,
        prisonId = "BXI",
        status = "RX",
        source = SourceSystem.LEGACY,
        createdBy = "AUSER",
        createdAt = now,
        updatedBy = "AUSER",
        updatedAt = now,
      ),
    )
    return ImprisonmentStatusesResponse(imprisonmentStatuses = imprisonmentStatuses)
  }

  @PostMapping("/{prisonNumber}")
  @ResponseStatus(CREATED)
  @PreAuthorize(HAS_SYNC_RW)
  fun syncMigrationCreateImprisonmentStatuses(
    @PathVariable @Pattern(regexp = PRISON_NUMBER_PATTERN, message = "prisonNumber must be a valid prison number") prisonNumber: String,
    @Valid @RequestBody requestBody: SyncMigrationCreateImprisonmentStatusesRequest,
  ): SyncMigrationBulkCreateImprisonmentStatusesResponse {
    // TODO - replace with real implementation: replace all Imprisonment Statuses for the prisoner, returning the mapping of legacy composite key to DPS IDs
    return SyncMigrationBulkCreateImprisonmentStatusesResponse(
      createdImprisonmentStatusIds = requestBody.imprisonmentStatuses.map {
        ImprisonmentStatusIdMapping(
          nomisBookingId = it.nomisBookingId,
          nomisSequenceNumber = it.nomisSequenceNumber,
          dpsId = UUID.randomUUID(),
        )
      },
    )
  }
}
