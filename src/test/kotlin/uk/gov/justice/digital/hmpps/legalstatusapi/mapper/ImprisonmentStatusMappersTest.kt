package uk.gov.justice.digital.hmpps.legalstatusapi.mapper

import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anOffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.aSyncCreateImprisonmentStatusRequest
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.assertThat
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID
import uk.gov.justice.digital.hmpps.legalstatusapi.resource.model.SourceSystem as ApiSourceSystem

class ImprisonmentStatusMappersTest {

  @Nested
  inner class SyncCreateImprisonmentStatusRequestToEntity {
    @Test
    fun `should map request to entity with source LEGACY`() {
      // Given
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
      val actual = request.toEntity()

      // Then
      assertThat(actual)
        .isForPrisonNumber("A1234BC")
        .hasPrisonId("BXI")
        .hasImprisonmentStatus("SENT03")
        .hasSource(SourceSystem.LEGACY)
        .hasComment("A comment")
        .wasCreatedBy("CREATOR")
        .wasCreatedAt(Instant.parse("2026-01-10T09:30:00Z"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(Instant.parse("2026-01-11T10:45:00Z"))
      org.assertj.core.api.Assertions.assertThat(actual.id).isNull()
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
    fun `should convert summer local times using BST`() {
      // Given
      val request = aSyncCreateImprisonmentStatusRequest(
        createdAt = LocalDateTime.parse("2026-07-15T09:30:00"),
        updatedAt = LocalDateTime.parse("2026-07-16T00:30:00"),
      )

      // When
      val actual = request.toEntity()

      // Then
      assertThat(actual)
        .wasCreatedAt(Instant.parse("2026-07-15T08:30:00Z"))
        .wasUpdatedAt(Instant.parse("2026-07-15T23:30:00Z"))
    }
  }

  @Nested
  inner class EntityToImprisonmentStatusResponse {
    @Test
    fun `should map entity to response`() {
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
        createdAt = Instant.parse("2026-01-10T09:30:00Z"),
        updatedBy = "UPDATER",
        updatedAt = Instant.parse("2026-07-15T08:30:00Z"),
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
        .wasCreatedAt(LocalDateTime.parse("2026-01-10T09:30:00"))
        .wasUpdatedBy("UPDATER")
        .wasUpdatedAt(LocalDateTime.parse("2026-07-15T09:30:00"))
    }

    @Test
    fun `should map DPS source`() {
      // Given
      val entity = anOffenderImprisonmentStatusEntity(id = UUID.randomUUID(), source = SourceSystem.DPS)

      // When
      val actual = entity.toImprisonmentStatusResponse()

      // Then
      assertThat(actual).hasSource(ApiSourceSystem.DPS)
    }

    @Test
    fun `should throw given entity has no id`() {
      // Given
      val entity = anOffenderImprisonmentStatusEntity(id = null)

      // When / Then
      assertThatThrownBy { entity.toImprisonmentStatusResponse() }
        .isInstanceOf(IllegalStateException::class.java)
        .hasMessage("Cannot map an Imprisonment Status that has no ID")
    }
  }

  @Test
  fun `should give back the same local time after a round trip`() {
    // Given
    val winter = LocalDateTime.parse("2026-12-01T09:30:00.123456")
    val summer = LocalDateTime.parse("2026-06-01T09:30:00.123456")

    // When / Then
    org.assertj.core.api.Assertions.assertThat(winter.toInstantInLondon().toLocalDateTimeInLondon()).isEqualTo(winter)
    org.assertj.core.api.Assertions.assertThat(summer.toInstantInLondon().toLocalDateTimeInLondon()).isEqualTo(summer)
  }
}
