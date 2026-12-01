package uk.gov.justice.digital.hmpps.legalstatusapi.service

import mu.KotlinLogging
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.PrisonApiClient

private val log = KotlinLogging.logger {}

@Service
class FeatureToggleService(
  private val prisonApiClient: PrisonApiClient,
) {

  companion object {
    private const val LEGAL_STATUS = "LEGAL_STATUS"
    private const val ALL_AGENCIES = "ALL"
  }

  /**
   * Returns true if the Legal Status feature toggle is enabled in NOMIS for the specified prison, or is enabled for ALL
   * prisons.
   * Used to determine whether NOMIS is responsible for calculating Imprisonment Status for the specified prison,
   * or whether this DPS service should.
   */
  fun isLegalStatusEnabledIn(prisonId: String): Boolean = prisonApiClient.getAgencySwitch(LEGAL_STATUS).any {
    it.agencyId == prisonId || it.agencyId == ALL_AGENCIES
  }.also {
    log.debug { "NOMIS agency switch $LEGAL_STATUS ${if (it) "enabled" else "disabled"} for prison [$prisonId]" }
  }
}
