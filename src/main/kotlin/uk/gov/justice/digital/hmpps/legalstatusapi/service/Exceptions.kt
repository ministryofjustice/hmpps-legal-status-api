package uk.gov.justice.digital.hmpps.legalstatusapi.service

import java.util.UUID

object Exceptions {
  class ImprisonmentStatusEntityNotFoundException(val id: UUID) : RuntimeException("Imprisonment Status entity with id [$id] not found")

  class ImprisonmentStatusEntityNotFoundForPrisonNumberException(val prisonNumber: String) : RuntimeException("Imprisonment Status entity for prison number [$prisonNumber] not found")

  class SyncMigrationBulkCreateException(cause: Exception) : RuntimeException(cause)
}
