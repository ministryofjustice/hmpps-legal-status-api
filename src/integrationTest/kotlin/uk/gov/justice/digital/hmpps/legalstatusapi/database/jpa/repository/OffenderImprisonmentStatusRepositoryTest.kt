package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat as assertThatEntity

class OffenderImprisonmentStatusRepositoryTest : IntegrationTestBase() {

  @Autowired
  private lateinit var repository: OffenderImprisonmentStatusRepository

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
}
