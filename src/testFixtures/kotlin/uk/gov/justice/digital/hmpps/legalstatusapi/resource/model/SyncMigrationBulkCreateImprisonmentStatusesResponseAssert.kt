package uk.gov.justice.digital.hmpps.legalstatusapi.resource.model

import org.assertj.core.api.AbstractAssert
import java.util.function.Consumer

fun assertThat(actual: SyncMigrationBulkCreateImprisonmentStatusesResponse?) = SyncMigrationBulkCreateImprisonmentStatusesResponseAssert(actual)

class SyncMigrationBulkCreateImprisonmentStatusesResponseAssert(actual: SyncMigrationBulkCreateImprisonmentStatusesResponse?) : AbstractAssert<SyncMigrationBulkCreateImprisonmentStatusesResponseAssert, SyncMigrationBulkCreateImprisonmentStatusesResponse?>(actual, SyncMigrationBulkCreateImprisonmentStatusesResponseAssert::class.java) {

  fun hasNumberOfCreatedIdMappings(expected: Int): SyncMigrationBulkCreateImprisonmentStatusesResponseAssert {
    isNotNull
    with(actual!!) {
      if (createdImprisonmentStatusIds.size != expected) {
        failWithMessage("Expected number of created ID mappings to be $expected, but was ${createdImprisonmentStatusIds.size}")
      }
    }
    return this
  }

  /**
   * Allows for assertion chaining into the specified child [ImprisonmentStatusIdMapping]. Takes a lambda as the method argument
   * to call assertion methods provided by [ImprisonmentStatusIdMappingAssert].
   * Returns this [SyncMigrationBulkCreateImprisonmentStatusesResponseAssert] to allow further chained assertions on the
   * parent [SyncMigrationBulkCreateImprisonmentStatusesResponse]
   *
   * The `idMappingNumber` parameter is not zero indexed to make for better readability in tests. IE. the first ID Mapping
   * should be referenced as `.idMapping(1) { .... }`
   */
  fun idMapping(idMappingNumber: Int, consumer: Consumer<ImprisonmentStatusIdMappingAssert>): SyncMigrationBulkCreateImprisonmentStatusesResponseAssert {
    isNotNull
    with(actual!!) {
      val idMapping = createdImprisonmentStatusIds[idMappingNumber - 1]
      consumer.accept(assertThat(idMapping))
    }
    return this
  }

  /**
   * Allows for assertion chaining into all child [ImprisonmentStatusIdMapping]s. Takes a lambda as the method argument
   * to call assertion methods provided by [ImprisonmentStatusIdMappingAssert].
   * Returns this [SyncMigrationBulkCreateImprisonmentStatusesResponseAssert] to allow further chained assertions on the
   * parent [SyncMigrationBulkCreateImprisonmentStatusesResponse]
   * The assertions on all [ImprisonmentStatusIdMapping]s must pass as true.
   */
  fun allIdMappings(consumer: Consumer<ImprisonmentStatusIdMappingAssert>): SyncMigrationBulkCreateImprisonmentStatusesResponseAssert {
    isNotNull
    with(actual!!) {
      createdImprisonmentStatusIds.forEach {
        consumer.accept(assertThat(it))
      }
    }
    return this
  }
}
