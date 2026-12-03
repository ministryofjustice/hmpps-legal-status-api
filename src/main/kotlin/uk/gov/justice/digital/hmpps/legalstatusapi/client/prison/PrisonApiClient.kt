package uk.gov.justice.digital.hmpps.legalstatusapi.client.prison

import mu.KotlinLogging
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.reactive.function.client.bodyToFlux
import reactor.util.retry.Retry
import java.time.Duration

private val log = KotlinLogging.logger {}

@Component
class PrisonApiClient(
  @param:Qualifier("prisonApiWebClient")
  private val prisonApiWebClient: WebClient,
) {

  fun getAgencySwitch(serviceCode: String): List<AgencyDetails> = try {
    prisonApiWebClient
      .get()
      .uri {
        it.path("/api/agency-switches/{serviceCode}")
          .build(serviceCode)
      }
      .retrieve()
      .bodyToFlux<AgencyDetails>()
      .collectList()
      .retryWhen(
        Retry.backoff(3, Duration.ofMillis(500))
          .filter { ex -> ex is WebClientRequestException }
          .doBeforeRetry { retrySignal ->
            log.warn(
              "Retrying request for agency switch with serviceCode:{} due to {} (attempt #{})",
              serviceCode,
              retrySignal.failure().javaClass.simpleName,
              retrySignal.totalRetries() + 1,
            )
          },
      )
      .block()!!
  } catch (e: Exception) {
    throw PrisonApiException("Error retrieving agency switch [$serviceCode}]", e)
  }
}
