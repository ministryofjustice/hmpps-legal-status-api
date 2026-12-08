package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.given
import org.mockito.kotlin.verify
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.LatestRecallType.LR
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.ACTIVE
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.DELETED
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.DUPLICATE
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.INACTIVE
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.MANY_CHARGES_DATA_FIX
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceLegacyData
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceTypeDetails.Classification.STANDARD
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidChargeLegacyData
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidChargeOutcome
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidPersonCharge
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidPersonPeriodLength
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidPersonSentence
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidSentenceLegacyData
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidSentenceType
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidSentenceTypeDetails
import java.time.LocalDateTime
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class LegacySentencingDataMapperTest {

  @InjectMocks
  private lateinit var mapper: LegacySentencingDataMapper

  @Mock
  private lateinit var sentenceTypeDetailsProvider: SentenceTypeDetailsProvider

  @Nested
  inner class RasSentenceMapping {
    // RaS sentences are those in the charge data that have a sentenceType that we need to lookup
    @Test
    fun `should map ACTIVE sentences`() {
      // Given
      val sentence1TypeId = UUID.randomUUID()
      val sentenceTypeDetails = aValidSentenceTypeDetails(sentenceTypeUuid = sentence1TypeId)
      given(sentenceTypeDetailsProvider.getSentenceTypeDetails(any())).willReturn(sentenceTypeDetails)

      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          sentence = aValidPersonSentence(
            status = ACTIVE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = sentence1TypeId),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "CJ88116",
          sentence = aValidPersonSentence(
            status = INACTIVE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = listOf(
          aRasSentence(
            classification = STANDARD,
            legacySentenceCalcType = "ADIMP_ORA",
            legacySentenceCategory = "2020",
            offence = Offence(offenceCode = "TH68010", outcomeCode = "1002"),
          ),
        ),
        sentenceTypeDetailsByUuid = mapOf(sentence1TypeId to sentenceTypeDetails),
        unSentencedOffences = emptyList(), // expect no un-sentenced offences because all charges have a sentence
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      verify(sentenceTypeDetailsProvider).getSentenceTypeDetails(sentence1TypeId)
      assertThat(actual).isEqualTo(expectedSentencingData)
    }

    @Test
    fun `should map MANY_CHARGES_DATA_FIX sentences with active legacy data`() {
      // Given
      val sentence1TypeId = UUID.randomUUID()
      val sentenceTypeDetails = aValidSentenceTypeDetails(sentenceTypeUuid = sentence1TypeId)
      given(sentenceTypeDetailsProvider.getSentenceTypeDetails(any())).willReturn(sentenceTypeDetails)

      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          sentence = aValidPersonSentence(
            status = MANY_CHARGES_DATA_FIX,
            legacyData = aValidSentenceLegacyData(active = true),
            sentenceType = aValidSentenceType(sentenceTypeUuid = sentence1TypeId),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "CJ88116",
          sentence = aValidPersonSentence(
            status = INACTIVE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = listOf(
          aRasSentence(
            classification = STANDARD,
            legacySentenceCalcType = "ADIMP_ORA",
            legacySentenceCategory = "2020",
            offence = Offence(offenceCode = "TH68010", outcomeCode = "1002"),
          ),
        ),
        sentenceTypeDetailsByUuid = mapOf(sentence1TypeId to sentenceTypeDetails),
        unSentencedOffences = emptyList(), // expect no un-sentenced offences because all charges have a sentence
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      verify(sentenceTypeDetailsProvider).getSentenceTypeDetails(sentence1TypeId)
      assertThat(actual).isEqualTo(expectedSentencingData)
    }

    @Test
    fun `should map sentences excluding those that are not ACTIVE or MANY_CHARGES_DATA_FIX sentences with active legacy data`() {
      // Given
      val sentence1TypeId = UUID.randomUUID()
      val sentence2TypeId = UUID.randomUUID()
      val sentenceTypeDetails1 = aValidSentenceTypeDetails(sentenceTypeUuid = sentence1TypeId)
      val sentenceTypeDetails2 = aValidSentenceTypeDetails(sentenceTypeUuid = sentence2TypeId)
      given(sentenceTypeDetailsProvider.getSentenceTypeDetails(any())).willReturn(sentenceTypeDetails1, sentenceTypeDetails2)

      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          sentence = aValidPersonSentence(
            status = MANY_CHARGES_DATA_FIX,
            legacyData = aValidSentenceLegacyData(active = false),
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "CJ88116",
          sentence = aValidPersonSentence(
            status = INACTIVE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "SX56025-029N",
          sentence = aValidPersonSentence(
            status = ACTIVE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = sentence1TypeId),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "MD71174",
          sentence = aValidPersonSentence(
            status = INACTIVE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "MD71171",
          sentence = aValidPersonSentence(
            status = MANY_CHARGES_DATA_FIX,
            legacyData = aValidSentenceLegacyData(active = true),
            sentenceType = aValidSentenceType(sentenceTypeUuid = sentence2TypeId),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "RT88576B",
          sentence = aValidPersonSentence(
            status = DUPLICATE,
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "BA76004",
          sentence = aValidPersonSentence(
            status = DELETED,
            sentenceType = aValidSentenceType(sentenceTypeUuid = UUID.randomUUID()),
          ),
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = listOf(
          aRasSentence(
            classification = STANDARD,
            legacySentenceCalcType = "ADIMP_ORA",
            legacySentenceCategory = "2020",
            offence = Offence(offenceCode = "SX56025-029N", outcomeCode = "1002"),
          ),
          aRasSentence(
            classification = STANDARD,
            legacySentenceCalcType = "ADIMP_ORA",
            legacySentenceCategory = "2020",
            offence = Offence(offenceCode = "MD71171", outcomeCode = "1002"),
          ),
        ),
        sentenceTypeDetailsByUuid = mapOf(
          sentence1TypeId to sentenceTypeDetails1,
          sentence2TypeId to sentenceTypeDetails2,
        ),
        unSentencedOffences = emptyList(), // expect no un-sentenced offences because all charges have a sentence
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      verify(sentenceTypeDetailsProvider).getSentenceTypeDetails(sentence1TypeId)
      verify(sentenceTypeDetailsProvider).getSentenceTypeDetails(sentence2TypeId)
      assertThat(actual).isEqualTo(expectedSentencingData)
    }

    @Test
    fun `should not map MANY_CHARGES_DATA_FIX sentences without active legacy data`() {
      // Given
      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          sentence = aValidPersonSentence(
            status = MANY_CHARGES_DATA_FIX,
            legacyData = aValidSentenceLegacyData(active = false),
            sentenceType = aValidSentenceType(),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "CJ88116",
          sentence = aValidPersonSentence(
            status = INACTIVE,
            sentenceType = aValidSentenceType(),
          ),
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = emptyList(), // expect no sentences because none are active or MANY_CHARGES_DATA_FIX with active legacy data
        unSentencedOffences = emptyList(), // expect no un-sentenced offences because all charges have a sentence
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      assertThat(actual).isEqualTo(expectedSentencingData)
    }

    @Test
    fun `should map sentence with a recall`() {
      // Given
      val sentence1TypeId = UUID.randomUUID()
      val sentenceTypeDetails = aValidSentenceTypeDetails(sentenceTypeUuid = sentence1TypeId)
      given(sentenceTypeDetailsProvider.getSentenceTypeDetails(any())).willReturn(sentenceTypeDetails)

      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          sentence = aValidPersonSentence(
            status = ACTIVE,
            hasRecall = true,
            latestRecallType = LR,
            legacyData = aValidSentenceLegacyData(active = true, sentenceCalcType = "ADIMP_ORA", sentenceCategory = "2020"),
            sentenceType = aValidSentenceType(sentenceTypeUuid = sentence1TypeId),
          ),
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = listOf(
          aRasSentence(
            classification = STANDARD,
            legacySentenceCalcType = "ADIMP_ORA",
            legacySentenceCategory = "2020",
            latestRecallType = LR,
            offence = Offence(offenceCode = "TH68010", outcomeCode = "1002"),
          ),
        ),
        sentenceTypeDetailsByUuid = mapOf(sentence1TypeId to sentenceTypeDetails),
        unSentencedOffences = emptyList(), // expect no un-sentenced offences because all charges have a sentence
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      verify(sentenceTypeDetailsProvider).getSentenceTypeDetails(sentence1TypeId)
      assertThat(actual).isEqualTo(expectedSentencingData)
    }
  }

  @Nested
  inner class LegacySentenceMapping {
    // Legacy sentences are those in the charge data that do not have a sentenceType
    @Test
    fun `should map ACTIVE sentences`() {
      // Given
      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          sentence = aValidPersonSentence(
            status = ACTIVE,
            sentenceType = null,
            legacyData = aValidSentenceLegacyData(
              sentenceCalcType = "ADIMP_ORA",
              sentenceCategory = "2020",
              active = true,
            ),
          ),
        ),
        aValidPersonCharge(
          offenceCode = "CJ88116",
          sentence = aValidPersonSentence(
            status = INACTIVE,
            sentenceType = null,
            legacyData = aValidSentenceLegacyData(active = false),
          ),
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = listOf(
          aLegacySentence(
            sentenceCalcType = "ADIMP_ORA",
            sentenceCategory = "2020",
            offence = Offence(offenceCode = "TH68010", outcomeCode = "1002"),
          ),
        ),
        unSentencedOffences = emptyList(), // expect no un-sentenced offences because all charges have a sentence
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      assertThat(actual).isEqualTo(expectedSentencingData)
    }
  }

  @Nested
  inner class UnSentencedOffenceMapping {
    @Test
    fun `should map un-sentenced charges with a RaS outcome`() {
      // Given
      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "TH68010",
          outcome = aValidChargeOutcome(nomisCode = "1002"),
          sentence = null,
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = emptyList(), // expect no sentences because none of the charges have a sentence
        unSentencedOffences = listOf(
          anOffence(offenceCode = "TH68010", outcomeCode = "1002"),
        ),
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      assertThat(actual).isEqualTo(expectedSentencingData)
    }

    @Test
    fun `should map un-sentenced charges with a legacy outcome`() {
      // Given
      val prisonerCharges = listOf(
        aValidPersonCharge(
          offenceCode = "CJ88116",
          outcome = null,
          legacyData = aValidChargeLegacyData(nomisOutcomeCode = "1000"),
          sentence = null,
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = emptyList(), // expect no sentences because none of the charges have a sentence
        unSentencedOffences = listOf(
          anOffence(offenceCode = "CJ88116", outcomeCode = "1000"),
        ),
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      assertThat(actual).isEqualTo(expectedSentencingData)
    }

    @Test
    fun `should map the un-sentenced charges with the most recent appearance date per charge`() {
      // Given
      val now = LocalDateTime.now()
      val charge1Id = UUID.randomUUID()
      val charge2Id = UUID.randomUUID()
      val charge3Id = UUID.randomUUID()

      val prisonerCharges = listOf(
        aValidPersonCharge(
          chargeUuid = charge1Id, // Charge 1 has 1 appearance for the charge
          offenceCode = "CJ88116",
          legacyData = aValidChargeLegacyData(nomisOutcomeCode = "1000"),
          appearanceDate = now.toLocalDate(),
          appearanceCreatedAt = now,
          outcome = null,
          sentence = null,
        ),
        aValidPersonCharge(
          chargeUuid = charge2Id, // Charge 2 has 2 appearances for the charge
          offenceCode = "MD71174",
          outcome = aValidChargeOutcome(nomisCode = "1002"),
          appearanceDate = now.minusDays(2).toLocalDate(),
          appearanceCreatedAt = now.minusDays(2),
          legacyData = null,
          sentence = null,
        ),
        aValidPersonCharge(
          chargeUuid = charge2Id,
          offenceCode = "MD71174",
          outcome = aValidChargeOutcome(nomisCode = "1004"),
          appearanceDate = now.minusDays(1).toLocalDate(),
          appearanceCreatedAt = now.minusDays(1),
          legacyData = null,
          sentence = null,
        ),
        aValidPersonCharge(
          chargeUuid = charge3Id, // Charge 3 has 2 appearances for the charge
          offenceCode = "SX56025-029N",
          outcome = aValidChargeOutcome(nomisCode = "1002"),
          appearanceDate = now.minusDays(3).toLocalDate(),
          appearanceCreatedAt = now.minusDays(3),
          legacyData = null,
          sentence = null,
        ),
        aValidPersonCharge(
          chargeUuid = charge3Id,
          offenceCode = "SX56025-029N",
          outcome = aValidChargeOutcome(nomisCode = "1004"),
          appearanceDate = now.minusDays(3).toLocalDate(),
          appearanceCreatedAt = now.minusDays(3).minusSeconds(1),
          legacyData = null,
          sentence = null,
        ),
      )

      val expectedSentencingData = LegacySentencingData(
        sentences = emptyList(), // expect no sentences because none of the charges have a sentence
        unSentencedOffences = listOf(
          anOffence(offenceCode = "CJ88116", outcomeCode = "1000"), // From charge 1
          anOffence(offenceCode = "MD71174", outcomeCode = "1004"), // From charge 2 - the most recent appearance
          anOffence(offenceCode = "SX56025-029N", outcomeCode = "1002"), // From charge 3 - the most recent appearance based on the createdAt timestamp
        ),
      )

      // When
      val actual = mapper.fromPrisonerCharges(prisonerCharges)

      // Then
      assertThat(actual).isEqualTo(expectedSentencingData)
    }
  }

  @Test
  fun `should map given charges with a combination of sentenced and un-sentenced charges`() {
    // Given
    val now = LocalDateTime.now()
    val charge1Id = UUID.randomUUID()
    val charge2Id = UUID.randomUUID()
    val charge3Id = UUID.randomUUID()

    val sentenceTypeDetailsId = UUID.randomUUID()
    val sentenceTypeDetails = aValidSentenceTypeDetails(sentenceTypeUuid = sentenceTypeDetailsId)
    given(sentenceTypeDetailsProvider.getSentenceTypeDetails(any())).willReturn(sentenceTypeDetails)

    val prisonerCharges = listOf(
      // Charge 1 has a sentenced outcome
      aValidPersonCharge(
        chargeUuid = charge1Id,
        offenceCode = "TH68010",
        sentence = aValidPersonSentence(
          status = ACTIVE,
          sentenceType = aValidSentenceType(sentenceTypeUuid = sentenceTypeDetailsId),
        ),
      ),
      // Charge 2 has an inactive sentence outcome
      aValidPersonCharge(
        chargeUuid = charge2Id,
        offenceCode = "CJ88116",
        sentence = aValidPersonSentence(
          status = INACTIVE,
          sentenceType = aValidSentenceType(),
        ),
      ),
      // Charge 3 has 2 outcomes. Both are un-sentenced appearances
      aValidPersonCharge(
        chargeUuid = charge3Id,
        offenceCode = "SX56025-029N",
        outcome = aValidChargeOutcome(nomisCode = "1002"),
        appearanceDate = now.minusDays(3).toLocalDate(),
        appearanceCreatedAt = now.minusDays(3),
        legacyData = null,
        sentence = null,
      ),
      aValidPersonCharge(
        chargeUuid = charge3Id,
        offenceCode = "SX56025-029N",
        outcome = aValidChargeOutcome(nomisCode = "1004"),
        appearanceDate = now.minusDays(3).toLocalDate(),
        appearanceCreatedAt = now.minusDays(3).minusSeconds(1),
        legacyData = null,
        sentence = null,
      ),
    )

    val expectedSentencingData = LegacySentencingData(
      sentences = listOf(
        aRasSentence(
          classification = STANDARD, // From charge 1 - the sentenced charge
          legacySentenceCalcType = "ADIMP_ORA",
          legacySentenceCategory = "2020",
          offence = Offence(offenceCode = "TH68010", outcomeCode = "1002"),
        ),
      ),
      sentenceTypeDetailsByUuid = mapOf(sentenceTypeDetailsId to sentenceTypeDetails),
      unSentencedOffences = listOf(
        anOffence(offenceCode = "SX56025-029N", outcomeCode = "1002"), // From charge 3 - the most recent appearance based on the createdAt timestamp
      ),
    )

    // When
    val actual = mapper.fromPrisonerCharges(prisonerCharges)

    // Then
    verify(sentenceTypeDetailsProvider).getSentenceTypeDetails(sentenceTypeDetailsId)
    assertThat(actual).isEqualTo(expectedSentencingData)
  }

  @Test
  fun `should derive each sentence's length from its period lengths`() {
    // Given
    given(sentenceTypeDetailsProvider.getSentenceTypeDetails(any()))
      .willReturn(aValidSentenceTypeDetails())

    val sentenceTypeUuid = UUID.randomUUID()
    val prisonerCharges = listOf(
      aValidPersonCharge(offenceCode = "TH68010", sentence = aValidPersonSentence(sentenceType = aValidSentenceType(sentenceTypeUuid), periodLengths = listOf(aValidPersonPeriodLength(years = 2)))),
      aValidPersonCharge(
        offenceCode = "CJ88116",
        sentence = aValidPersonSentence(
          legacyData = SentenceLegacyData(postedDate = "2026-01-01", sentenceCalcType = "ADIMP_ORA", sentenceCategory = "2020"),
          periodLengths = listOf(aValidPersonPeriodLength(weeks = 3), aValidPersonPeriodLength(days = 4)),
        ),
      ),
      aValidPersonCharge(offenceCode = "SX56025-029N", sentence = aValidPersonSentence(legacyData = SentenceLegacyData(postedDate = "2026-01-01", sentenceCalcType = "ADIMP", sentenceCategory = "2003"))),
    )

    // When
    val actual = mapper.fromPrisonerCharges(prisonerCharges)

    // Then
    assertThat(actual.sentences.map { it.sentenceLengthDays }).containsExactly(
      731, // 2 years from 2000-01-01, which includes 29 Feb 2000
      25, // 3 weeks + 4 days, summed across both period lengths
      null, // no period lengths
    )
  }
}
