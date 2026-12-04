package uk.gov.justice.digital.hmpps.legalstatusapi.service.sync

import jakarta.persistence.EntityNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.given
import org.mockito.kotlin.verify
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.OptimisticLockingFailureException
import uk.gov.justice.digital.hmpps.legalstatusapi.aValidReference
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundException
import java.time.LocalDateTime
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

@ExtendWith(MockitoExtension::class)
class ImprisonmentStatusSyncServiceTest {

  @InjectMocks
  private lateinit var service: ImprisonmentStatusSyncService

  @Mock
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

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
  fun `should rethrow given repository throws DataIntegrityViolationException`() {
    // Given
    given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
      .willThrow(DataIntegrityViolationException("FK violation"))

    // When / Then
    assertThatThrownBy { service.createImprisonmentStatus(aSyncCreateImprisonmentStatusRequest()) }
      .isInstanceOf(DataIntegrityViolationException::class.java)
  }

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
