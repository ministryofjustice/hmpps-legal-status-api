--- Alter the prison_id column in OFFENDER_IMPRISONMENT_STATUS to support longer prison IDs such as the ghost prison ID

ALTER TABLE OFFENDER_IMPRISONMENT_STATUS
    ALTER COLUMN PRISON_ID TYPE VARCHAR(6);
