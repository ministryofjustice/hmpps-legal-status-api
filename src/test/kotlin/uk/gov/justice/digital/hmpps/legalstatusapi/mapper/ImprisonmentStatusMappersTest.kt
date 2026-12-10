package uk.gov.justice.digital.hmpps.legalstatusapi.mapper

import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncMigrationImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncUpdateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.time.LocalDateTime
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat as assertThatObject
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

class ImprisonmentStatusMappersTest {

  @Nested
  inner class SyncCreateImprisonmentStatusRequestToEntity {
    @Test
    fun `should map request to entity with source LEGACY and unchanged audit times`() {
      // Given
      val request = aSyncCreateImprisonmentStatusRequest(
        prisonNumber = "A1234BC",
        prisonId = "BXI",
        status = "SENT03",
        comment = "A comment",
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
      )

      // When
      val actual = request.toEntity()

      // Then
      assertThat(actual)
        .isForPrisonNumber("A1234BC")
        .hasPrisonId("BXI")
        .hasImprisonmentStatus("SENT03")
        .hasSource(SourceSystem.LEGACY)
        .hasComment("A comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
      assertThatObject(actual.id).isNull()
    }

    @Test
    fun `should map request without comment`() {
      // Given
      val request = aSyncCreateImprisonmentStatusRequest(comment = null)

      // When
      val actual = request.toEntity()

      // Then
      assertThat(actual).hasNoComment()
    }

    @Test
    fun `should keep the request audit values after Spring Data auditing has set them`() {
      // Given
      val entity = aSyncCreateImprisonmentStatusRequest(
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-01-10T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-01-11T10:45:00"),
      ).toEntity()

      // Simulate AuditingEntityListener, which runs before the entity's own @PrePersist callback
      entity.createdAt = LocalDateTime.parse("2030-01-01T00:00:00")
      entity.updatedAt = LocalDateTime.parse("2030-01-01T00:00:00")

      // When
      entity.applyHistoricAuditValues()

      // Then
      assertThat(entity)
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-01-10T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-01-11T10:45:00"))
    }
  }

  @Nested
  inner class EntityToImprisonmentStatusResponse {
    @Test
    fun `should map entity to response with unchanged audit times`() {
      // Given
      val id = UUID.randomUUID()
      val entity = anOffenderImprisonmentStatusEntity(
        id = id,
        prisonNumber = "A1234BC",
        prisonId = "BXI",
        imprisonmentStatus = "SENT03",
        source = SourceSystem.LEGACY,
        comment = "A comment",
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
      )

      // When
      val actual = entity.toImprisonmentStatusResponse()

      // Then
      assertThat(actual)
        .hasId(id)
        .isForPrisonNumber("A1234BC")
        .hasPrisonId("BXI")
        .hasStatus("SENT03")
        .hasSource(ApiSourceSystem.LEGACY)
        .hasComment("A comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    }

    @Test
    fun `should throw given entity has no id`() {
      // Given
      val entity = aSavedEntity().apply { id = null }

      // When / Then
      assertThatThrownBy { entity.toImprisonmentStatusResponse() }
        .isInstanceOf(IllegalStateException::class.java)
        .hasMessage("Cannot map an Imprisonment Status that has no id")
    }

    @Test
    fun `should throw given entity has no audit values`() {
      // Given
      val entity = aSavedEntity().apply { createdAt = null }

      // When / Then
      assertThatThrownBy { entity.toImprisonmentStatusResponse() }
        .isInstanceOf(IllegalStateException::class.java)
        .hasMessage("Cannot map an Imprisonment Status that has no createdAt")
    }

    private fun aSavedEntity() = anOffenderImprisonmentStatusEntity(
      id = UUID.randomUUID(),
      createdBy = "CREATOR",
      createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
      updatedBy = "UPDATER",
      updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
    )
  }

  @Nested
  inner class SourceSystemToApiSourceSystem {
    @ParameterizedTest
    @EnumSource(SourceSystem::class)
    fun `should map every entity source system to the API source system with the same name`(source: SourceSystem) {
      // When
      val actual = source.toApiSourceSystem()

      // Then
      assertThatObject(actual.name).isEqualTo(source.name)
    }
  }

  @Nested
  inner class SyncMigrationCreateImprisonmentStatusRequestToEntity {
    @Test
    fun `should map request to entity with source LEGACY and unchanged audit times`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val request = aSyncMigrationImprisonmentStatusRequest(
        prisonNumber = prisonNumber,
        prisonId = "BXI",
        status = "SENT03",
        comment = "A comment",
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
      )

      // When
      val actual = request.toEntity(prisonNumber)

      // Then
      assertThat(actual)
        .isForPrisonNumber(prisonNumber)
        .hasPrisonId("BXI")
        .hasImprisonmentStatus("SENT03")
        .hasSource(SourceSystem.LEGACY)
        .hasComment("A comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
      assertThatObject(actual.id).isNull()
    }

    @Test
    fun `should map request without comment`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val request = aSyncMigrationImprisonmentStatusRequest(prisonNumber = prisonNumber, comment = null)

      // When
      val actual = request.toEntity(prisonNumber)

      // Then
      assertThat(actual).hasNoComment()
    }

    @Test
    fun `should keep the request audit values after Spring Data auditing has set them`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()

      val entity = aSyncMigrationImprisonmentStatusRequest(
        createdBy = "CREATOR",
        createdAt = LocalDateTime.parse("2026-01-10T09:30:00"),
        updatedBy = "UPDATER",
        updatedAt = LocalDateTime.parse("2026-01-11T10:45:00"),
      ).toEntity(prisonNumber)

      // Simulate AuditingEntityListener, which runs before the entity's own @PrePersist callback
      entity.createdAt = LocalDateTime.parse("2030-01-01T00:00:00")
      entity.updatedAt = LocalDateTime.parse("2030-01-01T00:00:00")

      // When
      entity.applyHistoricAuditValues()

      // Then
      assertThat(entity)
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-01-10T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-01-11T10:45:00"))
    }
  }

  @Nested
  inner class ReplaceEntityWithSyncUpdateImprisonmentStatusRequest {
    @Test
    fun `should replace all fields from the request and keep the id and source`() {
      // Given
      val id = UUID.randomUUID()
      val entity = anOffenderImprisonmentStatusEntity(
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
      // Summer dates, so a zone conversion to UTC would change the hour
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
      val actual = entity.replaceWith(request)

      // Then
      assertThatObject(actual).isSameAs(entity)
      assertThatObject(actual.id).isEqualTo(id)
      assertThat(actual)
        .isForPrisonNumber("B5678CD")
        .hasPrisonId("MDI")
        .hasImprisonmentStatus("SENT03")
        .hasSource(SourceSystem.DPS)
        .hasComment("New comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    }

    @Test
    fun `should clear the comment given request has no comment`() {
      // Given
      val entity = anOffenderImprisonmentStatusEntity(comment = "Old comment")
      val request = aSyncUpdateImprisonmentStatusRequest(comment = null)

      // When
      val actual = entity.replaceWith(request)

      // Then
      assertThat(actual).hasNoComment()
    }

    @Test
    fun `should keep the request audit values after Spring Data auditing has set them on update`() {
      // Given
      val entity = anOffenderImprisonmentStatusEntity().replaceWith(
        aSyncUpdateImprisonmentStatusRequest(
          createdBy = "CREATOR",
          createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
          updatedBy = "UPDATER",
          updatedAt = LocalDateTime.parse("2026-07-16T10:45:00"),
        ),
      )

      // Simulate AuditingEntityListener, which runs before the entity's own @PreUpdate callback
      entity.updatedAt = LocalDateTime.parse("2030-01-01T00:00:00")
      entity.updatedBy = "SPRING_AUDITOR"

      // When
      entity.applyHistoricAuditValues()

      // Then
      assertThat(entity)
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-16T10:45:00"))
    }
  }
}
