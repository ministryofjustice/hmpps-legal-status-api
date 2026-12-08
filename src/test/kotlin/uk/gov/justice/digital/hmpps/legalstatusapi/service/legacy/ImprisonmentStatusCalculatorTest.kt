package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.junit.jupiter.MockitoSettings
import org.mockito.kotlin.any
import org.mockito.kotlin.given
import org.mockito.kotlin.verify
import org.mockito.quality.Strictness
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.ADIMP_ORA20
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.ALP
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.FTR_56ORA
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.LR
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.SENT03
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.TRL
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus.UNKNOWN
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatusMappingEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.repository.ImprisonmentStatusMappingRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy.CalculatedFrom.CHARGE_OUTCOME
import uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy.CalculatedFrom.SENTENCE
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.LatestRecallType.FTR_56
import java.util.UUID

@ExtendWith(MockitoExtension::class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ImprisonmentStatusCalculatorTest {

  @InjectMocks
  private lateinit var calculator: ImprisonmentStatusCalculator

  @Mock
  private lateinit var imprisonmentStatusMappingRepository: ImprisonmentStatusMappingRepository

  @Mock
  private lateinit var offenceSeverityProvider: OffenceSeverityProvider

  @Nested
  inner class FromSentences {

    @Test
    fun `should calculate status from a single mapped sentence`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenSeverities("TH68010" to 50)
      val sentencingData = LegacySentencingData(
        sentences = listOf(aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "TH68010"))),
        unSentencedOffences = listOf(anOffence(offenceCode = "TH68010")),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(SENT03, "TH68010", SENTENCE))
    }

    @Test
    fun `should choose the sentence whose status has the lowest rank`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03) // rank 110
      givenSentenceMapping("1991", "ALP", ALP) // rank 10
      givenSeverities("OFF001" to 1, "OFF002" to 99)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "OFF001"), sentenceLengthDays = 1826),
          aLegacySentence(sentenceCategory = "1991", sentenceCalcType = "ALP", offence = anOffence(offenceCode = "OFF002")),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(ALP, "OFF002", SENTENCE))
    }

    @Test
    fun `should choose the longest sentence given statuses with the same rank`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03) // rank 110
      givenSentenceMapping("2020", "ADIMP_ORA", ADIMP_ORA20) // rank 110
      givenSeverities("OFF001" to 1, "OFF002" to 99)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "OFF001"), sentenceLengthDays = 365),
          aLegacySentence(sentenceCategory = "2020", sentenceCalcType = "ADIMP_ORA", offence = anOffence(offenceCode = "OFF002"), sentenceLengthDays = 730),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(ADIMP_ORA20, "OFF002", SENTENCE))
    }

    @Test
    fun `should choose a sentence with a length over one without, given statuses with the same rank`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenSentenceMapping("2020", "ADIMP_ORA", ADIMP_ORA20)
      givenSeverities("OFF001" to 1, "OFF002" to 99)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "OFF001"), sentenceLengthDays = null),
          aLegacySentence(sentenceCategory = "2020", sentenceCalcType = "ADIMP_ORA", offence = anOffence(offenceCode = "OFF002"), sentenceLengthDays = 1),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(ADIMP_ORA20, "OFF002", SENTENCE))
    }

    @Test
    fun `should choose the sentence with the most severe offence given statuses with the same rank and length`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenSentenceMapping("2020", "ADIMP_ORA", ADIMP_ORA20)
      givenSeverities("LESS01" to 80, "MORE01" to 20)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "LESS01")),
          aLegacySentence(sentenceCategory = "2020", sentenceCalcType = "ADIMP_ORA", offence = anOffence(offenceCode = "MORE01")),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(ADIMP_ORA20, "MORE01", SENTENCE))
    }

    @Test
    fun `should choose the first sentence given statuses with the same rank, length and offence severity`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenSentenceMapping("2020", "ADIMP_ORA", ADIMP_ORA20)
      givenSeverities("OFF001" to 50, "OFF002" to 50)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(sentenceCategory = "2020", sentenceCalcType = "ADIMP_ORA", offence = anOffence(offenceCode = "OFF002")),
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "OFF001")),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(ADIMP_ORA20, "OFF002", SENTENCE))
    }

    @Test
    fun `should choose a sentence for an offence with a severity over one without`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenSeverities("TH68010" to 90)
      val sentencingData = LegacySentencingData(
        sentences = listOf(aLegacySentence(offence = anOffence(offenceCode = "SX56025-029N")), aLegacySentence(offence = anOffence(offenceCode = "TH68010"))),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(SENT03, "TH68010", SENTENCE))
    }

    @Test
    fun `should still calculate status from sentences given none of their offences have a severity`() {
      // Deliberate difference from NOMIS, which would fall back to the charge outcome calculation
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenResultCodeMapping("4565", TRL)
      givenSeverities()
      val sentencingData = LegacySentencingData(
        sentences = listOf(aLegacySentence(offence = anOffence(offenceCode = "SX56087-088N")), aLegacySentence(offence = anOffence(offenceCode = "SX56025-029N"))),
        unSentencedOffences = listOf(anOffence(offenceCode = "SX56025-029N", outcomeCode = "4565")),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(SENT03, "SX56087-088N", SENTENCE))
    }

    @Test
    fun `should ignore sentences with no mapping`() {
      // Given
      givenSentenceMapping("2003", "ADIMP", SENT03)
      givenSeverities("OFF001" to 1, "OFF002" to 99)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "UNMAPPED", offence = anOffence(offenceCode = "OFF001")),
          aLegacySentence(sentenceCategory = "2003", sentenceCalcType = "ADIMP", offence = anOffence(offenceCode = "OFF002")),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(SENT03, "OFF002", SENTENCE))
      verify(imprisonmentStatusMappingRepository).findBySentenceCategoryAndSentenceCalcType("2003", "UNMAPPED")
      verify(imprisonmentStatusMappingRepository).findBySentenceCategoryAndSentenceCalcType("2003", "ADIMP")
    }

    @Test
    fun `should calculate from charge outcomes given no sentence has a mapping`() {
      // Given
      givenResultCodeMapping("4565", TRL)
      val sentencingData = LegacySentencingData(
        sentences = listOf(aLegacySentence(sentenceCalcType = "UNMAPPED", offence = anOffence(offenceCode = "TH68010"))),
        unSentencedOffences = listOf(anOffence(offenceCode = "TH68010", outcomeCode = "4565")),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(TRL, "TH68010", CHARGE_OUTCOME))
    }

    @Test
    fun `should get mappings by sentenceCalcType only given sentence is a recall with an unknown sentenceCategory`() {
      // Given
      givenSentenceMapping("FTR_56ORA", FTR_56ORA)
      givenSeverities("OFF001" to 1)
      val sentencingData = LegacySentencingData(
        sentences = listOf(
          aRasSentence(legacySentenceCategory = "UNKNOWN", legacySentenceCalcType = "UNKNOWN", offence = anOffence(offenceCode = "OFF001"), latestRecallType = FTR_56),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      verify(imprisonmentStatusMappingRepository).findBySentenceCalcTypeOrderBySentenceCategoryDesc("FTR_56ORA")
      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(FTR_56ORA, "OFF001", SENTENCE))
    }
  }

  @Nested
  inner class FromChargeOutcomes {

    @Test
    fun `should return UNKNOWN given no charges or sentences`() {
      // Given
      givenSeverities()

      // When
      val actual = calculator.calculate(LegacySentencingData())

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(UNKNOWN, null, CHARGE_OUTCOME))
    }

    @Test
    fun `should choose the charge whose outcome code maps to the status with the lowest rank`() {
      // Given
      givenResultCodeMapping("4565", TRL) // rank 560
      givenResultCodeMapping("1501", LR) // rank 200
      givenSeverities("MORE01" to 1, "LESS01" to 99)
      val sentencingData = LegacySentencingData(
        unSentencedOffences = listOf(
          anOffence(offenceCode = "MORE01", outcomeCode = "4565"),
          anOffence(offenceCode = "LESS01", outcomeCode = "1501"),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(LR, "LESS01", CHARGE_OUTCOME))
    }

    @Test
    fun `should choose an offence with a mapped outcome code over ones without`() {
      // Given
      givenResultCodeMapping("4565", TRL)
      givenSeverities("MORE01" to 1, "MORE02" to 1, "LESS01" to 99)
      val sentencingData = LegacySentencingData(
        unSentencedOffences = listOf(
          anOffence(offenceCode = "MORE01", outcomeCode = "UNMAPPED"),
          anOffence(offenceCode = "MORE02", outcomeCode = null),
          anOffence(offenceCode = "LESS01", outcomeCode = "4565"),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(TRL, "LESS01", CHARGE_OUTCOME))
    }

    @Test
    fun `should return UNKNOWN with the most severe charge as main offence given no outcome codes are mapped`() {
      // Given
      givenSeverities("MORE01" to 1, "LESS01" to 99)
      val sentencingData = LegacySentencingData(
        unSentencedOffences = listOf(
          anOffence(offenceCode = "LESS01", outcomeCode = "UNMAPPED"),
          anOffence(offenceCode = "MORE01", outcomeCode = null),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(UNKNOWN, "MORE01", CHARGE_OUTCOME))
    }

    @Test
    fun `should choose the most severe charge, then the first, given statuses with the same rank`() {
      // Given
      givenResultCodeMapping("4565", TRL)
      givenSeverities("LESS01" to 99, "MORE01" to 1, "MORE02" to 1)
      val sentencingData = LegacySentencingData(
        unSentencedOffences = listOf(
          anOffence(offenceCode = "LESS01", outcomeCode = "4565"),
          anOffence(offenceCode = "MORE02", outcomeCode = "4565"),
          anOffence(offenceCode = "MORE01", outcomeCode = "4565"),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(TRL, "MORE02", CHARGE_OUTCOME))
    }

    @Test
    fun `should choose a charge with a severity over one without, given statuses with the same rank`() {
      // Deliberate difference from NOMIS, which would return both charges
      // Given
      givenResultCodeMapping("4565", TRL)
      givenSeverities("LESS01" to 99)
      val sentencingData = LegacySentencingData(
        unSentencedOffences = listOf(
          anOffence(offenceCode = "SX56025-029N", outcomeCode = "4565"),
          anOffence(offenceCode = "LESS01", outcomeCode = "4565"),
        ),
      )

      // When
      val actual = calculator.calculate(sentencingData)

      // Then
      assertThat(actual).isEqualTo(ImprisonmentStatusCalculation(TRL, "LESS01", CHARGE_OUTCOME))
    }
  }

  @Test
  fun `should look up severities for the offences of all sentences and charges`() {
    // Given
    givenSeverities()
    val sentencingData = LegacySentencingData(
      sentences = listOf(aLegacySentence(offence = anOffence(offenceCode = "TH68010"))),
      unSentencedOffences = listOf(anOffence(offenceCode = "TH68010"), anOffence(offenceCode = "SX56025-029N")),
    )

    // When
    calculator.calculate(sentencingData)

    // Then
    verify(offenceSeverityProvider).getSeverities(listOf("TH68010", "TH68010", "SX56025-029N"))
  }

  private fun givenSentenceMapping(sentenceCategory: String, sentenceCalcType: String, status: ImprisonmentStatus) {
    given(imprisonmentStatusMappingRepository.findBySentenceCategoryAndSentenceCalcType(sentenceCategory, sentenceCalcType))
      .willReturn(aMapping(status, sentenceCategory = sentenceCategory, sentenceCalcType = sentenceCalcType))
  }

  private fun givenSentenceMapping(sentenceCalcType: String, status: ImprisonmentStatus) {
    given(imprisonmentStatusMappingRepository.findBySentenceCalcTypeOrderBySentenceCategoryDesc(sentenceCalcType))
      .willReturn(listOf(aMapping(status, sentenceCategory = "2020", sentenceCalcType = sentenceCalcType)))
  }

  private fun givenResultCodeMapping(resultCode: String, status: ImprisonmentStatus) {
    given(imprisonmentStatusMappingRepository.findByOffenceResultCode(resultCode))
      .willReturn(aMapping(status, offenceResultCode = resultCode))
  }

  private fun givenSeverities(vararg severities: Pair<String, Int>) {
    given(offenceSeverityProvider.getSeverities(any())).willReturn(severities.toMap())
  }

  private fun aMapping(
    status: ImprisonmentStatus,
    sentenceCategory: String? = null,
    sentenceCalcType: String? = null,
    offenceResultCode: String? = null,
  ) = ImprisonmentStatusMappingEntity(
    id = UUID.randomUUID(),
    imprisonmentStatus = ImprisonmentStatusEntity(id = status.nomisCode, description = status.name, band = 1, rank = RANKS.getValue(status)),
    sentenceCategory = sentenceCategory,
    sentenceCalcType = sentenceCalcType,
    offenceResultCode = offenceResultCode,
  )

  private companion object {
    // The real RANK_VALUEs from the IMPRISONMENT_STATUS reference data
    val RANKS = mapOf(ALP to 10, SENT03 to 110, ADIMP_ORA20 to 110, LR to 200, TRL to 560, FTR_56ORA to 202)
  }
}
