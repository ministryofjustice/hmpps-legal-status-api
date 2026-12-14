package uk.gov.justice.digital.hmpps.legalstatusapi.service.sync

import jakarta.persistence.EntityNotFoundException
import jakarta.validation.ValidationException
import mu.KotlinLogging
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.replaceWith
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.toEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.toImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.ImprisonmentStatusCreatedEvent
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.MessageSource
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusIdMapping
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.ImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationBulkCreateImprisonmentStatusesResponse
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncMigrationCreateImprisonmentStatusesRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SyncUpdateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundException
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundForPrisonNumberException
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.SyncMigrationBulkCreateException
import java.util.UUID

private val log = KotlinLogging.logger {}

/**
 * Service class to manage the creation and mutation of Imprisonment Statuses that the NOMIS sync process sends to DPS.
 */
@Service
class ImprisonmentStatusSyncService(
  private val offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository,
  private val transactionTemplate: TransactionTemplate,
  private val applicationEventPublisher: ApplicationEventPublisher,
) {

  /**
   * Creates an Imprisonment Status from NOMIS and returns the saved record with its new DPS ID.
   *
   * It raises an [ImprisonmentStatusCreatedEvent] with source NOMIS. After the transaction commits, the listener
   * publishes the `imprisonment-status.created` domain event. If the transaction rolls back, no event goes out.
   *
   * @throws ValidationException if the status value is not in IMPRISONMENT_STATUS
   */
  @Transactional
  fun createImprisonmentStatus(request: SyncCreateImprisonmentStatusRequest): ImprisonmentStatusResponse {
    val saved = offenderImprisonmentStatusRepository.save(request.toEntity())
    log.info { "Created Imprisonment Status [${saved.id}] from sync for prisoner [${saved.prisonNumber}]" }
    applicationEventPublisher.publishEvent(
      ImprisonmentStatusCreatedEvent(
        imprisonmentStatusId = saved.id!!,
        prisonNumber = saved.prisonNumber,
        source = MessageSource.NOMIS,
      ),
    )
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
  } catch (_: EntityNotFoundException) {
    throw ImprisonmentStatusEntityNotFoundException(id)
  }

  /**
   * Replaces a DPS Imprisonment Status with the values from NOMIS and returns the updated record.
   *
   * Only a missing record gives [ImprisonmentStatusEntityNotFoundException]. Other exceptions go to the caller as they
   * are, so that a database error does not look like "not found".
   *
   * @throws ValidationException if the status value is not in IMPRISONMENT_STATUS
   * @throws ImprisonmentStatusEntityNotFoundException if the entity is not found
   */
  @Transactional
  fun updateImprisonmentStatus(id: UUID, request: SyncUpdateImprisonmentStatusRequest): ImprisonmentStatusResponse {
    val existing = offenderImprisonmentStatusRepository.findByIdOrNull(id)
      ?: throw ImprisonmentStatusEntityNotFoundException(id)
    val saved = offenderImprisonmentStatusRepository.save(existing.replaceWith(request))
    log.info { "Updated Imprisonment Status [${saved.id}] from sync for prisoner [${saved.prisonNumber}]" }
    return saved.toImprisonmentStatusResponse()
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

  /**
   * Replaces all existing Imprisonment Statuses for the specified prisoner with the versions in the request object.
   * This is the simplest way for the sync migration process to ensure that all records for a given prisoner are present
   * without having to perform a complicated diff - simply delete all existing ones and recreate them.
   *
   * The entire process if performed in a single transaction, allowing everything to be rolled back if any part of the
   * process fails.
   *
   * This method must not raise [ImprisonmentStatusCreatedEvent]. Migration does not emit domain events (IS-234).
   *
   * @throws SyncMigrationBulkCreateException if the process fails
   */
  fun replaceAllImprisonmentStatusesForPrisoner(
    prisonNumber: String,
    request: SyncMigrationCreateImprisonmentStatusesRequest,
  ): SyncMigrationBulkCreateImprisonmentStatusesResponse = try {
    transactionTemplate.execute {
      val numberOfDeletedRecords = offenderImprisonmentStatusRepository.deleteAllByPrisonNumber(prisonNumber)

      val imprisonmentStatusIdMappings = request.imprisonmentStatuses.map { imprisonmentStatusCreateRequest ->
        ImprisonmentStatusIdMapping(
          nomisBookingId = imprisonmentStatusCreateRequest.nomisBookingId,
          nomisSequenceNumber = imprisonmentStatusCreateRequest.nomisSequenceNumber,
          dpsId = offenderImprisonmentStatusRepository.save(imprisonmentStatusCreateRequest.toEntity(prisonNumber)).id!!,
        )
      }

      log.debug { "Deleted [$numberOfDeletedRecords] Imprisonment Status records for prisoner [$prisonNumber]" }
      log.debug { "Created [${imprisonmentStatusIdMappings.size}] Imprisonment Status records for prisoner [$prisonNumber]" }

      SyncMigrationBulkCreateImprisonmentStatusesResponse(imprisonmentStatusIdMappings)
    }
  } catch (e: Exception) {
    log.error { "Error replacing Imprisonment Status records as part of sync migration for [$prisonNumber" }
    throw SyncMigrationBulkCreateException(e)
  }

  /**
   * Returns all DPS Imprisonment Status by the prisoner ID
   */
  fun getAllImprisonmentStatusesForPrisoner(prisonNumber: String): ImprisonmentStatusesResponse = ImprisonmentStatusesResponse(
    imprisonmentStatuses = offenderImprisonmentStatusRepository.getAllByPrisonNumber(prisonNumber)
      .map { it.toImprisonmentStatusResponse() },
  )

  /**
   * Returns latest DPS Imprisonment Status by the prisoner ID
   */
  fun getLatestImprisonmentStatusForPrisoner(prisonNumber: String): ImprisonmentStatusResponse = offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber)?.toImprisonmentStatusResponse() ?: throw ImprisonmentStatusEntityNotFoundForPrisonNumberException(prisonNumber)
}
