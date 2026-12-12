package uk.gov.justice.digital.hmpps.legalstatusapi.config

import org.springframework.data.domain.AuditorAware
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import java.util.Optional

@Component
class UserPrincipalAuditorAware : AuditorAware<String> {
  companion object {
    const val SYSTEM_USER: String = "DPS_LEGAL_STATUS_API"
  }

  override fun getCurrentAuditor(): Optional<String> = Optional.of(
    SecurityContextHolder.getContext().authentication?.principal?.toString() ?: SYSTEM_USER,
  )
}
