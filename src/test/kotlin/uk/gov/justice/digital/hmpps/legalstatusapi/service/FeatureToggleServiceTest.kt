package uk.gov.justice.digital.hmpps.legalstatusapi.service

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
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.AgencyDetails
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.PrisonApiClient

@ExtendWith(MockitoExtension::class)
class FeatureToggleServiceTest {

  @InjectMocks
  private lateinit var featureToggleService: FeatureToggleService

  @Mock
  private lateinit var prisonApiClient: PrisonApiClient

  @Nested
  inner class LegalStatusFeatureSwitch {
    @Test
    fun `should return true given specified prison is in the list of enabled agencies`() {
      // Given
      val prisonId = "MDI"

      val agencyDetails = listOf(
        AgencyDetails("BXI", "Brixton"),
        AgencyDetails("MDI", "Moorland"),
        AgencyDetails("WDI", "Wandsworth"),
      )
      given(prisonApiClient.getAgencySwitch(any())).willReturn(agencyDetails)

      // When
      val actual = featureToggleService.isLegalStatusEnabledIn(prisonId)

      // Then
      verify(prisonApiClient).getAgencySwitch("LEGAL_STATUS")
      assertThat(actual).isTrue()
    }

    @Test
    fun `should return false given specified prison is not in the list of enabled agencies`() {
      // Given
      val prisonId = "LFI"

      val agencyDetails = listOf(
        AgencyDetails("BXI", "Brixton"),
        AgencyDetails("MDI", "Moorland"),
        AgencyDetails("WDI", "Wandsworth"),
      )
      given(prisonApiClient.getAgencySwitch(any())).willReturn(agencyDetails)

      // When
      val actual = featureToggleService.isLegalStatusEnabledIn(prisonId)

      // Then
      verify(prisonApiClient).getAgencySwitch("LEGAL_STATUS")
      assertThat(actual).isFalse()
    }

    @Test
    fun `should return true given all establishments are enabled`() {
      // Given
      val prisonId = "LFI"

      val agencyDetails = listOf(
        AgencyDetails("ALL", "*ALL*"),
      )
      given(prisonApiClient.getAgencySwitch(any())).willReturn(agencyDetails)

      // When
      val actual = featureToggleService.isLegalStatusEnabledIn(prisonId)

      // Then
      verify(prisonApiClient).getAgencySwitch("LEGAL_STATUS")
      assertThat(actual).isTrue()
    }
  }
}
