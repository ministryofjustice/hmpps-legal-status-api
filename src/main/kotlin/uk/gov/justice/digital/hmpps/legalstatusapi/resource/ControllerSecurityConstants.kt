package uk.gov.justice.digital.hmpps.legalstatusapi.resource

// Role Constants
const val SYNC_RO = "ROLE_LEGAL_STATUS__SYNC__RO"
const val SYNC_RW = "ROLE_LEGAL_STATUS__SYNC__RW"
const val IS_RO = "ROLE_LEGAL_STATUS__IMPRISONMENT_STATUS__RO"

// Authority Checks
const val HAS_SYNC_RO = """hasAnyAuthority("$SYNC_RO", "$SYNC_RW")"""
const val HAS_SYNC_RW = """hasAnyAuthority("$SYNC_RW")"""
const val HAS_IS_RO = """hasAnyAuthority("$IS_RO", "$SYNC_RO", "$SYNC_RW")"""
