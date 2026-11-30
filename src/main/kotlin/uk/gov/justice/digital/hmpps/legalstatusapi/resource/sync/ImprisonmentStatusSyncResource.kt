package uk.gov.justice.digital.hmpps.legalstatusapi.resource.sync

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatus.CREATED
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.HAS_SYNC_RW
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncUpdateImprisonmentStatusRequest
import java.time.LocalDateTime
import java.util.UUID

@RestController
@RequestMapping(value = ["/sync/imprisonment-status"])
class ImprisonmentStatusSyncResource {

  @PostMapping
  @ResponseStatus(CREATED)
  @PreAuthorize(HAS_SYNC_RW)
  fun syncCreateImprisonmentStatus(@Valid @RequestBody requestBody: SyncCreateImprisonmentStatusRequest): ImprisonmentStatusResponse {
    // TODO - replace with real implementation
    val now = LocalDateTime.now()
    return ImprisonmentStatusResponse(
      id = UUID.randomUUID(),
      prisonNumber = "A1234BC",
      prisonId = "BXI",
      status = "SENT03",
      source = SourceSystem.DPS,
      comment = "A comment",
      createdBy = "AUSER",
      createdAt = now,
      updatedBy = "USER",
      updatedAt = now,
    )
  }

  @GetMapping("/{legacyImprisonmentStatusId}")
  @PreAuthorize(HAS_SYNC_RW)
  fun syncGetImprisonmentStatus(@PathVariable legacyImprisonmentStatusId: UUID): ImprisonmentStatusResponse {
    // TODO - replace with real implementation: look up the Imprisonment Status, and return 404 if it is not found
    val now = LocalDateTime.now()
    return ImprisonmentStatusResponse(
      id = legacyImprisonmentStatusId,
      prisonNumber = "A1234BC",
      prisonId = "BXI",
      status = "SENT03",
      source = SourceSystem.DPS,
      comment = "A comment",
      createdBy = "AUSER",
      createdAt = now,
      updatedBy = "AUSER",
      updatedAt = now,
    )
  }

  @PutMapping("/{legacyImprisonmentStatusId}")
  @PreAuthorize(HAS_SYNC_RW)
  fun syncUpdateImprisonmentStatus(
    @PathVariable legacyImprisonmentStatusId: UUID,
    @Valid @RequestBody requestBody: SyncUpdateImprisonmentStatusRequest,
  ): ImprisonmentStatusResponse {
    // TODO - replace with real implementation: update the Imprisonment Status, and return 404 if it is not found
    val now = LocalDateTime.now()
    return ImprisonmentStatusResponse(
      id = legacyImprisonmentStatusId,
      prisonNumber = "A1234BC",
      prisonId = "BXI",
      status = "SENT03",
      source = SourceSystem.DPS,
      comment = "A comment",
      createdBy = "AUSER",
      createdAt = now,
      updatedBy = "AUSER",
      updatedAt = now,
    )
  }

  @DeleteMapping("/{legacyImprisonmentStatusId}")
  @PreAuthorize(HAS_SYNC_RW)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun syncDeleteImprisonmentStatus(@PathVariable legacyImprisonmentStatusId: UUID) {
    // TODO - replace with real implementation: delete the Imprisonment Status, and return 404 if it is not found
  }
}
