package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Transient
import org.springframework.data.annotation.CreatedBy
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedBy
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.LocalDateTime
import java.util.UUID

/**
 * An Imprisonment Status record for a prisoner.
 *
 * Spring Data auditing sets the audit fields. The dates are UK local time (Europe/London) with no time zone.
 * Records that come from NOMIS (sync and migration) are historic data, so they must keep the NOMIS audit values. For
 * these records, call [withHistoricAuditValues] before the save. This applies to inserts and to updates.
 *
 * A sync update replaces all fields except [id] and [source]. So only these two columns are not updatable.
 */
@Entity(name = "OFFENDER_IMPRISONMENT_STATUS")
@EntityListeners(value = [AuditingEntityListener::class])
class OffenderImprisonmentStatusEntity(
  @Column(nullable = false)
  var prisonNumber: String,

  @Column(nullable = false)
  var prisonId: String,

  @Column(nullable = false)
  var imprisonmentStatus: String,

  @Column(nullable = false, updatable = false)
  @Enumerated(EnumType.STRING)
  var source: SourceSystem,

  @Column(nullable = true)
  var comment: String? = null,
) {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(nullable = false, updatable = false)
  var id: UUID? = null

  @Column(nullable = false)
  @CreatedDate
  var createdAt: LocalDateTime? = null

  @Column(nullable = false)
  @CreatedBy
  var createdBy: String? = null

  @Column(nullable = false)
  @LastModifiedDate
  var updatedAt: LocalDateTime? = null

  @Column(nullable = false)
  @LastModifiedBy
  var updatedBy: String? = null

  @Transient
  private var historicAuditValues: HistoricAuditValues? = null

  /**
   * Sets audit values that came from another system (for example NOMIS). Spring Data auditing does not replace them.
   */
  fun withHistoricAuditValues(
    createdAt: LocalDateTime,
    createdBy: String,
    updatedAt: LocalDateTime,
    updatedBy: String,
  ): OffenderImprisonmentStatusEntity = apply {
    historicAuditValues = HistoricAuditValues(createdAt, createdBy, updatedAt, updatedBy)
    applyHistoricAuditValues()
  }

  /**
   * JPA calls entity callback methods after the callbacks of the classes in [EntityListeners]. So this method runs
   * after [AuditingEntityListener] on insert and on update, and writes the historic audit values back, if there are any.
   */
  @PrePersist
  @PreUpdate
  fun applyHistoricAuditValues() {
    historicAuditValues?.let {
      createdAt = it.createdAt
      createdBy = it.createdBy
      updatedAt = it.updatedAt
      updatedBy = it.updatedBy
    }
  }

  private data class HistoricAuditValues(
    val createdAt: LocalDateTime,
    val createdBy: String,
    val updatedAt: LocalDateTime,
    val updatedBy: String,
  )
}
