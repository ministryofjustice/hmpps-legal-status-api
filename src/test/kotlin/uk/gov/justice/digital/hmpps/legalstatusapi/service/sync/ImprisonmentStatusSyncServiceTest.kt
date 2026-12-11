package uk.gov.justice.digital.hmpps.legalstatusapi.service.sync

import jakarta.persistence.EntityNotFoundException
import jakarta.validation.ValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.given
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.SimpleTransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.legalstatusapi.aValidReference
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.ImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusesRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncUpdateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundException
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundForPrisonNumberException
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.SyncMigrationBulkCreateException
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

class ImprisonmentStatusSyncServiceTest {

  private val offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository = mock()

  private val imprisonmentStatusRepository: ImprisonmentStatusRepository = mock()

  private val transactionManager: PlatformTransactionManager = mock()

  private val service = ImprisonmentStatusSyncService(
    offenderImprisonmentStatusRepository,
    imprisonmentStatusRepository,
    TransactionTemplate(transactionManager),
  )

  @BeforeEach
  fun setUp() {
    given(transactionManager.getTransaction(anyOrNull())).willReturn(SimpleTransactionStatus())
    given(imprisonmentStatusRepository.existsById(any())).willReturn(true)
  }

  @Nested
  inner class CreateImprisonmentStatus {
    @Test
    fun `should save mapped entity and return mapped saved entity`() {
      // Given
      val generatedId = UUID.randomUUID()
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>())).willAnswer {
        (it.arguments[0] as OffenderImprisonmentStatusEntity).apply { id = generatedId }
      }

      val request = aSyncCreateImprisonmentStatusRequest(
        prisonNumber = "A1234BC",
        prisonId = "BXI",
        status = "SENT03",
        comment = "A comment",
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-01-10T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-01-11T10:45:00"),
      )

      // When
      val actual = service.createImprisonmentStatus(request)

      // Then
      val captor = argumentCaptor<OffenderImprisonmentStatusEntity>()
      verify(offenderImprisonmentStatusRepository).save(captor.capture())
      assertThat(captor.firstValue)
        .isForPrisonNumber("A1234BC")
        .hasPrisonId("BXI")
        .hasImprisonmentStatus("SENT03")
        .hasSource(SourceSystem.LEGACY)
        .hasComment("A comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-01-10T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-01-11T10:45:00"))

      assertThat(actual)
        .hasId(generatedId)
        .isForPrisonNumber("A1234BC")
        .hasPrisonId("BXI")
        .hasStatus("SENT03")
        .hasSource(ApiSourceSystem.LEGACY)
        .hasComment("A comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-01-10T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-01-11T10:45:00"))
    }

    @Test
    fun `should throw ValidationException and save nothing given unknown Imprisonment Status value`() {
      // Given
      given(imprisonmentStatusRepository.existsById("NOT_A_STATUS")).willReturn(false)

      // When / Then
      assertThatThrownBy { service.createImprisonmentStatus(aSyncCreateImprisonmentStatusRequest(status = "NOT_A_STATUS")) }
        .isInstanceOf(ValidationException::class.java)
        .hasMessage("Unknown Imprisonment Status [NOT_A_STATUS]")
      verify(offenderImprisonmentStatusRepository, never()).save(any<OffenderImprisonmentStatusEntity>())
    }

    @Test
    fun `should rethrow given repository throws DataIntegrityViolationException`() {
      // Given
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
        .willThrow(DataIntegrityViolationException("FK violation"))

      // When / Then
      assertThatThrownBy { service.createImprisonmentStatus(aSyncCreateImprisonmentStatusRequest()) }
        .isInstanceOf(DataIntegrityViolationException::class.java)
    }
  }

  @Nested
  inner class GetImprisonmentStatus {
    @Test
    fun `should get Imprisonment Status by its ID`() {
      // Given
      val id = aValidReference()
      val prisonNumber = randomValidPrisonNumber()
      val createdAt = LocalDateTime.now().minusMinutes(1)
      val updatedAt = createdAt

      val offenderImprisonmentStatusEntity = anOffenderImprisonmentStatusEntity(
        id = id,
        prisonNumber = prisonNumber,
        prisonId = "BXI",
        imprisonmentStatus = "SENT03",
        source = SourceSystem.DPS,
        comment = "A comment",
        createdAt = createdAt,
        createdBy = "AUSER",
        updatedAt = updatedAt,
        updatedBy = "AUSER",
      )
      given(offenderImprisonmentStatusRepository.getReferenceById(any()))
        .willReturn(offenderImprisonmentStatusEntity)

      // When
      val actual = service.getImprisonmentStatus(id)

      // Then
      verify(offenderImprisonmentStatusRepository).getReferenceById(id)
      assertThat(actual)
        .hasId(id)
        .isForPrisonNumber(prisonNumber)
        .hasPrisonId("BXI")
        .hasStatus("SENT03")
        .hasSource(ApiSourceSystem.DPS)
        .hasComment("A comment")
        .wasCreatedBy("AUSER")
        .wasCreatedAt(createdAt)
        .wasUpdatedBy("AUSER")
        .wasUpdatedAt(updatedAt)
    }

    @Test
    fun `should not get Imprisonment Status given it doesnt exist`() {
      // Given
      val id = aValidReference()

      given(offenderImprisonmentStatusRepository.getReferenceById(any()))
        .willThrow(EntityNotFoundException("Entity with id $id not found"))

      // When
      val actual = catchThrowableOfType(ImprisonmentStatusEntityNotFoundException::class.java, {
        service.getImprisonmentStatus(id)
      })

      // Then
      verify(offenderImprisonmentStatusRepository).getReferenceById(id)
      assertThat(actual.id).isEqualTo(id)
    }
  }

  @Nested
  inner class UpdateImprisonmentStatus {
    @Test
    fun `should replace existing entity with the request values and return the mapped saved entity`() {
      // Given
      val id = aValidReference()
      val existing = anOffenderImprisonmentStatusEntity(
        id = id,
        prisonNumber = "A1234BC",
        prisonId = "BXI",
        imprisonmentStatus = "RX",
        source = SourceSystem.DPS,
        comment = "Old comment",
        createdAt = LocalDateTime.parse("2026-01-10T09:30:00"),
        createdBy = "OLD_CREATOR",
        updatedAt = LocalDateTime.parse("2026-01-11T10:45:00"),
        updatedBy = "OLD_UPDATER",
      )
      given(offenderImprisonmentStatusRepository.findById(id)).willReturn(Optional.of(existing))
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>())).willAnswer { it.arguments[0] }

      val request = aSyncUpdateImprisonmentStatusRequest(
        prisonNumber = "B5678CD",
        prisonId = "MDI",
        status = "SENT03",
        comment = "New comment",
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
      )

      // When
      val actual = service.updateImprisonmentStatus(id, request)

      // Then
      val captor = argumentCaptor<OffenderImprisonmentStatusEntity>()
      verify(offenderImprisonmentStatusRepository).save(captor.capture())
      assertThat(captor.firstValue.id).isEqualTo(id)
      assertThat(captor.firstValue)
        .isForPrisonNumber("B5678CD")
        .hasPrisonId("MDI")
        .hasImprisonmentStatus("SENT03")
        .hasSource(SourceSystem.DPS)
        .hasComment("New comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))

      assertThat(actual)
        .hasId(id)
        .isForPrisonNumber("B5678CD")
        .hasPrisonId("MDI")
        .hasStatus("SENT03")
        .hasSource(ApiSourceSystem.DPS)
        .hasComment("New comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    }

    @Test
    fun `should not update Imprisonment Status given it doesnt exist`() {
      // Given
      val id = aValidReference()
      given(offenderImprisonmentStatusRepository.findById(id)).willReturn(Optional.empty())

      // When
      val actual = catchThrowableOfType(ImprisonmentStatusEntityNotFoundException::class.java, {
        service.updateImprisonmentStatus(id, aSyncUpdateImprisonmentStatusRequest())
      })

      // Then
      assertThat(actual.id).isEqualTo(id)
      verify(offenderImprisonmentStatusRepository, never()).save(any<OffenderImprisonmentStatusEntity>())
    }

    @Test
    fun `should throw ValidationException and update nothing given unknown Imprisonment Status value`() {
      // Given
      val id = aValidReference()
      given(imprisonmentStatusRepository.existsById("NOT_A_STATUS")).willReturn(false)

      // When / Then
      assertThatThrownBy {
        service.updateImprisonmentStatus(id, aSyncUpdateImprisonmentStatusRequest(status = "NOT_A_STATUS"))
      }
        .isInstanceOf(ValidationException::class.java)
        .hasMessage("Unknown Imprisonment Status [NOT_A_STATUS]")
      verify(offenderImprisonmentStatusRepository, never()).save(any<OffenderImprisonmentStatusEntity>())
    }

    @Test
    fun `should rethrow DataIntegrityViolationException and not treat it as not found`() {
      // Given
      val id = aValidReference()
      given(offenderImprisonmentStatusRepository.findById(id))
        .willReturn(Optional.of(anOffenderImprisonmentStatusEntity(id = id)))
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
        .willThrow(DataIntegrityViolationException("FK violation"))

      // When / Then
      assertThatThrownBy { service.updateImprisonmentStatus(id, aSyncUpdateImprisonmentStatusRequest()) }
        .isInstanceOf(DataIntegrityViolationException::class.java)
    }
  }

  @Nested
  inner class DeleteImprisonmentStatus {
    @Test
    fun `should delete Imprisonment Status by its ID`() {
      // Given
      val id = aValidReference()

      // When
      service.deleteImprisonmentStatus(id)

      // Then
      verify(offenderImprisonmentStatusRepository).deleteById(id)
    }

    @Test
    fun `should not delete Imprisonment Status given it doesnt exist`() {
      // Given
      val id = aValidReference()

      given(offenderImprisonmentStatusRepository.deleteById(any()))
        .willThrow(OptimisticLockingFailureException("Entity with id $id not found"))

      // When
      val actual = catchThrowableOfType(ImprisonmentStatusEntityNotFoundException::class.java, {
        service.deleteImprisonmentStatus(id)
      })

      // Then
      verify(offenderImprisonmentStatusRepository).deleteById(id)
      assertThat(actual.id).isEqualTo(id)
    }
  }

  @Nested
  inner class ReplaceAllImprisonmentStatusesForPrisoner {
    @Test
    fun `should replace Imprisonment Statuses and return the mapping IDs`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()

      val request = aSyncMigrationImprisonmentStatusesRequest(
        imprisonmentStatuses = listOf(
          aSyncMigrationImprisonmentStatusRequest(
            nomisBookingId = 123456,
            nomisSequenceNumber = 1,
          ),
          aSyncMigrationImprisonmentStatusRequest(
            nomisBookingId = 123456,
            nomisSequenceNumber = 2,
          ),
        ),
      )

      given(offenderImprisonmentStatusRepository.deleteAllByPrisonNumber(any())).willReturn(2)

      val expectedDpsId1 = UUID.randomUUID()
      val expectedDpsId2 = UUID.randomUUID()
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
        .willReturn(
          anOffenderImprisonmentStatusEntity(id = expectedDpsId1),
          anOffenderImprisonmentStatusEntity(id = expectedDpsId2),
        )

      // When
      val actual = service.replaceAllImprisonmentStatusesForPrisoner(prisonNumber, request)

      // Then
      verify(offenderImprisonmentStatusRepository).deleteAllByPrisonNumber(prisonNumber)
      verify(offenderImprisonmentStatusRepository, times(2)).save(any<OffenderImprisonmentStatusEntity>())

      assertThat(actual)
        .hasNumberOfCreatedIdMappings(2)
        .idMapping(1) {
          it.hasNomisBookingId(123456)
            .hasNomisSequenceNumber(1)
            .hasDpsId(expectedDpsId1)
        }
        .idMapping(2) {
          it.hasNomisBookingId(123456)
            .hasNomisSequenceNumber(2)
            .hasDpsId(expectedDpsId2)
        }
    }

    @Test
    fun `should not replace Imprisonment Statuses given database throws an exception`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()

      val request = aSyncMigrationImprisonmentStatusesRequest(
        imprisonmentStatuses = listOf(
          aSyncMigrationImprisonmentStatusRequest(
            nomisBookingId = 123456,
            nomisSequenceNumber = 1,
          ),
        ),
      )

      val exception = DataIntegrityViolationException("Some database error when writing a record")
      given(offenderImprisonmentStatusRepository.deleteAllByPrisonNumber(any())).willThrow(exception)

      // When
      val actual = catchThrowableOfType(SyncMigrationBulkCreateException::class.java, {
        service.replaceAllImprisonmentStatusesForPrisoner(prisonNumber, request)
      })

      // Then
      verify(offenderImprisonmentStatusRepository).deleteAllByPrisonNumber(prisonNumber)
      assertThat(actual).hasCause(exception)
    }
  }

  @Nested
  inner class GetAllImprisonmentStatusesForPrisoner {
    @Test
    fun `should get Imprisonment Statuses`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val createdAt = LocalDateTime.now().minusMinutes(1)
      val updatedAt = createdAt

      val imprisonmentStatusId1 = aValidReference()
      val imprisonmentStatusId2 = aValidReference()
      val offenderImprisonmentStatusEntities = listOf(
        anOffenderImprisonmentStatusEntity(
          id = imprisonmentStatusId1,
          prisonNumber = prisonNumber,
          comment = "A comment",
          createdAt = createdAt,
          createdBy = "AUSER",
          updatedAt = updatedAt,
          updatedBy = "AUSER",
        ),
        anOffenderImprisonmentStatusEntity(
          id = imprisonmentStatusId2,
          prisonNumber = prisonNumber,
          comment = "A comment",
          createdAt = createdAt,
          createdBy = "AUSER",
          updatedAt = updatedAt,
          updatedBy = "AUSER",
        ),
      )
      given(offenderImprisonmentStatusRepository.getAllByPrisonNumber(any()))
        .willReturn(offenderImprisonmentStatusEntities)

      // When
      val actual = service.getAllImprisonmentStatusesForPrisoner(prisonNumber)

      // Then
      verify(offenderImprisonmentStatusRepository).getAllByPrisonNumber(prisonNumber)

      assertThat(actual)
        .hasNumberOfImprisonmentStatuses(2)
        .imprisonmentStatus(1) {
          it.isForPrisonNumber(prisonNumber)
            .hasId(imprisonmentStatusId1)
        }
        .imprisonmentStatus(2) {
          it.isForPrisonNumber(prisonNumber)
            .hasId(imprisonmentStatusId2)
        }
    }
  }

  @Nested
  inner class GetLatestImprisonmentStatusForPrisoner {
    @Test
    fun `should get latest Imprisonment Status by prisoner number`() {
      // Given
      val id = aValidReference()
      val prisonNumber = randomValidPrisonNumber()
      val createdAt = LocalDateTime.now().minusMinutes(1)
      val updatedAt = createdAt

      val offenderImprisonmentStatusEntity = anOffenderImprisonmentStatusEntity(
        id = id,
        prisonNumber = prisonNumber,
        prisonId = "BXI",
        imprisonmentStatus = "SENT03",
        source = SourceSystem.DPS,
        comment = "A comment",
        createdAt = createdAt,
        createdBy = "AUSER",
        updatedAt = updatedAt,
        updatedBy = "AUSER",
      )
      given(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(any()))
        .willReturn(offenderImprisonmentStatusEntity)

      // When
      val actual = service.getLatestImprisonmentStatusForPrisoner(prisonNumber)

      // Then
      verify(offenderImprisonmentStatusRepository).findLatestByPrisonNumber(prisonNumber)
      assertThat(actual)
        .hasId(id)
        .isForPrisonNumber(prisonNumber)
        .hasPrisonId("BXI")
        .hasStatus("SENT03")
        .hasSource(ApiSourceSystem.DPS)
        .hasComment("A comment")
        .wasCreatedBy("AUSER")
        .wasCreatedAt(createdAt)
        .wasUpdatedBy("AUSER")
        .wasUpdatedAt(updatedAt)
    }

    @Test
    fun `should not get Imprisonment Status given it doesnt exist for prisoner number`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()

      given(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(any()))
        .willReturn(null)

      // When
      val actual = catchThrowableOfType(
        ImprisonmentStatusEntityNotFoundForPrisonNumberException::class.java,
      ) {
        service.getLatestImprisonmentStatusForPrisoner(prisonNumber)
      }

      // Then
      verify(offenderImprisonmentStatusRepository).findLatestByPrisonNumber(prisonNumber)
      assertThat(actual.prisonNumber).isEqualTo(prisonNumber)
    }
  }
}
