package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

fun aLegacyImprisonmentStatusResult(
  prisonNumber: String = randomValidPrisonNumber(),
  prisonId: String = "BXI",
  notCalculatedReason: NotCalculatedReason? = null,
  nomisImprisonmentStatus: String? = "SENT03",
  receptionDate: LocalDate? = LocalDate.now().minusMonths(6),
  previousPeriodConcludedAt: LocalDateTime? = LocalDateTime.parse("2025-01-20T09:00:00"),
  currentPeriodConcludedAt: LocalDateTime? = null,
  chargesWindowStart: LocalDate? = LocalDate.parse("2025-01-21"),
  sentencingData: LegacySentencingData = LegacySentencingData(
    sentences = listOf(aLegacySentence(offence = anOffence(offenceCode = "TH68010"))),
    unSentencedOffences = listOf(anOffence(offenceCode = "TH68010"), anOffence(offenceCode = "CJ88116", outcomeCode = "4565")),
  ),
  calculation: ImprisonmentStatusCalculation? = ImprisonmentStatusCalculation(ImprisonmentStatus.SENT03, "TH68010", CalculatedFrom.SENTENCE),
  rasData: String = """{"personCharges": {"charges": []}, "sentenceTypeDetails": {}}""",
  calculatedAt: Instant = Instant.now(),
  bookingId: String? = "1226669",
): LegacyImprisonmentStatusResult = LegacyImprisonmentStatusResult(
  prisonNumber = prisonNumber,
  prisonId = prisonId,
  notCalculatedReason = notCalculatedReason,
  nomisImprisonmentStatus = nomisImprisonmentStatus,
  receptionDate = receptionDate,
  previousPeriodConcludedAt = previousPeriodConcludedAt,
  currentPeriodConcludedAt = currentPeriodConcludedAt,
  chargesWindowStart = chargesWindowStart,
  sentencingData = sentencingData,
  calculation = calculation,
  rasData = rasData,
  calculatedAt = calculatedAt,
  bookingId = bookingId,
)
