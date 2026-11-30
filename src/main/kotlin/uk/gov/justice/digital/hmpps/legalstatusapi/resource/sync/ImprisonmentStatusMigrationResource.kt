package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import jakarta.validation.constraints.Pattern
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.HAS_SYNC_RW
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.PRISON_NUMBER_PATTERN
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem
import java.time.LocalDateTime
import java.util.UUID

@RestController
@RequestMapping(value = ["/sync/migration"])
class ImprisonmentStatusMigrationResource {

  @GetMapping("/{prisonNumber}")
  @PreAuthorize(HAS_SYNC_RW)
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
}
