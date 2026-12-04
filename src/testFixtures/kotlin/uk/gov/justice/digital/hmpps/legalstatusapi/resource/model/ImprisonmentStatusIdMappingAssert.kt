package uk.gov.justice.digital.hmpps.legalstatusapi.resource.model

import org.assertj.core.api.AbstractAssert
import java.util.UUID

fun assertThat(actual: ImprisonmentStatusIdMapping?) = ImprisonmentStatusIdMappingAssert(actual)

class ImprisonmentStatusIdMappingAssert(actual: ImprisonmentStatusIdMapping?) : AbstractAssert<ImprisonmentStatusIdMappingAssert, ImprisonmentStatusIdMapping?>(actual, ImprisonmentStatusIdMappingAssert::class.java) {

  fun hasNomisBookingId(expected: Long): ImprisonmentStatusIdMappingAssert {
    isNotNull
    with(actual!!) {
      if (nomisBookingId != expected) {
        failWithMessage("Expected nomisBookingId to be $expected, but was $nomisBookingId")
      }
    }
    return this
  }

  fun hasNomisSequenceNumber(expected: Long): ImprisonmentStatusIdMappingAssert {
    isNotNull
    with(actual!!) {
      if (nomisSequenceNumber != expected) {
        failWithMessage("Expected nomisSequenceNumber to be $expected, but was $nomisSequenceNumber")
      }
    }
    return this
  }

  fun hasDpsId(expected: UUID): ImprisonmentStatusIdMappingAssert {
    isNotNull
    with(actual!!) {
      if (dpsId != expected) {
        failWithMessage("Expected dpsId to be $expected, but was $dpsId")
      }
    }
    return this
  }

  fun dpsIdIsNotOneOf(ids: Collection<UUID>): ImprisonmentStatusIdMappingAssert {
    isNotNull
    with(actual!!) {
      if (ids.contains(dpsId)) {
        failWithMessage("Expected dpsId to not be one of $ids, but was $dpsId")
      }
    }
    return this
  }
}
