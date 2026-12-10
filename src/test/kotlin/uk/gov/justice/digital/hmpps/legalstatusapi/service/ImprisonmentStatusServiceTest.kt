package uk.gov.justice.digital.hmpps.legalstatusapi.service

import jakarta.persistence.EntityNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.given
import org.mockito.kotlin.verify
import uk.gov.justice.digital.hmpps.legalstatusapi.aValidReference
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.service.Exceptions.ImprisonmentStatusEntityNotFoundException
import java.time.LocalDateTime
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

@ExtendWith(MockitoExtension::class)
class ImprisonmentStatusServiceTest {

  @InjectMocks
  private lateinit var service: ImprisonmentStatusService

  @Mock
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @Test
  fun `should get Imprisonment Status by its ID`() {
    // Given
    val id = aValidReference()
    val prisonNumber = randomValidPrisonNumber()
    val createdAndUpdatedAt = LocalDateTime.now().minusMinutes(1)

    val offenderImprisonmentStatusEntity = anOffenderImprisonmentStatusEntity(
      id = id,
      prisonNumber = prisonNumber,
      prisonId = "BXI",
      imprisonmentStatus = "SENT03",
      source = SourceSystem.DPS,
      comment = "A comment",
      createdAt = createdAndUpdatedAt,
      createdBy = "AUSER",
      updatedAt = createdAndUpdatedAt,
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
      .wasCreatedAt(createdAndUpdatedAt)
      .wasUpdatedBy("AUSER")
      .wasUpdatedAt(createdAndUpdatedAt)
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
