-- Amend the OFFENDER_IMPRISONMENT_STATUS table
-- ADR-0007: timestamps are stored as non-zoned Europe/London (UK local) values.
-- CREATED_AT and UPDATED_AT now store a local date and time with no time zone.
-- Existing values (we expect none) are converted to UK local time.

ALTER TABLE OFFENDER_IMPRISONMENT_STATUS
    ALTER COLUMN CREATED_AT TYPE TIMESTAMP WITHOUT TIME ZONE
        USING CREATED_AT AT TIME ZONE 'Europe/London',
    ALTER COLUMN UPDATED_AT TYPE TIMESTAMP WITHOUT TIME ZONE
        USING UPDATED_AT AT TIME ZONE 'Europe/London';
