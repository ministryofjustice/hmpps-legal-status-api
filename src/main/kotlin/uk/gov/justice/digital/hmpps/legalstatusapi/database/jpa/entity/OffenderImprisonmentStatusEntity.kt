package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import java.time.Instant
import java.util.UUID

/**
 * An Imprisonment Status record for a prisoner.
 *
 * The audit fields are set by the caller, not by Spring Data auditing. Records that come from NOMIS (sync and
 * migration) must keep the NOMIS audit values.
 */
@Entity(name = "OFFENDER_IMPRISONMENT_STATUS")
class OffenderImprisonmentStatusEntity(
  @Column(nullable = false, updatable = false)
  var prisonNumber: String,

  @Column(nullable = false, updatable = false)
  var prisonId: String,

  @Column(nullable = false, updatable = false)
  var imprisonmentStatus: String,

  @Column(nullable = false, updatable = false)
  @Enumerated(EnumType.STRING)
  var source: SourceSystem,

  @Column(nullable = true, updatable = false)
  var comment: String? = null,

  @Column(nullable = false, updatable = false)
  var createdAt: Instant,

  @Column(nullable = false, updatable = false)
  var createdBy: String,

  @Column(nullable = false, updatable = false)
  var updatedAt: Instant,

  @Column(nullable = false, updatable = false)
  var updatedBy: String,
) {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(nullable = false, updatable = false)
  var id: UUID? = null
}
