package uk.gov.justice.digital.hmpps.legalstatusapi.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.auditing.DateTimeProvider
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional

@Configuration
class ClockConfiguration {

  /**
   * ADR-0007: timestamps are UK local time (Europe/London) with no time zone. This clock uses Europe/London, so
   * `LocalDateTime.now(clock)` gives UK local time even if the JVM default time zone is different.
   */
  @Bean
  fun clock(): Clock = Clock.system(ZoneId.of("Europe/London"))

  /**
   * The time that Spring Data auditing uses.
   */
  @Bean
  fun dateTimeProvider(clock: Clock): DateTimeProvider = DateTimeProvider { Optional.of(LocalDateTime.now(clock)) }
}
