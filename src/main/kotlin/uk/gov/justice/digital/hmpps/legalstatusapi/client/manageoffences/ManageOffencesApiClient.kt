package uk.gov.justice.digital.hmpps.legalstatusapi.client.manageoffences

import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.reactive.function.client.bodyToFlux
import reactor.util.retry.Retry
import uk.gov.justice.digital.hmpps.manageoffences.resource.model.OffenceSeverityRating
import java.time.Duration

private val log = KotlinLogging.logger {}

@Component
class ManageOffencesApiClient(
  @Qualifier("manageOffencesApiWebClient")
  private val webClient: WebClient,
) {
  fun getOffenceSeverities(offenceCode: String): List<OffenceSeverityRating> = getOffenceSeverities(setOf(offenceCode))

  fun getOffenceSeverities(offenceCodes: Set<String>): List<OffenceSeverityRating> = try {
    webClient
      .get()
      .uri {
        it.path("/offences/severity-ratings")
          .queryParam("offenceCodes", *offenceCodes.toTypedArray())
          .build()
      }
      .retrieve()
      .bodyToFlux<OffenceSeverityRating>()
      .collectList()
      .retryWhen(
        Retry.backoff(3, Duration.ofMillis(500))
          .filter { ex -> ex is WebClientRequestException }
          .doBeforeRetry { retrySignal ->
            log.warn(
              "Retrying request for offence severities: {} due to {} (attempt #{})",
              offenceCodes,
              retrySignal.failure().javaClass.simpleName,
              retrySignal.totalRetries() + 1,
            )
          },
      )
      .block()!!
  } catch (e: Exception) {
    throw ManageOffencesApiException(
      "Error retrieving offence severities for offenceCodes ${offenceCodes.joinToString(",")}",
      e,
    )
  }
}
