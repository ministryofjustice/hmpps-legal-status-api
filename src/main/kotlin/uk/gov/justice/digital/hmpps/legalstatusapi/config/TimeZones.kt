package uk.gov.justice.digital.hmpps.legalstatusapi.config

import java.time.ZoneId

/**
 * The zone of the local date-times in the API (for example `createdAt` and `updatedAt`).
 * NOMIS records UK local time. hmpps-remand-and-sentencing-api uses the same zone.
 */
val EUROPE_LONDON: ZoneId = ZoneId.of("Europe/London")
