package uk.gov.justice.digital.hmpps.prisonersearch.resource.model

import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.LocalDate

fun aValidPrisoner(
  prisonNumber: String = randomValidPrisonNumber(),
  prisonId: String? = "BXI",
  receptionDate: LocalDate? = LocalDate.now().minusMonths(6),
  imprisonmentStatus: String? = "AFIXED",
): Prisoner = Prisoner(
  prisonerNumber = prisonNumber,
  prisonId = prisonId,
  receptionDate = receptionDate,
  imprisonmentStatus = imprisonmentStatus,
)
