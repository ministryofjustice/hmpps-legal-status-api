package uk.gov.justice.digital.hmpps.legalstatusapi.service

import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.toImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundException
import java.util.UUID

/**
 * Service class to manage operations on Imprisonment Statuses.
 */
@Service
class ImprisonmentStatusService(
  private val offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository,
) {

  /**
   * Returns a DPS Imprisonment Status by its ID
   *
   * @throws ImprisonmentStatusEntityNotFoundException if the entity is not found
   */
  @Transactional
  fun getImprisonmentStatus(id: UUID): ImprisonmentStatusResponse = try {
    offenderImprisonmentStatusRepository.getReferenceById(id).toImprisonmentStatusResponse()
  } catch (_: EntityNotFoundException) {
    throw ImprisonmentStatusEntityNotFoundException(id)
  }
}
