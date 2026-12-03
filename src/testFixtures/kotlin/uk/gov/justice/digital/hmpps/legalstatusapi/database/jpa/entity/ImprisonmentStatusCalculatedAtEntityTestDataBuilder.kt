package uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity

import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.LocalDateTime

fun anImprisonmentStatusCalculatedAtEntity(
  prisonNumber: String = randomValidPrisonNumber(),
  calculatedAt: LocalDateTime = LocalDateTime.now(),
): ImprisonmentStatusCalculatedAtEntity = ImprisonmentStatusCalculatedAtEntity(
  prisonNumber = prisonNumber,
  calculatedAt = calculatedAt,
)
