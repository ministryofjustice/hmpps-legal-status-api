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
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationBulkCreateImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationCreateImprisonmentStatusesRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.service.sync.ImprisonmentStatusSyncService

@RestController
@RequestMapping(value = ["/sync/migration"])
class ImprisonmentStatusMigrationResource(
  private val imprisonmentStatusSyncService: ImprisonmentStatusSyncService,
) {

  @GetMapping("/{prisonNumber}")
  @PreAuthorize(HAS_SYNC_RO)
  fun syncMigrationGetImprisonmentStatuses(
    @PathVariable @Pattern(regexp = PRISON_NUMBER_PATTERN, message = "prisonNumber must be a valid prison number") prisonNumber: String,
  ): ImprisonmentStatusesResponse = imprisonmentStatusSyncService.getAllImprisonmentStatusesForPrisoner(prisonNumber)

  @PostMapping("/{prisonNumber}")
  @ResponseStatus(CREATED)
  @PreAuthorize(HAS_SYNC_RW)
  fun syncMigrationCreateImprisonmentStatuses(
    @PathVariable @Pattern(regexp = PRISON_NUMBER_PATTERN, message = "prisonNumber must be a valid prison number") prisonNumber: String,
    @Valid @RequestBody requestBody: SyncMigrationCreateImprisonmentStatusesRequest,
  ): SyncMigrationBulkCreateImprisonmentStatusesResponse = imprisonmentStatusSyncService.replaceAllImprisonmentStatusesForPrisoner(prisonNumber, requestBody)

  @GetMapping("/{prisonNumber}/latest")
  @PreAuthorize(HAS_SYNC_RO)
  fun syncMigrationGetLatestImprisonmentStatus(
    @PathVariable @Pattern(regexp = PRISON_NUMBER_PATTERN, message = "prisonNumber must be a valid prison number") prisonNumber: String,
  ): ImprisonmentStatusResponse = imprisonmentStatusSyncService.getLatestImprisonmentStatusForPrisoner(prisonNumber)
}
