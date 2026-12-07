package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.manageoffences.resource.model.OffenceSeverityRating
import uk.gov.justice.digital.hmpps.personlocation.resource.model.aValidPeriodOfCustody
import uk.gov.justice.digital.hmpps.personlocation.resource.model.aValidPreviousPeriod
import uk.gov.justice.digital.hmpps.prisonersearch.resource.model.aValidPrisoner
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonCharges
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceTypeDetails
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/**
 * Integration tests with scenarios taken from production to prove the [LegacyDataService]
 *
 * This test is specifically for Jira epic IS-64, which is about proving this service can calculate the same
 * Imprisonment Status as NOMIS.
 * For each mismatched calculation, a subtask will be created under IS-87 which will be used to write a new test
 * scenario and to implement code to make the test pass.
 */
class ImprisonmentStatusCalculationTest : IntegrationTestBase() {
  @Autowired
  private lateinit var legacyDataService: LegacyDataService

  val today: LocalDate = LocalDate.now()

  @ParameterizedTest
  @CsvSource(
    value = [
      // each record is a Jira ticket number, with the corresponding json data file in resources/uk/gov/justice/digital/hmpps/legalstatusapi/service/legacy
      "IS-00-example",
      "IS-01-example",
      "IS-120",
      "IS-121",
      "IS-124",
      "IS-127",
      "IS-128",
      "IS-134",
      "IS-136",
      "IS-137",
      "IS-142",
      "IS-144",
      "IS-147",
      "IS-149",
      "IS-151",
      "IS-189",
      "IS-190",
      "IS-201",
      "IS-202",
      "IS-206",
      "IS-207",
      "IS-208",
/*
      TODO IS-225 - Enable the following 2 scenarios when the implementation in IS-225 is complete
                    Currently they fail, returning NOT_CALCULATED because the period of custody for both is concluded (released)
                    but we need these to calculate and return DISCHARGED
      "IS-225-01",
      "IS-225-02",
*/
      "IS-225-03", // returns NOT_CALCULATED because there are no RaS charges but the period of custody is still active (not concluded/released)
      "IS-225-04", // returns NOT_CALCULATED because there are no RaS charges but the period of custody is still active (not concluded/released)

      "IS-229-01",
      "IS-229-02",
      "IS-229-03",
      "IS-229-04",
    ],
  )
  fun `should calculate Imprisonment Status`(jiraReference: String) {
    // Given
    val scenarioFile = this::class.java.getResourceAsStream("$jiraReference.json")
    val scenario = objectMapper.readValue(scenarioFile, Scenario::class.java)

    scenario.rasData.sentenceTypeDetails.values.forEach { stubGetSentenceTypeDetails(it) }

    val scenarioOffenceCodes = scenario.rasData.personCharges.charges.map { it.offenceCode }.toSet()
    stubGetOffenceSeverities(
      offenceCodes = scenarioOffenceCodes,
      response = scenario.offenceSeverities.map { (offenceCode, severityRating) -> OffenceSeverityRating(offenceCode, severityRating.toString()) },
    )

    val prisonNumber = randomValidPrisonNumber()
    val prisoner = aValidPrisoner(prisonNumber, receptionDate = scenario.receptionDate)
    stubGetPrisonerFromPrisonerSearchApi(prisoner)

    // With no previousPeriodConcludedAt, there is no previous period of custody
    val periodOfCustody = aValidPeriodOfCustody(
      concludedAt = scenario.currentPeriodConcludedAt,
      previousPeriod = scenario.previousPeriodConcludedAt?.let { aValidPreviousPeriod(concludedAt = it) },
    )
    stubGetLatestPeriodOfCustodyFromPersonLocationApi(prisonNumber, periodOfCustody)

    stubGetChargesFromRemandAndSentencingApi(
      prisonNumber = prisonNumber,
      fromDate = chargesWindowStart(periodOfCustody),
      toDate = today,
      response = scenario.rasData.personCharges,
    )

    stubGetTokenFromHmppsAuth()

    // When
    val actual = legacyDataService.calculateImprisonmentStatus(prisonNumber)

    // Then
    assertThat(actual).isEqualTo(scenario.expectedStatus)
  }

  data class Scenario(
    val jiraReference: String,
    val receptionDate: LocalDate,
    val previousPeriodConcludedAt: LocalDateTime? = null,
    val currentPeriodConcludedAt: LocalDateTime? = null,
    val expectedStatus: String,
    val rasData: RasData,
    val offenceSeverities: Map<String, Int>,
  ) {
    override fun toString() = jiraReference
  }

  data class RasData(
    val personCharges: PersonCharges,
    val sentenceTypeDetails: Map<UUID, SentenceTypeDetails>,
  )
}
