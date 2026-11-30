package uk.gov.justice.digital.hmpps.legalstatusapi.resource

import org.springframework.test.web.reactive.server.WebTestClient.RequestBodySpec
import reactor.core.publisher.Mono

fun <T : Any> RequestBodySpec.withBody(requestBody: T): RequestBodySpec = body(
  Mono.just(requestBody),
  requestBody.javaClass,
) as RequestBodySpec
