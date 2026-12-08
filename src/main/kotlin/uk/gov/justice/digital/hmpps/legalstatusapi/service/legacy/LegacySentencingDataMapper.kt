package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import mu.KotlinLogging
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy.Sentence.LegacySentence
import uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy.Sentence.RasSentence
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonCharge
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.ACTIVE
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonSentence.Status.MANY_CHARGES_DATA_FIX
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceTypeDetails
import java.time.LocalDate
import java.util.UUID

private val log = KotlinLogging.logger {}

@Component
class LegacySentencingDataMapper(
  private val sentenceTypeDetailsProvider: SentenceTypeDetailsProvider,
) {

  /**
   * Maps a list of [PersonCharge] to a [LegacySentencingData] instance, filtering the [PersonCharge]s to those with an
   * outcome code, and then separating the sentences from the un-sentenced offences.
   */
  fun fromPrisonerCharges(prisonerCharges: List<PersonCharge>): LegacySentencingData {
    // We are only process charges that have an outcome code - those that do not have an outcome code cannot be mapped to an Imprisonment Status either by sentence or offence
    val chargesWithOutcomeCode = prisonerCharges.filter {
      it.outcome?.nomisCode != null || it.legacyData?.nomisOutcomeCode != null
    }

    // The sentence types looked up, recorded so that they can be stored with a mismatched calculation
    val sentenceTypeDetailsByUuid = mutableMapOf<UUID, SentenceTypeDetails>()
    val sentences = chargesWithOutcomeCode.mapNotNull { it.sentence(sentenceTypeDetailsByUuid) }

    // The charges array contains charges, each with a single outcome. If a charge has multiple outcomes
    // there will be multiple charges with the same chargeUuid, one for each of the outcomes.
    // To get the list of offences we need to group all charges by the chargeUuid.
    // For each chargeUuid we will then have a list of charges.
    // The NOMIS algorithm for Imprisonment Status uses the first outcome for each. In order to use the same outcome
    // as NOMIS, we need to sort the outcomes by `appearanceDate` and `appearanceCreatedAt` and then select the first
    // that either has a RaS outcome or has a legacy NOMIS outcome code.
    // This will give us the outcome code that we need for the Imprisonment Status mapping.
    // NOTE: Selecting the first outcome per charge is current NOMIS behaviour. If there is a decision to change this
    // logic to use most recent outcome per charge this is where we would do it, but it would be a deviation from the
    // current NOMIS algorithm.
    val unSentencedOffences = chargesWithOutcomeCode
      .filter { it.sentence == null }
      .groupBy { it.chargeUuid }
      .mapValues { (_, list) ->
        list.sortedWith(
          compareBy<PersonCharge, LocalDate>(reverseOrder()) { it.appearanceDate }
            .thenBy(reverseOrder()) { it.appearanceCreatedAt },
        )
          .minBy { it.outcome == null && it.legacyData?.nomisOutcomeCode == null } // equiv of "select the first of the already sorted charges (by appearanceDate) where there is either an outcome or a nomis outcome code"
      }
      .values
      .map { it.offence() }

    return LegacySentencingData(
      sentences = sentences,
      sentenceTypeDetailsByUuid = sentenceTypeDetailsByUuid,
      unSentencedOffences = unSentencedOffences,
    )
  }

  /**
   * Returns a [LegacySentence] or null from a Ras [PersonCharge]
   *
   * If the Charge has a ACTIVE Sentence, the primary strategy should be to create a LegacySentence by looking up the sentenceType
   * with the [SentenceTypeDetailsProvider] (which caches the RaS sentence reference data).
   * If Sentence does not have a sentenceType property, the LegacySentence should be created from the legacyData property.
   *
   * Each sentence type looked up is also put in [sentenceTypeDetailsByUuid], so that the sentence types used in the
   * calculation can be recorded.
   *
   * Either way, the sentence length is derived from the sentence's period lengths (see [SentenceLength]).
   */
  private fun PersonCharge.sentence(sentenceTypeDetailsByUuid: MutableMap<UUID, SentenceTypeDetails>): Sentence? {
    val personSentence = if (sentence.isConsideredActive()) {
      sentence!!
    } else {
      return null.also { log.debug { "Ignoring null or non-active sentence" } }
    }

    val sentenceLengthDays = SentenceLength.inDays(personSentence.periodLengths)
    return personSentence.sentenceType?.sentenceTypeUuid?.let { sentenceTypeUuid ->
      sentenceTypeDetailsByUuid.getOrPut(sentenceTypeUuid) {
        sentenceTypeDetailsProvider.getSentenceTypeDetails(
          sentenceTypeUuid,
        )
      }.let {
        RasSentence(
          classification = it.classification,
          legacySentenceCalcType = if (personSentence.hasRecall && personSentence.legacyData?.sentenceCalcType != null) personSentence.legacyData.sentenceCalcType else it.nomisSentenceCalcType,
          legacySentenceCategory = if (personSentence.hasRecall && personSentence.legacyData?.sentenceCategory != null) personSentence.legacyData.sentenceCategory else it.nomisCjaCode,
          offence = offence(),
          sentenceLengthDays = sentenceLengthDays,
          latestRecallType = sentence.latestRecallType,
        ).also {
          log.debug { "LegacySentence mapped from looking up RaS sentenceType" }
        }
      }
    } ?: personSentence.legacyData?.let { legacyData ->
      LegacySentence(
        sentenceCalcType = legacyData.sentenceCalcType!!,
        sentenceCategory = legacyData.sentenceCategory!!,
        offence = offence(),
        sentenceLengthDays = sentenceLengthDays,
      ).also {
        log.debug { "LegacySentence mapped using legacy data fields from RaS response" }
      }
    }
  }

  /**
   * Returns a [Offence] from a RaS [PersonCharge], sentenced or not. NOMIS uses every charge on the active court cases
   * (not just the unsentenced ones) when the prisoner has no mapped sentences (step 3.1).
   *
   * The outcome code is the NOMIS code of the DPS charge outcome or, if the outcome is not supported by DPS, the legacy
   * NOMIS outcome code.
   */
  private fun PersonCharge.offence() = Offence(
    offenceCode = offenceCode,
    outcomeCode = outcomeCode(),
  )

  // Logs where the outcome code came from, to help investigate calculations that do not match NOMIS
  private fun PersonCharge.outcomeCode(): String? {
    outcome?.let {
      log.debug { "Outcome code [${it.nomisCode}] for charge [$chargeUuid] mapped from the RaS outcome" }
      return it.nomisCode
    }
    legacyData?.nomisOutcomeCode?.let {
      log.debug { "Outcome code [$it] for charge [$chargeUuid] mapped using legacy data fields from RaS response" }
      return it
    }
    log.debug { "No outcome code for charge [$chargeUuid]" }
    return null
  }

  /**
   * Returns true is this [PersonSentence] is not null and either
   *   - its status is `ACTIVE`
   *   - or its status is `MANY_CHARGES_DATA_FIX` and its legacy data status is `true`
   *
   * `MANY_CHARGES_DATA_FIX` is RaS terminology for sentences that have more than 1 charge associated to them. This is a
   * NOMIS allowed 'feature'. It is not permitted by policy which states 1 charge to 1 sentence. RaS adheres to policy
   * but uses the status `MANY_CHARGES_DATA_FIX` in cases where the NOMIS data does not adhere to policy in this regard.
   */
  private fun PersonSentence?.isConsideredActive(): Boolean = this != null &&
    (status == ACTIVE || (status == MANY_CHARGES_DATA_FIX && legacyData?.active == true))
}
