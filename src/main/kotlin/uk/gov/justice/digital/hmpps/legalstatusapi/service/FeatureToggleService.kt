package uk.gov.justice.digital.hmpps.legalstatusapi.service

import mu.KotlinLogging
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.PrisonApiClient
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.PrisonApiException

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
  fun isLegalStatusEnabledIn(prisonId: String): Boolean = try {
    prisonApiClient.getAgencySwitch(LEGAL_STATUS)
  } catch (_: PrisonApiException) {
    /* TODO - remove this try/catch when the NOMIS feature toggle has been implemented - we are currently treating an API
        error as meaning the toggle is not enabled for the prison, but in reality an API error cannot be interpreted as
        either enabled nor disabled.
     */
    log.debug { "NOMIS agency switch $LEGAL_STATUS is not currently setup - assuming false for the time being" }
    emptyList()
  }.any {
    it.agencyId == prisonId || it.agencyId == ALL_AGENCIES
  }.also {
    log.debug { "NOMIS agency switch $LEGAL_STATUS ${if (it) "enabled" else "disabled"} for prison [$prisonId]" }
  }
}
