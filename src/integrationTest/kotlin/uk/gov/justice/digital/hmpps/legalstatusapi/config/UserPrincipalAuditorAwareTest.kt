package uk.gov.justice.digital.hmpps.legalstatusapi.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.security.authentication.TestingAuthenticationToken
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder

class UserPrincipalAuditorAwareTest {

  private val userPrincipalAuditorAware = UserPrincipalAuditorAware()

  @AfterEach
  fun resetSpringSecurity() {
    SecurityContextHolder.clearContext()
  }

  @Test
  fun `should get current auditor given there is no authentication in the security context`() {
    // Given
    SecurityContextHolder.clearContext()

    val expected = "DPS_LEGAL_STATUS_API"

    // When
    val auditor = userPrincipalAuditorAware.getCurrentAuditor()

    // Then
    assertThat(auditor).hasValue(expected)
  }

  @Test
  fun `should get current auditor given an authentication in the security context`() {
    // Given
    val roles = emptyList<GrantedAuthority>()
    val principal = "auser_gen"
    val credentials = {}
    val authentication = TestingAuthenticationToken(principal, credentials, roles)

    SecurityContextHolder.getContext().authentication = authentication

    val expected = "auser_gen"

    // When
    val auditor = userPrincipalAuditorAware.getCurrentAuditor()

    // Then
    assertThat(auditor).hasValue(expected)
  }
}
