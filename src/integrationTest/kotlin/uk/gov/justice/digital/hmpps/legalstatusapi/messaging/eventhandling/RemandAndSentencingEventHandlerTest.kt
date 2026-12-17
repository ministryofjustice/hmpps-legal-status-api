package uk.gov.justice.digital.hmpps.legalstatusapi.messaging.eventhandling

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowable
import org.awaitility.kotlin.await
import org.awaitility.kotlin.matches
import org.awaitility.kotlin.untilAsserted
import org.awaitility.kotlin.untilCallTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.support.TransactionTemplate
import uk.gov.justice.digital.hmpps.legalstatusapi.IntegrationTestBase
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prisonersearch.PrisonerNotFoundException
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.ImprisonmentStatusCalculatedAtEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.ImprisonmentStatusCalculatedAtRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.IMPRISONMENT_STATUS_CREATED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.EventType.SENTENCE_UPDATED
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.HmppsDomainEvent
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.MessageSource
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.aHmppsDomainEvent
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.aValidImprisonmentStatusCreatedAdditionalInformation
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.manageoffences.resource.model.OffenceSeverityRating
import uk.gov.justice.digital.hmpps.personlocation.resource.model.aValidPeriodOfCustody
import uk.gov.justice.digital.hmpps.personlocation.resource.model.aValidPreviousPeriod
import uk.gov.justice.digital.hmpps.prisonersearch.resource.model.aValidPrisoner
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonCharges
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidPersonCharge
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidSentenceTypeDetails
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.CompletableFuture
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.assertThat as assertThatEvent

@ActiveProfiles("integration-test", "ticking-clock")
class RemandAndSentencingEventHandlerTest : IntegrationTestBase() {

  @Autowired
  private lateinit var eventHandler: RemandAndSentencingEventHandler

  @Autowired
  private lateinit var imprisonmentStatusCalculatedAtRepository: ImprisonmentStatusCalculatedAtRepository

  @Autowired
  private lateinit var offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository

  @Autowired
  private lateinit var transactionTemplate: TransactionTemplate

  private lateinit var prisonNumber: String

  private val prisonId = "LFI"

  private lateinit var event: HmppsDomainEvent

  @BeforeEach
  fun beforeEach() {
    messagingHelper.purgeOutboundEventsQueue()
    imprisonmentStatusCalculatedAtRepository.deleteAll()
    offenderImprisonmentStatusRepository.deleteAll()

    stubGetTokenFromHmppsAuth()
    stubNomisFeatureToggleOn()

    prisonNumber = randomValidPrisonNumber()
    val prisoner = aValidPrisoner(prisonNumber = prisonNumber, prisonId = prisonId)
    stubGetPrisonerFromPrisonerSearchApi(prisoner)

    stubGetLatestPeriodOfCustodyFromPersonLocationApi(
      prisonNumber,
      aValidPeriodOfCustody(previousPeriod = aValidPreviousPeriod(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00"))),
    )

    val personCharges = PersonCharges(listOf(aValidPersonCharge()))
    stubGetChargesFromRemandAndSentencingApi(
      prisonNumber = prisonNumber,
      fromDate = LocalDate.parse("2025-01-21"), // The day after the previous period of custody concluded
      toDate = LocalDate.now(clock),
      response = personCharges,
    )
    personCharges.charges.forEach {
      it.sentence?.sentenceType?.sentenceTypeUuid?.run {
        stubGetSentenceTypeDetails(aValidSentenceTypeDetails(sentenceTypeUuid = this))
      }
    }
    personCharges.charges.map {
      OffenceSeverityRating(it.offenceCode, "10")
    }.also {
      stubGetOffenceSeverities(it.map { it.offenceCode }.toSet(), it)
    }

    event = aHmppsDomainEvent(
      prisonNumber = prisonNumber,
      eventType = SENTENCE_UPDATED,
    )
  }

  @Nested
  inner class SingleThreadTests {
    @Test
    fun `should calculate Imprisonment Status and create new ImprisonmentStatusCalculatedAtEntity given no ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      val now = LocalDateTime.now(clock)

      // When
      eventHandler.handle(event)

      // Then
      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(1)
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .hasVersion(0)
          .wasCalculatedAfter(now)

        assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(1)
        assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
          .hasPrisonId(prisonId)
          .hasSource(SourceSystem.DPS)
          .hasImprisonmentStatus("ADIMP_ORA20")
      }
    }

    @Test
    fun `should calculate Imprisonment Status and update ImprisonmentStatusCalculatedAtEntity given ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      transactionTemplate.execute {
        offenderImprisonmentStatusRepository.save(
          OffenderImprisonmentStatusEntity(
            prisonNumber = prisonNumber,
            prisonId = prisonId,
            source = SourceSystem.DPS,
            imprisonmentStatus = "SENT03",
          ),
        )
        imprisonmentStatusCalculatedAtRepository.save(
          ImprisonmentStatusCalculatedAtEntity(
            prisonNumber = prisonNumber,
            calculatedAt = LocalDateTime.now(clock).minus(1, ChronoUnit.HOURS),
          ),
        )
      }

      val now = LocalDateTime.now(clock)

      // When
      eventHandler.handle(event)

      // Then
      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(1)
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .hasVersion(1)
          .wasCalculatedAfter(now)
      }

      assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(2)
      assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
        .hasPrisonId(prisonId)
        .hasSource(SourceSystem.DPS)
        .hasImprisonmentStatus("ADIMP_ORA20")
    }

    @Test
    fun `should not calculate Imprisonment Status given recent ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      val originalCalculatedAt = LocalDateTime.now(clock).minus(1, ChronoUnit.SECONDS)
      transactionTemplate.execute {
        offenderImprisonmentStatusRepository.save(
          OffenderImprisonmentStatusEntity(
            prisonNumber = prisonNumber,
            prisonId = prisonId,
            source = SourceSystem.DPS,
            imprisonmentStatus = "SENT03",
          ),
        )
        imprisonmentStatusCalculatedAtRepository.save(
          ImprisonmentStatusCalculatedAtEntity(
            prisonNumber = prisonNumber,
            calculatedAt = originalCalculatedAt,
          ),
        )
      }

      // When
      eventHandler.handle(event)

      // Then
      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(1)
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .hasVersion(0)
          .wasCalculatedAt(originalCalculatedAt)

        assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(1)
        assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
          .hasPrisonId(prisonId)
          .hasSource(SourceSystem.DPS)
          .hasImprisonmentStatus("SENT03")
      }
    }
  }

  @Nested
  inner class ImprisonmentStatusCreatedEventTests {
    @Test
    fun `should publish one event with source DPS given Imprisonment Status is calculated and saved`() {
      // When
      eventHandler.handle(event)

      // Then
      assertOneImprisonmentStatusCreatedEventPublished()
    }

    @Test
    fun `should not publish an event given an API call fails`() {
      // Given
      // Prisoner Search has no stub for this prison number, so the API call fails
      val unknownPrisonerEvent = aHmppsDomainEvent(
        prisonNumber = randomValidPrisonNumber(),
        eventType = SENTENCE_UPDATED,
      )

      // When
      val actual = catchThrowable { eventHandler.handle(unknownPrisonerEvent) }

      // Then
      assertThat(actual).isInstanceOf(PrisonerNotFoundException::class.java)
      assertNothingSavedAndNoEventPublished()
    }

    @Test
    fun `should not publish an event given RaS returns no charges`() {
      // Given
      stubGetChargesFromRemandAndSentencingApi(
        prisonNumber = prisonNumber,
        fromDate = LocalDate.parse("2025-01-21"),
        toDate = LocalDate.now(clock),
        response = PersonCharges(emptyList()),
      )

      // When
      eventHandler.handle(event)

      // Then
      assertNothingSavedAndNoEventPublished()
    }

    @Test
    fun `should not publish an event given the feature toggle is off for the prison`() {
      // Given
      stubNomisFeatureToggle("LEGAL_STATUS", emptyList())

      // When
      eventHandler.handle(event)

      // Then
      assertNothingSavedAndNoEventPublished()
    }

    @Test
    fun `should not publish an event given Imprisonment Status was calculated recently`() {
      // Given
      imprisonmentStatusCalculatedAtRepository.save(
        ImprisonmentStatusCalculatedAtEntity(
          prisonNumber = prisonNumber,
          calculatedAt = LocalDateTime.now(clock).minus(1, ChronoUnit.SECONDS),
        ),
      )

      // When
      eventHandler.handle(event)

      // Then
      assertNothingSavedAndNoEventPublished()
    }

    private fun assertNothingSavedAndNoEventPublished() {
      assertThat(offenderImprisonmentStatusRepository.count()).isZero()
      messagingHelper.assertNoOutboundEventsPublished()
    }
  }

  @Nested
  inner class ConcurrentThreadTests {
    @Test
    fun `only 1 thread should calculate Imprisonment Status and create new ImprisonmentStatusCalculatedAtEntity given no ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      val now = LocalDateTime.now(clock)

      // When
      val completableFuture1 = CompletableFuture.supplyAsync { runCatching { eventHandler.handle(event) } }
      val completableFuture2 = CompletableFuture.supplyAsync { runCatching { eventHandler.handle(event) } }

      // Then
      await untilAsserted {
        assertThat(
          // Both CompletableFutures should be done, and one should be a success and one should be a failure (exception)
          (completableFuture1.isDone && completableFuture2.isDone) &&
            (completableFuture1.get().isSuccess && completableFuture2.get().isFailure) ||
            (completableFuture1.get().isFailure && completableFuture2.get().isSuccess),
        ).isTrue
      }

      val completableFuture1Result = completableFuture1.get()
      val completableFuture2Result = completableFuture2.get()
      // Either CompletableFuture 1 or 2 will be an exception - assert that it is the correct type. It will be one of the subclasses of DataAccessException depending on exactly which part failed
      if (completableFuture1Result.isFailure) {
        assertThat(completableFuture1Result.exceptionOrNull()).isInstanceOf(DataAccessException::class.java)
      } else {
        assertThat(completableFuture2Result.exceptionOrNull()).isInstanceOf(DataAccessException::class.java)
      }

      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(1)
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .hasVersion(0)
          .wasCalculatedAfter(now)

        assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(1)
        assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
          .hasPrisonId(prisonId)
          .hasSource(SourceSystem.DPS)
          .hasImprisonmentStatus("ADIMP_ORA20")
      }
      assertOneImprisonmentStatusCreatedEventPublished()
    }

    @Test
    fun `only 1 thread should calculate Imprisonment Status and update ImprisonmentStatusCalculatedAtEntity given ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      transactionTemplate.execute {
        offenderImprisonmentStatusRepository.save(
          OffenderImprisonmentStatusEntity(
            prisonNumber = prisonNumber,
            prisonId = prisonId,
            source = SourceSystem.DPS,
            imprisonmentStatus = "SENT03",
          ),
        )
        imprisonmentStatusCalculatedAtRepository.save(
          ImprisonmentStatusCalculatedAtEntity(
            prisonNumber = prisonNumber,
            calculatedAt = LocalDateTime.now(clock).minus(1, ChronoUnit.HOURS),
          ),
        )
      }

      val now = LocalDateTime.now(clock)

      // When
      val completableFuture1 = CompletableFuture.supplyAsync { runCatching { eventHandler.handle(event) } }
      val completableFuture2 = CompletableFuture.supplyAsync { runCatching { eventHandler.handle(event) } }

      // Then
      await untilAsserted {
        assertThat(
          // Both CompletableFutures should be done, and one should be a success and one should be a failure (exception)
          (completableFuture1.isDone && completableFuture2.isDone) &&
            (completableFuture1.get().isSuccess && completableFuture2.get().isFailure) ||
            (completableFuture1.get().isFailure && completableFuture2.get().isSuccess),
        ).isTrue
      }

      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(1)
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .hasVersion(1)
          .wasCalculatedAfter(now)

        assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(2)
        assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
          .hasPrisonId(prisonId)
          .hasSource(SourceSystem.DPS)
          .hasImprisonmentStatus("ADIMP_ORA20")
      }
      assertOneImprisonmentStatusCreatedEventPublished()
    }

    @Test
    fun `no thread should calculate Imprisonment Status given recent ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      val originalCalculatedAt = LocalDateTime.now(clock).minus(1, ChronoUnit.SECONDS)
      transactionTemplate.execute {
        offenderImprisonmentStatusRepository.save(
          OffenderImprisonmentStatusEntity(
            prisonNumber = prisonNumber,
            prisonId = prisonId,
            source = SourceSystem.DPS,
            imprisonmentStatus = "SENT03",
          ),
        )
        imprisonmentStatusCalculatedAtRepository.save(
          ImprisonmentStatusCalculatedAtEntity(
            prisonNumber = prisonNumber,
            calculatedAt = originalCalculatedAt,
          ),
        )
      }

      // When
      val completableFuture1 = CompletableFuture.supplyAsync { runCatching { eventHandler.handle(event) } }
      val completableFuture2 = CompletableFuture.supplyAsync { runCatching { eventHandler.handle(event) } }

      // Then
      await untilAsserted {
        assertThat(
          // Both CompletableFutures should be done, and both should be a success, even though neither calculated the Imprisonment Status
          (completableFuture1.isDone && completableFuture2.isDone) &&
            (completableFuture1.get().isSuccess && completableFuture2.get().isSuccess),
        ).isTrue
      }

      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(1)
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .hasVersion(0)
          .wasCalculatedAt(originalCalculatedAt)

        assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(1)
        assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
          .hasPrisonId(prisonId)
          .hasSource(SourceSystem.DPS)
          .hasImprisonmentStatus("SENT03")
      }
    }
  }

  /**
   * The prison ID is too long for the PRISON_ID column, so the database rejects the Imprisonment Status record. This makes
   * a real database error, with the exception type that Spring gives us when the transaction commits.
   */
  @Nested
  inner class FailedSaveTests {
    @BeforeEach
    fun setUp() {
      stubGetPrisonerFromPrisonerSearchApi(aValidPrisoner(prisonNumber = prisonNumber, prisonId = "TOO_LONG"))
    }

    @Test
    fun `should remove ImprisonmentStatusCalculatedAtEntity so that a retry is not skipped given no ImprisonmentStatusCalculatedAtEntity exists`() {
      // When
      val firstAttempt = catchThrowable { eventHandler.handle(event) }

      // Then
      assertThat(firstAttempt).isInstanceOf(DataIntegrityViolationException::class.java)
      assertThat(imprisonmentStatusCalculatedAtRepository.count()).isEqualTo(0)
      assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(0)
      messagingHelper.assertNoOutboundEventsPublished()

      // When the message is retried immediately and the save works
      stubGetPrisonerFromPrisonerSearchApi(aValidPrisoner(prisonNumber = prisonNumber, prisonId = prisonId))
      eventHandler.handle(event)

      // Then
      assertThat(offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber))
        .hasPrisonId(prisonId)
        .hasSource(SourceSystem.DPS)
        .hasImprisonmentStatus("ADIMP_ORA20")
      assertOneImprisonmentStatusCreatedEventPublished()
    }

    @Test
    fun `should set ImprisonmentStatusCalculatedAtEntity back to its previous value given ImprisonmentStatusCalculatedAtEntity exists`() {
      // Given
      val originalCalculatedAt = LocalDateTime.now(clock).minus(1, ChronoUnit.DAYS)
      imprisonmentStatusCalculatedAtRepository.save(
        ImprisonmentStatusCalculatedAtEntity(
          prisonNumber = prisonNumber,
          calculatedAt = originalCalculatedAt,
        ),
      )

      // When
      val actual = catchThrowable { eventHandler.handle(event) }

      // Then
      assertThat(actual).isInstanceOf(DataIntegrityViolationException::class.java)
      assertThat(offenderImprisonmentStatusRepository.count()).isEqualTo(0)
      transactionTemplate.execute {
        assertThat(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
          .wasCalculatedAt(originalCalculatedAt)
      }
    }
  }

  /**
   * Asserts that exactly one `imprisonment-status.created` event was published, and that it is for the latest saved
   * Imprisonment Status of the prisoner.
   */
  private fun assertOneImprisonmentStatusCreatedEventPublished() {
    val savedId = offenderImprisonmentStatusRepository.findLatestByPrisonNumber(prisonNumber)!!.id!!
    await untilCallTo { messagingHelper.messagesOnOutboundEventsQueue() } matches { it == 1 }
    assertThatEvent(messagingHelper.receiveOutboundEvents().single().event)
      .hasEventType(IMPRISONMENT_STATUS_CREATED)
      .isForPrisonNumber(prisonNumber)
      .hasDetailUrl("http://localhost:8081/imprisonment-status/$savedId")
      .hasAdditionalInformation(
        aValidImprisonmentStatusCreatedAdditionalInformation(imprisonmentStatusId = savedId, source = MessageSource.DPS),
      )
  }
}
