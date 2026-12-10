package uk.gov.justice.digital.hmpps.legalstatusapi.resource

import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.service.ImprisonmentStatusService
import java.util.UUID

@RestController
@RequestMapping(value = ["/imprisonment-status"])
class ImprisonmentStatusResource(
  private val imprisonmentStatusService: ImprisonmentStatusService,
) {

  @GetMapping("/{imprisonmentStatusId}")
  @PreAuthorize(HAS_IS_RO)
  fun getImprisonmentStatus(@PathVariable imprisonmentStatusId: UUID): ImprisonmentStatusResponse = imprisonmentStatusService.getImprisonmentStatus(imprisonmentStatusId)
}
