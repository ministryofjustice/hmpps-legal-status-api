package uk.gov.justice.digital.hmpps.legalstatusapi.service.sync

import mu.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.toEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.toImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundException
import java.util.UUID

private val log = KotlinLogging.logger {}

/**
 * Writes Imprisonment Statuses that the NOMIS sync process sends to DPS.
 */
@Service
class ImprisonmentStatusSyncService(
  private val offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository,
) {

  /**
   * Creates an Imprisonment Status from NOMIS and returns the saved record with its new DPS ID.
   *
   * An unknown status value fails on the foreign key to IMPRISONMENT_STATUS. The DataIntegrityViolationException
   * goes to the caller.
   */
  @Transactional
  fun createImprisonmentStatus(request: SyncCreateImprisonmentStatusRequest): ImprisonmentStatusResponse {
    val saved = offenderImprisonmentStatusRepository.save(request.toEntity())
    log.info { "Created Imprisonment Status [${saved.id}] from sync for prisoner [${saved.prisonNumber}]" }
    return saved.toImprisonmentStatusResponse()
  }

  /**
   * Returns a DPS Imprisonment Status by its ID
   *
   * @throws ImprisonmentStatusEntityNotFoundException if the entity is not found
   */
  @Transactional
  fun getImprisonmentStatus(id: UUID): ImprisonmentStatusResponse = try {
    offenderImprisonmentStatusRepository.getReferenceById(id).toImprisonmentStatusResponse()
  } catch (_: Exception) {
    throw ImprisonmentStatusEntityNotFoundException(id)
  }

  /**
   * Delete a DPS Imprisonment Status by its ID
   *
   * @throws ImprisonmentStatusEntityNotFoundException if the entity is not found
   */
  @Transactional
  fun deleteImprisonmentStatus(id: UUID) = try {
    offenderImprisonmentStatusRepository.deleteById(id)
  } catch (_: Exception) {
    throw ImprisonmentStatusEntityNotFoundException(id)
  }
}
