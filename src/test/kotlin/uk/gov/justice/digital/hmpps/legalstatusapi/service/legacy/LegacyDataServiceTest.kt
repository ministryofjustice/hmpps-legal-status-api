package uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowable
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.mockito.ArgumentCaptor
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.firstValue
import org.mockito.kotlin.given
import org.mockito.kotlin.never
import org.mockito.kotlin.secondValue
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.verifyNoMoreInteractions
import org.springframework.context.ApplicationEventPublisher
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.SimpleTransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.json.JsonMapper
import uk.gov.justice.digital.hmpps.legalstatusapi.client.personlocation.PeriodOfCustodyNotFoundException
import uk.gov.justice.digital.hmpps.legalstatusapi.client.personlocation.PersonLocationApiClient
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prison.PrisonApiException
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prisonersearch.PrisonerSearchApiClient
import uk.gov.justice.digital.hmpps.legalstatusapi.client.prisonersearch.PrisonerSearchApiException
import uk.gov.justice.digital.hmpps.legalstatusapi.client.remandandsentencing.PrisonerCharges
import uk.gov.justice.digital.hmpps.legalstatusapi.client.remandandsentencing.RemandAndSentencingApiClient
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.ImprisonmentStatusCalculatedAtEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.OffenderImprisonmentStatusEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.SourceSystem
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.anImprisonmentStatusCalculatedAtEntity
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.entity.assertThat
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.legacy.entity.ImprisonmentStatus
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.ImprisonmentStatusCalculatedAtRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.database.jpa.repository.OffenderImprisonmentStatusRepository
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.ImprisonmentStatusCreatedEvent
import uk.gov.justice.digital.hmpps.legalstatusapi.messaging.MessageSource
import uk.gov.justice.digital.hmpps.legalstatusapi.randomValidPrisonNumber
import uk.gov.justice.digital.hmpps.legalstatusapi.service.FeatureToggleService
import uk.gov.justice.digital.hmpps.legalstatusapi.service.legacy.NotCalculatedReason.CURRENT_PERIOD_OF_CUSTODY_CONCLUDED
import uk.gov.justice.digital.hmpps.personlocation.resource.model.aValidPeriodOfCustody
import uk.gov.justice.digital.hmpps.personlocation.resource.model.aValidPreviousPeriod
import uk.gov.justice.digital.hmpps.prisonersearch.resource.model.aValidPrisoner
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.ChargeLegacyData
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.PersonCharge
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceLegacyData
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.SentenceTypeDetails.Classification.STANDARD
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidChargeOutcome
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidPersonCharge
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidPersonSentence
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidSentenceType
import uk.gov.justice.digital.hmpps.remandandsentencing.resource.model.aValidSentenceTypeDetails
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Optional
import java.util.UUID

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LegacyDataServiceTest {

  private val durationBeforeRecalculationRequired = Duration.ofSeconds(10)

  private val imprisonmentStatusCalculatedAtRepository: ImprisonmentStatusCalculatedAtRepository = mock()

  private val offenderImprisonmentStatusRepository: OffenderImprisonmentStatusRepository = mock()

  private val prisonerSearchApiClient: PrisonerSearchApiClient = mock()

  private val personLocationApiClient: PersonLocationApiClient = mock()

  private val remandAndSentencingApiClient: RemandAndSentencingApiClient = mock()

  private val legacySentencingDataMapper: LegacySentencingDataMapper = mock()

  private val imprisonmentStatusCalculator: ImprisonmentStatusCalculator = mock()

  private val fixedTimestamp = Instant.parse("2026-04-17T09:13:22.123Z")
  private val clock = Clock.fixed(fixedTimestamp, ZoneId.of("UTC"))

  private val jsonMapper = JsonMapper.builder().build()

  private val transactionManager: PlatformTransactionManager = mock()

  private val featureToggleService: FeatureToggleService = mock()

  private val applicationEventPublisher: ApplicationEventPublisher = mock()

  private val savedImprisonmentStatusId = UUID.randomUUID()

  private val legacyDataService = LegacyDataService(
    durationBeforeRecalculationRequired,
    imprisonmentStatusCalculatedAtRepository,
    offenderImprisonmentStatusRepository,
    prisonerSearchApiClient,
    personLocationApiClient,
    remandAndSentencingApiClient,
    legacySentencingDataMapper,
    clock,
    imprisonmentStatusCalculator,
    jsonMapper,
    TransactionTemplate(transactionManager),
    featureToggleService,
    applicationEventPublisher,
  )

  @BeforeAll
  fun beforeAll() {
    given(transactionManager.getTransaction(anyOrNull())).willReturn(SimpleTransactionStatus())
    given(imprisonmentStatusCalculatedAtRepository.save(any<ImprisonmentStatusCalculatedAtEntity>())).willAnswer {
      it.arguments[0]
    }
  }

  // By default, the prisoner has a period of custody with no previous period, so RaS is called with no fromDate
  @BeforeEach
  fun setUp() {
    Mockito.reset(
      remandAndSentencingApiClient,
      prisonerSearchApiClient,
      personLocationApiClient,
      imprisonmentStatusCalculatedAtRepository,
      offenderImprisonmentStatusRepository,
      imprisonmentStatusCalculator,
      legacySentencingDataMapper,
      featureToggleService,
      applicationEventPublisher,
    )
    given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(aValidPeriodOfCustody(previousPeriod = null))
  }

  @Test
  fun `should calculate Imprisonment Status from all of the prisoner's RaS charges`() {
    // Given
    val prisonNumber = randomValidPrisonNumber()
    given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, prisonId = "LFI"))
    given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
      aValidPeriodOfCustody(previousPeriod = aValidPreviousPeriod(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00"))),
    )

    val sentenceTypeUuid = UUID.randomUUID()
    val prisonerCharges = aRasPrisonerCharges(
      aValidPersonCharge(offenceCode = "TH68010", outcome = aValidChargeOutcome(nomisCode = "1002"), sentence = aValidPersonSentence(sentenceType = aValidSentenceType(sentenceTypeUuid))),
      aValidPersonCharge(offenceCode = "CJ88116", legacyData = ChargeLegacyData(nomisOutcomeCode = "4565"), sentence = aValidPersonSentence(legacyData = SentenceLegacyData(postedDate = "2026-01-01", sentenceCalcType = "ADIMP_ORA", sentenceCategory = "2020"), sentenceType = null), outcome = null),
      aValidPersonCharge(offenceCode = "SX56025-029N", sentence = null, outcome = null, legacyData = null),
    )
    given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull()))
      .willReturn(prisonerCharges)
    given(legacySentencingDataMapper.fromPrisonerCharges(any())).willReturn(
      LegacySentencingData(
        sentences = listOf(
          aRasSentence(offence = anOffence(offenceCode = "TH68010", outcomeCode = "1002"), legacySentenceCalcType = "ADIMP", legacySentenceCategory = "2003"),
          aLegacySentence(offence = Offence(offenceCode = "CJ88116", outcomeCode = "4565"), sentenceCalcType = "ADIMP_ORA", sentenceCategory = "2020"),
        ),
        unSentencedOffences = emptyList(),
      ),
    )
    given(imprisonmentStatusCalculator.calculate(any())).willReturn(ImprisonmentStatusCalculation(ImprisonmentStatus.SENT03, "TH68010", CalculatedFrom.SENTENCE))

    given(featureToggleService.isLegalStatusEnabledIn(any())).willReturn(true)
    given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
      .willAnswer { it.getArgument<OffenderImprisonmentStatusEntity>(0).apply { id = savedImprisonmentStatusId } }

    // When
    val actual = legacyDataService.calculateImprisonmentStatus(prisonNumber)

    // Then
    assertThat(actual).isEqualTo("SENT03")
    verify(prisonerSearchApiClient).getPrisoner(prisonNumber)
    verify(personLocationApiClient).getLatestPeriodOfCustody(prisonNumber)
    verify(remandAndSentencingApiClient).getPrisonerCharges(prisonNumber, LocalDate.parse("2025-01-21"), LocalDate.now(clock))
    verify(legacySentencingDataMapper).fromPrisonerCharges(prisonerCharges.charges)
    verify(imprisonmentStatusCalculator).calculate(
      LegacySentencingData(
        sentences = listOf(
          aRasSentence(classification = STANDARD, legacySentenceCalcType = "ADIMP", legacySentenceCategory = "2003", offence = Offence(offenceCode = "TH68010", outcomeCode = "1002")),
          aLegacySentence(sentenceCalcType = "ADIMP_ORA", sentenceCategory = "2020", offence = Offence(offenceCode = "CJ88116", outcomeCode = "4565")),
        ),
        unSentencedOffences = emptyList(),
      ),
    )

    verify(featureToggleService).isLegalStatusEnabledIn("LFI")
    val saveArgumentCaptor = ArgumentCaptor.forClass(OffenderImprisonmentStatusEntity::class.java)
    verify(offenderImprisonmentStatusRepository).save(saveArgumentCaptor.capture())
    assertThat(saveArgumentCaptor.firstValue)
      .isForPrisonNumber(prisonNumber)
      .hasPrisonId("LFI")
      .hasImprisonmentStatus("SENT03")
      .hasSource(SourceSystem.DPS)
    verify(applicationEventPublisher).publishEvent(
      ImprisonmentStatusCreatedEvent(
        imprisonmentStatusId = savedImprisonmentStatusId,
        prisonNumber = prisonNumber,
        source = MessageSource.DPS,
      ),
    )
  }

  @Test
  fun `should not save the Imprisonment Status or raise an event given the feature toggle is off for the prison`() {
    // Given
    val prisonNumber = randomValidPrisonNumber()
    given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, prisonId = "LFI"))
    given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges(aValidPersonCharge()))
    given(legacySentencingDataMapper.fromPrisonerCharges(any())).willReturn(LegacySentencingData())
    given(imprisonmentStatusCalculator.calculate(any())).willReturn(ImprisonmentStatusCalculation(ImprisonmentStatus.SENT03, "TH68010", CalculatedFrom.SENTENCE))
    given(featureToggleService.isLegalStatusEnabledIn(any())).willReturn(false)

    // When
    val actual = legacyDataService.calculateImprisonmentStatus(prisonNumber)

    // Then
    assertThat(actual).isEqualTo("SENT03")
    verify(featureToggleService).isLegalStatusEnabledIn("LFI")
    verifyNoInteractions(offenderImprisonmentStatusRepository, applicationEventPublisher)
  }

  @Test
  fun `should return the calculation with its inputs and the NOMIS Imprisonment Status`() {
    // Given
    val prisonNumber = randomValidPrisonNumber()
    val receptionDate = LocalDate.now().minusMonths(3)
    given(prisonerSearchApiClient.getPrisoner(any())).willReturn(
      aValidPrisoner(
        prisonNumber = prisonNumber,
        prisonId = "MDI",
        receptionDate = receptionDate,
        imprisonmentStatus = "LR",
      ),
    )
    given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
      aValidPeriodOfCustody(previousPeriod = aValidPreviousPeriod(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00"))),
    )
    given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(
      aRasPrisonerCharges(aValidPersonCharge(offenceCode = "TH68010", outcome = aValidChargeOutcome(nomisCode = "1002"), sentence = null)),
    )
    val calculation = ImprisonmentStatusCalculation(ImprisonmentStatus.UNKNOWN, "TH68010", CalculatedFrom.CHARGE_OUTCOME)
    given(imprisonmentStatusCalculator.calculate(any())).willReturn(calculation)

    given(legacySentencingDataMapper.fromPrisonerCharges(any())).willReturn(
      LegacySentencingData(
        sentences = emptyList(),
        unSentencedOffences = listOf(
          anOffence(offenceCode = "TH68010", outcomeCode = "1002"),
        ),
      ),
    )

    given(featureToggleService.isLegalStatusEnabledIn(any())).willReturn(true)
    given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
      .willAnswer { it.getArgument<OffenderImprisonmentStatusEntity>(0).apply { id = savedImprisonmentStatusId } }

    // When
    val actual = legacyDataService.calculate(prisonNumber)

    // Then
    assertThat(actual.prisonNumber).isEqualTo(prisonNumber)
    assertThat(actual.nomisImprisonmentStatus).isEqualTo("LR")
    assertThat(actual.receptionDate).isEqualTo(receptionDate)
    assertThat(actual.previousPeriodConcludedAt).isEqualTo(LocalDateTime.parse("2025-01-20T09:00:00"))
    assertThat(actual.chargesWindowStart).isEqualTo(LocalDate.parse("2025-01-21"))
    assertThat(actual.calculation).isEqualTo(calculation)
    assertThat(actual.sentencingData).isEqualTo(LegacySentencingData(unSentencedOffences = listOf(Offence(offenceCode = "TH68010", outcomeCode = "1002"))))
    assertThat(actual.calculatedAt).isEqualTo(fixedTimestamp)

    verify(featureToggleService).isLegalStatusEnabledIn("MDI")
    val saveArgumentCaptor = ArgumentCaptor.forClass(OffenderImprisonmentStatusEntity::class.java)
    verify(offenderImprisonmentStatusRepository).save(saveArgumentCaptor.capture())
    assertThat(saveArgumentCaptor.firstValue)
      .isForPrisonNumber(prisonNumber)
      .hasPrisonId("MDI")
      .hasImprisonmentStatus("UNKNOWN")
      .hasSource(SourceSystem.DPS)
  }

  @Test
  fun `should return the raw RaS charges response and each sentence type looked up as the RaS data`() {
    // Given
    val prisonNumber = randomValidPrisonNumber()
    given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, prisonId = "BXI"))

    val sentenceTypeUuid = UUID.randomUUID()
    val sentenceType = aValidSentenceType(sentenceTypeUuid)
    // Includes a field that our RaS models do not have, which must not be lost
    val rawJson = """{"charges": [], "someNewRasField": 1}"""
    val prisonerCharges = PrisonerCharges(
      charges = listOf(
        aValidPersonCharge(offenceCode = "TH68010", sentence = aValidPersonSentence(sentenceType = sentenceType)),
        aValidPersonCharge(offenceCode = "CJ88116", sentence = aValidPersonSentence(sentenceType = sentenceType)),
      ),
      rawJson = rawJson,
    )
    given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull()))
      .willReturn(prisonerCharges)
    given(legacySentencingDataMapper.fromPrisonerCharges(any())).willReturn(
      LegacySentencingData(
        sentences = listOf(
          aRasSentence(offence = anOffence(offenceCode = "TH68010", outcomeCode = "4565")),
          aRasSentence(offence = anOffence(offenceCode = "CJ88116", outcomeCode = "4565")),
        ),
        sentenceTypeDetailsByUuid = mapOf(sentenceTypeUuid to aValidSentenceTypeDetails(nomisSentenceCalcType = "ADIMP", nomisCjaCode = "2003")),
        unSentencedOffences = emptyList(),
      ),
    )
    given(imprisonmentStatusCalculator.calculate(any())).willReturn(ImprisonmentStatusCalculation(ImprisonmentStatus.SENT03, "TH68010", CalculatedFrom.SENTENCE))

    given(featureToggleService.isLegalStatusEnabledIn(any())).willReturn(true)
    given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>()))
      .willAnswer { it.getArgument<OffenderImprisonmentStatusEntity>(0).apply { id = savedImprisonmentStatusId } }

    // When
    val actual = legacyDataService.calculate(prisonNumber)

    // Then
    val rasData = jsonMapper.readTree(actual.rasData)
    assertThat(rasData["personCharges"]).isEqualTo(jsonMapper.readTree(rawJson))
    assertThat(rasData["sentenceTypeDetails"].propertyNames()).containsExactly(sentenceTypeUuid.toString())
    assertThat(rasData["sentenceTypeDetails"][sentenceTypeUuid.toString()]["nomisSentenceCalcType"].asString()).isEqualTo("ADIMP")
    assertThat(rasData["sentenceTypeDetails"][sentenceTypeUuid.toString()]["nomisCjaCode"].asString()).isEqualTo("2003")
    verify(legacySentencingDataMapper).fromPrisonerCharges(prisonerCharges.charges)

    verify(featureToggleService).isLegalStatusEnabledIn("BXI")
    val saveArgumentCaptor = ArgumentCaptor.forClass(OffenderImprisonmentStatusEntity::class.java)
    verify(offenderImprisonmentStatusRepository).save(saveArgumentCaptor.capture())
    assertThat(saveArgumentCaptor.firstValue)
      .isForPrisonNumber(prisonNumber)
      .hasPrisonId("BXI")
      .hasImprisonmentStatus("SENT03")
      .hasSource(SourceSystem.DPS)
  }

  @Test
  fun `should call RaS with no fromDate given the prisoner has no previous period of custody`() {
    // Given
    val prisonNumber = randomValidPrisonNumber()
    given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, receptionDate = LocalDate.now().minusMonths(3)))
    given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(aValidPeriodOfCustody(previousPeriod = null))
    given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges())
    given(imprisonmentStatusCalculator.calculate(any())).willReturn(ImprisonmentStatusCalculation(ImprisonmentStatus.UNKNOWN, null, CalculatedFrom.CHARGE_OUTCOME))

    // When
    val actual = legacyDataService.calculate(prisonNumber)

    // Then
    verify(remandAndSentencingApiClient).getPrisonerCharges(prisonNumber, null, LocalDate.now(clock))
    assertThat(actual.previousPeriodConcludedAt).isNull()
    assertThat(actual.chargesWindowStart).isNull()
  }

  @Test
  fun `should calculate Imprisonment Status given the prisoner has no period of custody at all`() {
    // Given
    val prisonNumber = randomValidPrisonNumber()
    given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
    given(personLocationApiClient.getLatestPeriodOfCustody(any())).willThrow(
      PeriodOfCustodyNotFoundException(prisonNumber),
    )
    given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges())
    given(imprisonmentStatusCalculator.calculate(any())).willReturn(ImprisonmentStatusCalculation(ImprisonmentStatus.UNKNOWN, null, CalculatedFrom.CHARGE_OUTCOME))

    // When
    val actual = legacyDataService.calculate(prisonNumber)

    // Then
    verify(remandAndSentencingApiClient).getPrisonerCharges(prisonNumber, null, LocalDate.now(clock))
    assertThat(actual.previousPeriodConcludedAt).isNull()
    assertThat(actual.chargesWindowStart).isNull()
  }

  // IS-181: we assume that an empty list of charges from RaS is never valid, so the status is not calculated
  @Nested
  inner class EmptyRasChargesTests {
    @BeforeEach
    fun setUp() {
      Mockito.clearInvocations(imprisonmentStatusCalculator, legacySentencingDataMapper)
    }

    @Test
    fun `should return no calculation with its inputs and the NOMIS Imprisonment Status given RaS returns no charges`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val receptionDate = LocalDate.now().minusMonths(3)
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, receptionDate = receptionDate, imprisonmentStatus = "SENT03"))
      given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
        aValidPeriodOfCustody(previousPeriod = aValidPreviousPeriod(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00"))),
      )
      given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges())
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      // When
      val actual = legacyDataService.calculate(prisonNumber)

      // Then
      assertThat(actual.calculation).isNull()
      assertThat(actual.prisonNumber).isEqualTo(prisonNumber)
      assertThat(actual.notCalculatedReason).isEqualTo(NotCalculatedReason.NO_RAS_CHARGES)
      assertThat(actual.nomisImprisonmentStatus).isEqualTo("SENT03")
      assertThat(actual.receptionDate).isEqualTo(receptionDate)
      assertThat(actual.previousPeriodConcludedAt).isEqualTo(LocalDateTime.parse("2025-01-20T09:00:00"))
      assertThat(actual.chargesWindowStart).isEqualTo(LocalDate.parse("2025-01-21"))
      assertThat(actual.sentencingData).isEqualTo(LegacySentencingData(sentences = emptyList(), unSentencedOffences = emptyList()))
      assertThat(jsonMapper.readTree(actual.rasData)).isEqualTo(jsonMapper.readTree("""{"personCharges": {"charges": []}, "sentenceTypeDetails": {}}"""))
      assertThat(actual.calculatedAt).isEqualTo(fixedTimestamp)
      verifyNoInteractions(imprisonmentStatusCalculator, legacySentencingDataMapper, applicationEventPublisher)
    }

    @Test
    fun `should return NOT_CALCULATED from calculateImprisonmentStatus given RaS returns no charges`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
      given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges())
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      // When
      val actual = legacyDataService.calculateImprisonmentStatus(prisonNumber)

      // Then
      assertThat(actual).isEqualTo(NOT_CALCULATED)
    }

    @Test
    fun `should release the lock record given the prisoner has not had an imprisonment status calculated before and RaS returns no charges`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
      given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges())
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      // When
      legacyDataService.calculate(prisonNumber)

      // Then
      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository).save(saveArgumentCaptor.capture())
      assertThat(saveArgumentCaptor.value.prisonNumber).isEqualTo(prisonNumber)
      assertThat(saveArgumentCaptor.value.calculatedAt).isEqualTo(LocalDateTime.now(clock))
      verify(imprisonmentStatusCalculatedAtRepository).deleteById(prisonNumber)
    }

    @Test
    fun `should release the lock record given the prisoner has had an imprisonment status calculated before and RaS returns no charges`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val now = LocalDateTime.now(clock)
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
      given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges())

      val previousCalculatedAt = now.minus(1, ChronoUnit.DAYS)
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber))
        .willReturn(Optional.of(anImprisonmentStatusCalculatedAtEntity(prisonNumber = prisonNumber, calculatedAt = previousCalculatedAt)))
      given(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
        .willReturn(anImprisonmentStatusCalculatedAtEntity(prisonNumber = prisonNumber, calculatedAt = now))

      // When
      legacyDataService.calculate(prisonNumber)

      // Then
      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository, times(2)).save(saveArgumentCaptor.capture())
      // The first save takes the lock, the second save sets calculatedAt back to the previous value
      assertThat(saveArgumentCaptor.firstValue.calculatedAt).isEqualTo(now)
      assertThat(saveArgumentCaptor.secondValue.calculatedAt).isEqualTo(previousCalculatedAt)
      verify(imprisonmentStatusCalculatedAtRepository, never()).deleteById(prisonNumber)
    }
  }

  // IS-210: A prisoner whose current period of custody is concluded is released and we should not recalculate the status in this case
  @Nested
  inner class CurrentPeriodOfCustodyConcludedTests {
    @BeforeEach
    fun setUp() {
      Mockito.clearInvocations(imprisonmentStatusCalculator, legacySentencingDataMapper)
    }

    @Test
    fun `should return no calculation with its inputs and the NOMIS Imprisonment Status given the prisoners current period of custody is concluded`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val receptionDate = LocalDate.now().minusMonths(3)
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, receptionDate = receptionDate, imprisonmentStatus = "SENT03"))
      given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
        aValidPeriodOfCustody(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00")),
      )

      // When
      val actual = legacyDataService.calculate(prisonNumber)

      // Then
      assertThat(actual.calculation).isNull()
      assertThat(actual.prisonNumber).isEqualTo(prisonNumber)
      assertThat(actual.notCalculatedReason).isEqualTo(CURRENT_PERIOD_OF_CUSTODY_CONCLUDED)
      assertThat(actual.nomisImprisonmentStatus).isEqualTo("SENT03")
      assertThat(actual.receptionDate).isEqualTo(receptionDate)
      assertThat(actual.chargesWindowStart).isNull()
      assertThat(actual.sentencingData).isEqualTo(LegacySentencingData(sentences = emptyList(), unSentencedOffences = emptyList()))
      assertThat(jsonMapper.readTree(actual.rasData)).isEqualTo(jsonMapper.readTree("""{"personCharges": {"charges": []}, "sentenceTypeDetails": {}}"""))
      assertThat(actual.calculatedAt).isEqualTo(fixedTimestamp)
      verifyNoInteractions(imprisonmentStatusCalculator, legacySentencingDataMapper, applicationEventPublisher)
    }

    @Test
    fun `should return NOT_CALCULATED from calculateImprisonmentStatus given given the prisoners current period of custody is concluded`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
      given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
        aValidPeriodOfCustody(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00")),
      )

      // When
      val actual = legacyDataService.calculateImprisonmentStatus(prisonNumber)

      // Then
      assertThat(actual).isEqualTo(NOT_CALCULATED)
    }

    @Test
    fun `should not release the lock record given the prisoner has not had an imprisonment status calculated before and the prisoners current period of custody is concluded`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
      given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
        aValidPeriodOfCustody(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00")),
      )
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      // When
      legacyDataService.calculate(prisonNumber)

      // Then
      // assert that the lock was created
      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository).save(saveArgumentCaptor.capture())
      assertThat(saveArgumentCaptor.value.prisonNumber).isEqualTo(prisonNumber)
      assertThat(saveArgumentCaptor.value.calculatedAt).isEqualTo(LocalDateTime.now(clock))
      // assert that it was not subsequently deleted
      verify(imprisonmentStatusCalculatedAtRepository, never()).deleteById(prisonNumber)
    }

    @Test
    fun `should update the lock record with a new timestamp given the prisoner has had an imprisonment status calculated before and the prisoners current period of custody is now concluded`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val now = LocalDateTime.now(clock)
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber))
      given(personLocationApiClient.getLatestPeriodOfCustody(any())).willReturn(
        aValidPeriodOfCustody(concludedAt = LocalDateTime.parse("2025-01-20T09:00:00")),
      )

      val previousCalculatedAt = now.minus(1, ChronoUnit.DAYS)
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber))
        .willReturn(Optional.of(anImprisonmentStatusCalculatedAtEntity(prisonNumber = prisonNumber, calculatedAt = previousCalculatedAt)))
      given(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
        .willReturn(anImprisonmentStatusCalculatedAtEntity(prisonNumber = prisonNumber, calculatedAt = now))

      // When
      legacyDataService.calculate(prisonNumber)

      // Then
      // assert that the lock was updated
      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository).save(saveArgumentCaptor.capture())
      assertThat(saveArgumentCaptor.value.calculatedAt).isEqualTo(now)
      // assert that it was not subsequently deleted
      verify(imprisonmentStatusCalculatedAtRepository, never()).deleteById(prisonNumber)
    }
  }

  @Nested
  inner class SadPathTests {
    @Test
    fun `should not calculate Imprisonment Status given the prisoner has not had an imprisonment status calculated before and an API throws an exception`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()

      // It doesn't matter which API throws. The behaviour that we are asserting will be the same
      given(prisonerSearchApiClient.getPrisoner(any())).willThrow(
        PrisonerSearchApiException("Error retrieving prisoner by prisonNumber $prisonNumber", RuntimeException("Some nested error")),
      )

      // Prisoner has never had an Imprisonment Status calculated before
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      // When
      runCatching {
        legacyDataService.calculateImprisonmentStatus(prisonNumber)
      }

      // Then
      verify(imprisonmentStatusCalculatedAtRepository).findById(prisonNumber)

      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository).save(saveArgumentCaptor.capture())
      val saveArgument = saveArgumentCaptor.value
      assertThat(saveArgument.prisonNumber).isEqualTo(prisonNumber)
      assertThat(saveArgument.calculatedAt).isEqualTo(LocalDateTime.now(clock))

      verify(imprisonmentStatusCalculatedAtRepository).deleteById(prisonNumber)
    }

    @Test
    fun `should not calculate Imprisonment Status given the prisoner has had an imprisonment status calculated before and an API throws an exception`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val now = LocalDateTime.now(clock)

      // It doesn't matter which API throws. The behaviour that we are asserting will be the same
      given(prisonerSearchApiClient.getPrisoner(any())).willThrow(
        PrisonerSearchApiException("Error retrieving prisoner by prisonNumber $prisonNumber", RuntimeException("Some nested error")),
      )

      // Prisoner has had an Imprisonment Status calculated before. It was calculated yesterday
      val previousCalculatedAt = now.minus(1, ChronoUnit.DAYS)
      val previousImprisonmentStatusCalculatedAtEntity = anImprisonmentStatusCalculatedAtEntity(
        prisonNumber = prisonNumber,
        calculatedAt = previousCalculatedAt,
      )
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber))
        .willReturn(Optional.of(previousImprisonmentStatusCalculatedAtEntity))

      val updatedImprisonmentStatusCalculatedAtEntity = anImprisonmentStatusCalculatedAtEntity(
        prisonNumber = prisonNumber,
        calculatedAt = now,
      )
      given(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
        .willReturn(updatedImprisonmentStatusCalculatedAtEntity)

      // When
      runCatching {
        legacyDataService.calculateImprisonmentStatus(prisonNumber)
      }

      // Then
      verify(imprisonmentStatusCalculatedAtRepository).findById(prisonNumber)
      verify(imprisonmentStatusCalculatedAtRepository).getReferenceById(prisonNumber)

      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository, times(2)).save(saveArgumentCaptor.capture())
      // assert that the first save was to set the calculatedAt time to now
      val firstSaveArgument = saveArgumentCaptor.firstValue
      assertThat(firstSaveArgument.prisonNumber).isEqualTo(prisonNumber)
      assertThat(firstSaveArgument.calculatedAt).isEqualTo(now)
      // assert that the second save was to set the calculatedAt time back to the previous value
      val secondSaveArgument = saveArgumentCaptor.secondValue
      assertThat(secondSaveArgument.prisonNumber).isEqualTo(prisonNumber)
      assertThat(secondSaveArgument.calculatedAt).isEqualTo(previousCalculatedAt)

      verify(imprisonmentStatusCalculatedAtRepository, never()).deleteById(prisonNumber)
    }

    @Test
    fun `should not calculate Imprisonment Status given the prisoner has had an imprisonment status calculated within the threshold`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val now = LocalDateTime.now(clock)

      // Prisoner has had an Imprisonment Status calculated before. It was calculated recently within the threshold
      val previousCalculatedAt = now.minus(1, ChronoUnit.SECONDS)
      val previousImprisonmentStatusCalculatedAtEntity = anImprisonmentStatusCalculatedAtEntity(
        prisonNumber = prisonNumber,
        calculatedAt = previousCalculatedAt,
      )
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber))
        .willReturn(Optional.of(previousImprisonmentStatusCalculatedAtEntity))

      // When
      val actual = catchThrowableOfType(RecentImprisonmentStatusExistsException::class.java, {
        legacyDataService.calculateImprisonmentStatus(prisonNumber)
      })

      // Then
      assertThat(actual.prisonNumber).isEqualTo(prisonNumber)
      assertThat(actual.lastCalculatedAt).isEqualTo(previousCalculatedAt)

      verify(imprisonmentStatusCalculatedAtRepository).findById(prisonNumber)
      verifyNoMoreInteractions(imprisonmentStatusCalculatedAtRepository)
      verifyNoInteractions(prisonerSearchApiClient, personLocationApiClient, remandAndSentencingApiClient)
    }

    @Test
    fun `should release the lock record and rethrow given the prisoner has not had an imprisonment status calculated before and saving the imprisonment status fails`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      givenImprisonmentStatusIsCalculated(prisonNumber)
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      val exception = DataIntegrityViolationException("Some database error when writing a record")
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>())).willThrow(exception)

      // When
      val actual = catchThrowable { legacyDataService.calculate(prisonNumber) }

      // Then
      assertThat(actual).isSameAs(exception)
      verify(imprisonmentStatusCalculatedAtRepository).save(any<ImprisonmentStatusCalculatedAtEntity>())
      verify(imprisonmentStatusCalculatedAtRepository).deleteById(prisonNumber)
      verifyNoInteractions(applicationEventPublisher)
    }

    @Test
    fun `should release the lock record and rethrow given the prisoner has had an imprisonment status calculated before and saving the imprisonment status fails`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      val now = LocalDateTime.now(clock)
      givenImprisonmentStatusIsCalculated(prisonNumber)

      val previousCalculatedAt = now.minus(1, ChronoUnit.DAYS)
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber))
        .willReturn(Optional.of(anImprisonmentStatusCalculatedAtEntity(prisonNumber = prisonNumber, calculatedAt = previousCalculatedAt)))
      given(imprisonmentStatusCalculatedAtRepository.getReferenceById(prisonNumber))
        .willReturn(anImprisonmentStatusCalculatedAtEntity(prisonNumber = prisonNumber, calculatedAt = now))

      // Not a Spring exception, because any type of exception must release the lock record
      val exception = IllegalStateException("Some unexpected error")
      given(offenderImprisonmentStatusRepository.save(any<OffenderImprisonmentStatusEntity>())).willThrow(exception)

      // When
      val actual = catchThrowable { legacyDataService.calculate(prisonNumber) }

      // Then
      assertThat(actual).isSameAs(exception)
      val saveArgumentCaptor = ArgumentCaptor.forClass(ImprisonmentStatusCalculatedAtEntity::class.java)
      verify(imprisonmentStatusCalculatedAtRepository, times(2)).save(saveArgumentCaptor.capture())
      // The first save takes the lock, the second save sets calculatedAt back to the previous value
      assertThat(saveArgumentCaptor.firstValue.calculatedAt).isEqualTo(now)
      assertThat(saveArgumentCaptor.secondValue.calculatedAt).isEqualTo(previousCalculatedAt)
      verify(imprisonmentStatusCalculatedAtRepository, never()).deleteById(prisonNumber)
    }

    @Test
    fun `should release the lock record and rethrow given the feature toggle check fails`() {
      // Given
      val prisonNumber = randomValidPrisonNumber()
      givenImprisonmentStatusIsCalculated(prisonNumber)
      given(imprisonmentStatusCalculatedAtRepository.findById(prisonNumber)).willReturn(Optional.empty())

      val exception = PrisonApiException("Error retrieving agency switch", RuntimeException("Some nested error"))
      given(featureToggleService.isLegalStatusEnabledIn(any())).willThrow(exception)

      // When
      val actual = catchThrowable { legacyDataService.calculate(prisonNumber) }

      // Then
      assertThat(actual).isSameAs(exception)
      verify(imprisonmentStatusCalculatedAtRepository).deleteById(prisonNumber)
      verifyNoInteractions(offenderImprisonmentStatusRepository, applicationEventPublisher)
    }

    private fun givenImprisonmentStatusIsCalculated(prisonNumber: String) {
      given(prisonerSearchApiClient.getPrisoner(any())).willReturn(aValidPrisoner(prisonNumber = prisonNumber, prisonId = "LFI"))
      given(remandAndSentencingApiClient.getPrisonerCharges(any(), anyOrNull(), anyOrNull())).willReturn(aRasPrisonerCharges(aValidPersonCharge()))
      given(legacySentencingDataMapper.fromPrisonerCharges(any())).willReturn(LegacySentencingData())
      given(imprisonmentStatusCalculator.calculate(any())).willReturn(ImprisonmentStatusCalculation(ImprisonmentStatus.SENT03, "TH68010", CalculatedFrom.SENTENCE))
      given(featureToggleService.isLegalStatusEnabledIn(any())).willReturn(true)
    }
  }

  private fun aRasPrisonerCharges(vararg charges: PersonCharge) = PrisonerCharges(
    charges = charges.toList(),
    rawJson = """{"charges": []}""",
  )
}
