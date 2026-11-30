package uk.gov.justice.digital.hmpps.legalstatusapi.resource

// Must match the pattern of the PrisonNumber schema in src/main/resources/static/openapi/legal-status-api.yml
const val PRISON_NUMBER_PATTERN = "^[A-Z]\\d{4}[A-Z]{2}$"
