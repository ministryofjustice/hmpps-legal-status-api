package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceTypeDetails
import java.util.UUID

/**
 * The sentencing data for a prisoner's current booking, in the shape needed by the NOMIS legacy Imprisonment Status
 * calculation. Step 2 of the calculation maps the RaS charges into this model.
 *
 * TODO - Confirm that the RaS charges endpoint filters the data in the same way as the NOMIS queries:
 *   - only charges and sentences from active court cases (NOMIS OFFENDER_CASES.CASE_STATUS = 'A')
 *   - only active sentences (NOMIS OFFENDER_SENTENCES.SENTENCE_STATUS = 'A')
 *   - all charges on those cases, regardless of charge status (NOMIS does not filter on OFFENDER_CHARGES.CHARGE_STATUS)
 *
 * @property sentences The prisoner's sentences including the offence for each, one per sentenced charge.
 * @property unSentencedOffences The offences for each unsentenced charge.
 */
data class LegacySentencingData(
  val sentences: List<Sentence> = emptyList(),
  val sentenceTypeDetailsByUuid: Map<UUID, SentenceTypeDetails> = emptyMap(),
  val unSentencedOffences: List<Offence> = emptyList(),
)
