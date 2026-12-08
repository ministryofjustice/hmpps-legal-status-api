package uk.gov.justice.digital.hmpps.legalstatusapi.resource.model

import org.assertj.core.api.AbstractAssert
import java.util.function.Consumer

fun assertThat(actual: ImprisonmentStatusesResponse?) = ImprisonmentStatusesResponseAssert(actual)

class ImprisonmentStatusesResponseAssert(actual: ImprisonmentStatusesResponse?) : AbstractAssert<ImprisonmentStatusesResponseAssert, ImprisonmentStatusesResponse?>(actual, ImprisonmentStatusesResponseAssert::class.java) {

  fun hasNumberOfImprisonmentStatuses(expected: Int): ImprisonmentStatusesResponseAssert {
    isNotNull
    with(actual!!) {
      if (imprisonmentStatuses.size != expected) {
        failWithMessage("Expected number of imprisonment statuses to be $expected, but was ${imprisonmentStatuses.size}")
      }
    }
    return this
  }

  /**
   * Allows for assertion chaining into the specified child [ImprisonmentStatusesResponse]. Takes a lambda as the method argument
   * to call assertion methods provided by [ImprisonmentStatusesResponseAssert].
   * Returns this [ImprisonmentStatusesResponseAssert] to allow further chained assertions on the
   * parent [ImprisonmentStatusesResponse]
   *
   * The `statusNumber` parameter is not zero indexed to make for better readability in tests. IE. the first Imprisonment Status
   * should be referenced as `.statusNumber(1) { .... }`
   */
  fun imprisonmentStatus(statusNumber: Int, consumer: Consumer<ImprisonmentStatusResponseAssert>): ImprisonmentStatusesResponseAssert {
    isNotNull
    with(actual!!) {
      val imprisonmentStatus = imprisonmentStatuses[statusNumber - 1]
      consumer.accept(assertThat(imprisonmentStatus))
    }
    return this
  }

  /**
   * Allows for assertion chaining into all child [ImprisonmentStatusesResponse]s. Takes a lambda as the method argument
   * to call assertion methods provided by [ImprisonmentStatusesResponseAssert].
   * Returns this [ImprisonmentStatusesResponseAssert] to allow further chained assertions on the
   * parent [ImprisonmentStatusesResponse]
   * The assertions on all [ImprisonmentStatusesResponse]s must pass as true.
   */
  fun allImprisonmentStatuses(consumer: Consumer<ImprisonmentStatusResponseAssert>): ImprisonmentStatusesResponseAssert {
    isNotNull
    with(actual!!) {
      imprisonmentStatuses.forEach {
        consumer.accept(assertThat(it))
      }
    }
    return this
  }
}
