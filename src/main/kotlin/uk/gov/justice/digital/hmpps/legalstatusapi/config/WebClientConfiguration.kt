package uk.gov.justice.digital.hmpps.legalstatusapi.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager
import org.springframework.web.reactive.function.client.WebClient
import reactor.netty.http.client.HttpClient
import uk.gov.justice.hmpps.kotlin.auth.authorisedWebClient
import uk.gov.justice.hmpps.kotlin.auth.healthWebClient
import java.time.Duration

@Configuration
class WebClientConfiguration(
  @param:Value("\${hmpps-auth.url}") val hmppsAuthBaseUri: String,
  @param:Value("\${manage-offences.api.url}") val manageOffencesApiBaseUri: String,
  @param:Value("\${prisoner-search.api.url}") val prisonerSearchApiBaseUri: String,
  @param:Value("\${remand-and-sentencing.api.url}") val remandAndSentencingApiBaseUri: String,
  @param:Value("\${person-location.api.url}") val personLocationApiBaseUri: String,
  @param:Value("\${prison.api.url}") val prisonApiBaseUri: String,
  @param:Value("\${slack.webhook.url}") val slackWebhookUrl: String,
  @param:Value("\${api.health-timeout:2s}") val healthTimeout: Duration,
  @param:Value("\${api.timeout:20s}") val timeout: Duration,
) {
  // HMPPS Auth health ping is required if your service calls HMPPS Auth to get a token to call other services
  @Bean
  fun hmppsAuthHealthWebClient(builder: WebClient.Builder): WebClient = builder.healthWebClient(
    url = hmppsAuthBaseUri,
    healthTimeout = healthTimeout,
  )

  @Bean
  fun manageOffencesApiWebClient(
    authorizedClientManager: OAuth2AuthorizedClientManager,
    builder: WebClient.Builder,
  ): WebClient = builder.authorisedWebClient(
    authorizedClientManager = authorizedClientManager,
    registrationId = "manage-offences-api",
    url = manageOffencesApiBaseUri,
    timeout = timeout,
  )

  @Bean
  fun prisonerSearchApiWebClient(
    authorizedClientManager: OAuth2AuthorizedClientManager,
    builder: WebClient.Builder,
  ): WebClient = builder.authorisedWebClient(
    authorizedClientManager = authorizedClientManager,
    registrationId = "prisoner-search-api",
    url = prisonerSearchApiBaseUri,
    timeout = timeout,
  )

  @Bean
  fun remandAndSentencingApiWebClient(
    authorizedClientManager: OAuth2AuthorizedClientManager,
    builder: WebClient.Builder,
  ): WebClient = builder.authorisedWebClient(
    authorizedClientManager = authorizedClientManager,
    registrationId = "remand-and-sentencing-api",
    url = remandAndSentencingApiBaseUri,
    timeout = timeout,
  )

  @Bean
  fun personLocationApiWebClient(
    authorizedClientManager: OAuth2AuthorizedClientManager,
    builder: WebClient.Builder,
  ): WebClient = builder.authorisedWebClient(
    authorizedClientManager = authorizedClientManager,
    registrationId = "person-location-api",
    url = personLocationApiBaseUri,
    timeout = timeout,
  )

  @Bean
  fun prisonApiWebClient(
    authorizedClientManager: OAuth2AuthorizedClientManager,
    builder: WebClient.Builder,
  ): WebClient = builder.authorisedWebClient(
    authorizedClientManager = authorizedClientManager,
    registrationId = "prison-api",
    url = prisonApiBaseUri,
    timeout = timeout,
  )

  @Bean
  fun slackApiWebClient(
    builder: WebClient.Builder,
  ): WebClient = builder
    .baseUrl(slackWebhookUrl)
    .clientConnector(ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
    .build()
}
