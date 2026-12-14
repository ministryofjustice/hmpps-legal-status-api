package uk.gov.justice.digital.hmpps.legalstatusapi.resource.validator

import jakarta.validation.ConstraintValidatorContext
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.Mockito.mock

class IsValidNomisImprisonmentStatusValidatorTest {
  private val validator = IsValidNomisImprisonmentStatusValidator()

  private val constraintValidatorContext: ConstraintValidatorContext = mock()

  @ParameterizedTest
  @CsvSource(
    "14FTRHDC_ORA",
    "14FTR_ORA",
    "A_CFINE",
    "A_FINE",
    "FTR/08",
    "SINE DIE",
    "LIFE",
    "POLICE",
  )
  fun `should return true given valid NOMIS Imprisonment Status value`(invalidStatus: String) {
    // Given

    // When
    val actual = validator.isValid(invalidStatus, constraintValidatorContext)

    // Then
    assertThat(actual).isTrue()
  }

  @ParameterizedTest
  @CsvSource(
    "DTOR_104",
    "DTOR_105",
    "DTO_YOI",
    "HMP",
    "PPEXT_SENT",
    "SENTCJ03",
  )
  fun `should return false given invalid NOMIS Imprisonment Status value`(invalidStatus: String) {
    // Given

    // When
    val actual = validator.isValid(invalidStatus, constraintValidatorContext)

    // Then
    assertThat(actual).isFalse()
  }
}
