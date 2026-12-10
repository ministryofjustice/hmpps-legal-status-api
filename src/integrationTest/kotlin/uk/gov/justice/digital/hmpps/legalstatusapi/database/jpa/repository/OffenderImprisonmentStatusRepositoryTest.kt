package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.mapper.replaceWith
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncUpdateImprisonmentStatusRequest
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat as assertThatEntity

class OffenderImprisonmentStatusRepositoryTest : IntegrationTestBase() {

  @Autowired
  private lateinit var repository: OffenderImprisonmentStatusRepository

  @Autowired
  private lateinit var transactionTemplate: TransactionTemplate

  @BeforeEach
  fun clearOffenderImprisonmentStatuses() {
    repository.deleteAll()
  }

  @Test
  fun `should set audit dates to UK local time with Spring Data auditing given no historic audit values`() {
    // Given
    // There is no AuditorAware bean yet, so createdBy and updatedBy must be set by the test
    val entity = anOffenderImprisonmentStatusEntity(createdBy = "AUSER", updatedBy = "AUSER")
    val before = LocalDateTime.now(ZoneId.of("Europe/London")).truncatedTo(ChronoUnit.MICROS)

    // When
    val saved = repository.saveAndFlush(entity)

    // Then
    val after = LocalDateTime.now(ZoneId.of("Europe/London"))
    val actual = repository.findById(saved.id!!).orElseThrow()
    assertThat(actual.createdAt).isNotNull().isBetween(before, after)
    assertThat(actual.updatedAt).isNotNull().isBetween(before, after)
  }

  @Test
  fun `should keep historic audit values given they are set before the save`() {
    // Given
    val entity = anOffenderImprisonmentStatusEntity().withHistoricAuditValues(
      createdAt = LocalDateTime.parse("2020-01-10T09:30:00"),
      createdBy = "CREATOR",
      updatedAt = LocalDateTime.parse("2020-01-11T10:45:00"),
      updatedBy = "UPDATER",
    )

    // When
    val saved = repository.saveAndFlush(entity)

    // Then
    val actual = repository.findById(saved.id!!).orElseThrow()
    assertThatEntity(actual)
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2020-01-10T09:30:00"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2020-01-11T10:45:00"))
  }

  @Test
  fun `should write replaced values and keep historic audit values given a managed entity is updated`() {
    // Given
    val id = repository.saveAndFlush(
      anOffenderImprisonmentStatusEntity(
        prisonNumber = "A1234BC",
        prisonId = "BXI",
        imprisonmentStatus = "RX",
        source = SourceSystem.DPS,
        comment = "Old comment",
      ).withHistoricAuditValues(
        createdAt = LocalDateTime.parse("2020-01-10T09:30:00"),
        createdBy = "OLD_CREATOR",
        updatedAt = LocalDateTime.parse("2020-01-11T10:45:00"),
        updatedBy = "OLD_UPDATER",
      ),
    ).id!!
    val request = aSyncUpdateImprisonmentStatusRequest(
      prisonNumber = "B5678CD",
      prisonId = "MDI",
      status = "SENT03",
      comment = "New comment",
      createdBy = "CREATOR",
      createdAt = LocalDateTime.parse("2020-07-15T09:30:00"),
      updatedBy = "UPDATER",
      updatedAt = LocalDateTime.parse("2020-07-16T10:45:00"),
    )

    // When
    transactionTemplate.executeWithoutResult {
      repository.findById(id).orElseThrow().replaceWith(request)
    }

    // Then
    val actual = repository.findById(id).orElseThrow()
    assertThatEntity(actual)
      .isForPrisonNumber("B5678CD")
      .hasPrisonId("MDI")
      .hasImprisonmentStatus("SENT03")
      .hasSource(SourceSystem.DPS)
      .hasComment("New comment")
      .wasCreatedBy("CREATOR")
      .wasCreatedAt(LocalDateTime.parse("2020-07-15T09:30:00"))
      .wasUpdatedBy("UPDATER")
      .wasUpdatedAt(LocalDateTime.parse("2020-07-16T10:45:00"))
  }
}
