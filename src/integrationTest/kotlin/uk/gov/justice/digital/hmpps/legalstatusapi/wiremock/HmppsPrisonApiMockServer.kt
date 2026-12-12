package uk.gov.justice.digital.hmpps.legalstatusapi.wiremock

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder.responseDefinition
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching
import org.junit.jupiter.api.extension.AfterAllCallback
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.AgencyDetails

class HmppsPrisonApiExtension :
  BeforeAllCallback,
  AfterAllCallback,
  BeforeEachCallback {

  companion object {
    @JvmField
    val hmppsPrisonApi = HmppsPrisonApiMockServer()
  }

  override fun beforeAll(context: ExtensionContext) {
    hmppsPrisonApi.start()
  }

  override fun beforeEach(context: ExtensionContext) {
    hmppsPrisonApi.resetRequests()
  }

  override fun afterAll(context: ExtensionContext) {
    hmppsPrisonApi.stop()
  }
}

class HmppsPrisonApiMockServer : WireMockServer(WIREMOCK_PORT) {
  companion object {
    private const val WIREMOCK_PORT = 8096
    private val objectMapper = ObjectMapper()
      .registerModule(JavaTimeModule())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
  }

  fun stubGetAgencySwitches(serviceCode: String, response: List<AgencyDetails>) {
    stubFor(
      get(urlPathMatching("/api/agency-switches/$serviceCode"))
        .willReturn(
          responseDefinition()
            .withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(objectMapper.writeValueAsString(response)),
        ),
    )
  }

  fun stubGetAgencySwitchesNotFound(serviceCode: String) {
    stubFor(
      get(urlPathMatching("/api/agency-switches/$serviceCode"))
        .willReturn(
          responseDefinition()
            .withStatus(404)
            .withHeader("Content-Type", "application/json"),
        ),
    )
  }
}
