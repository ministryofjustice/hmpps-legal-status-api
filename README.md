# HMPPS Legal Status API

[![Ministry of Justice Repository Compliance Badge](https://github-community.service.justice.gov.uk/repository-standards/api/hmpps-legal-status-api/badge?style=flat)](https://github-community.service.justice.gov.uk/repository-standards/hmpps-legal-status-api)
[![Docker Repository on ghcr](https://img.shields.io/badge/ghcr.io-repository-2496ED.svg?logo=docker)](https://ghcr.io/ministryofjustice/hmpps-legal-status-api)
[![API docs](https://img.shields.io/badge/API_docs_-view-85EA2D.svg?logo=swagger)](https://legal-status-api-dev.hmpps.service.justice.gov.uk/swagger-ui/index.html)

## About

This service is responsible for calculating and being the single source of truth for legal status data relating to a prisoner's reason for being in prison.

This replaces the existing NOMIS calculation of data including Imprisonment Status with a new source of truth in DPS, and reduces the dependency on NOMIS.  
The service uses relevant inputs from other DPS service to generate a prisoner's legal status. This can be surfaced across DPS, equipping staff with the information that they need to drive a range of operational decisions.

### Team

This application is in development by the Version 1 `Move and Improve team - Squad 4`. They can be contacted on MOJ Slack channel `#public_move-and-improve`.

### Health

The application has a health endpoint found at `/health` which indicates if the app is running and is healthy.

### Ping

The application has a ping endpoint found at `/ping` which indicates that the app is responding to requests.

## Development and maintenance

### Running the application locally

#### Preparation

Obtain API client credentials

- populate those value from kubernetes secrets `hmpps-legal-status-api`.

  ```shell
  kubectl -n hmpps-legal-status-dev get secret hmpps-legal-status-api-client-creds -o json | jq '.data | map_values(@base64d)' 
  ```

- fill in the API client credentials in these files: `*_CLIENT_ID` and `*_CLIENT_SECRET`
    - `.env` for running outside docker
    - `.env.docker` for running in docker

---

#### Running with Docker Compose

The easiest way to run the app is to use docker compose to create the service and all dependencies.

1. Prepare `.env.docker` (from `.env.docker.sample`)

    ```shell
    cp .env.docker.sample .env.docker
    ```

    - fill in the API client credentials in `.env.docker`
      see above to obtain these
    - in case of `$` in value, escape them (with `$$`)
2. Then run

   ```shell
   docker compose --profile api up
   ```

   will run the application (from latest image) and PostgreSQL within a local docker instance.
3. Check if application is up and running
    - See `http://localhost:8081/health` to check the app is running.
    - See `http://localhost:8081/swagger-ui/index.html?configUrl=/v3/api-docs` to explore the OpenAPI spec document.
    - See `http://localhost:8081/info` to check the app info

It connects HMPPS Auth and other upstream APIs in `dev` environment. Thus, a set of valid dev API clients are required to run the application.

#### Running the application in IntelliJ

1. Prepare `.env` (from `.env.local.sample`)

    ```shell
    cp .env.local.sample .env
    ```

    - fill in the API client credentials in `.env`:
      see above to obtain these
2. Run this

    ```shell
   docker compose up -d 
    ```

    - will start dependencies only without the API application
    - `-d` for detached run
3. Run `bootRun` with  `.env` file prepared above
    - either IntelliJ
        - in the run configuration for `bootRun`
            - tick `enable EnvFile`
            - tick `Substitute Environment Variables`
            - tick `Enable experimental integrations`
            - add a new item to the run configuration list and point it to your `.env` file
        - run `bootRun`
    - or Gradle wrapper

      ```shell
      export $(grep -v '^#' .env | xargs)
      ./gradlew bootRun
      ```

---

#### Database

The service uses PostgreSQL. Locally, a Postgres 18 container is provided by `docker-compose.yml`
(`legal-status-db`, port 5432, user/password/db `legal_status`, local only).
In Cloud Platform, an RDS instance is provisioned per namespace and its connection details are injected
from the `rds-postgresql-instance-output` secret. Schema changes are managed by Flyway
(`src/main/resources/migration/common`).

#### Running tests

To run the test suite (unit and integration):

```bash
./gradlew clean check
```

#### Integration test dependencies

The integration tests spin up the following docker containers, therefore a docker runtime is required on local
development environments in order to run the tests.

- postgres - A real postgres instance is used rather than h2 in order to properly test various constraints etc. (h2 is more forgiving that postgres in this respect)

### Configuring the project

#### JDK

To develop and build the application locally you will need JDK 25 installed and configured.

#### Ktlint formatting

Ktlint is used to format the source code and a task runs in the GitHub Actions build to check the formatting.

You should run the following commands to make sure that the source code is formatted locally before it breaks the GHA build.

##### Apply ktlint formatting rules to Intellij

`./gradlew ktlintApplyToIdea`

Or to apply to all Intellij projects:

`./gradlew ktlintApplyToIdeaGlobally`

##### Run ktlint formatter on git commit

`./gradlew addKtlintFormatGitPreCommitHook`

### Timestamps

All timestamps throughout the service are non-zoned, Europe/London local values (UK local time, which is GMT in winter 
and BST in summer; colloquially "BST").

Database columns use timestamp without time zone, holding Europe/London wall-clock time. Application code uses 
`java.time.LocalDateTime` for these fields.

This service's REST API uses `java.time.LocalDateTime` for all `date-time` fields in all request and response objects
and the value is always a non-zoned Europe/London value.

`date-time` fields in response bodies from other service API calls that carry a zone or offset are explicitly converted 
to Europe/London before being stored.

The runtime as provided by the `Dockerfile` is explicitly and intentionally set to run with TZ=Europe/London.

In short: the database is read and written as UK local time, consistently, with conversion happening only at the inbound 
boundary where external data carries an offset.

### Asynchronous messaging

The service consumes events from other services, and emits events for other services to consume if they wish.

### Messages consumed

The service consumes HMPPS Domain Events from other services, through a subscription to it's domain events queue (managed
by the namespace definitions in Cloud Platform). The domain event types that it consumes are:

| Event type | Source system | Reason |
|-------------------|-----------------------|---------------------------------------------------------------------------------------------------------------------------------|
| sentence.inserted | Remand And Sentencing | Emitted by RaS when prisoner charge data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| sentence.deleted | Remand And Sentencing | Emitted by RaS when prisoner charge data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| sentence.updated | Remand And Sentencing | Emitted by RaS when prisoner charge data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| charge.inserted | Remand And Sentencing | Emitted by RaS when prisoner charge data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| charge.deleted | Remand And Sentencing | Emitted by RaS when prisoner charge data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| charge.updated | Remand And Sentencing | Emitted by RaS when prisoner charge data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| court-case.updated | Remand And Sentencing | Emitted by RaS when prisoner court case data has changed, used to trigger the recalculation of Imprisonment Status for the prisoner |
| prison-offender-events.prisoner.imprisonment-status-changed | prison-offender-events (NOMIS) | Emitted when NOMIS changes the imprisonment status of a booking. The service logs the NOMIS status for comparison |

### Messages emitted

The service publishes HMPPS Domain Events to the HMPPS domain events SNS topic (topic ID `domainevents`). It uses
`EventPublisher` to publish them. It emits the following event types:

| Event type | When | Reason |
|-----------------------------|------------------------------------------------------------------|----------------------------------------------------------------------------------------|
| imprisonment-status.created | The Sync service creates one record (`POST /sync/imprisonment-status`), or this service calculates and saves an Imprisonment Status after a Remand And Sentencing event | Tells other services that a new Imprisonment Status record exists |

Rules for `imprisonment-status.created`:

- The service publishes the event only after the database transaction commits. If the transaction rolls back, there
  is no event.
- The migration endpoint (`POST /sync/migration/{prisonNumber}`) does not publish events.
- The service does not publish an event if the calculation or the save fails, or if it does not save a record (for
  example, when the `LEGAL_STATUS` feature toggle is off for the prison).
- `additionalInformation.source` is `NOMIS` (from the Sync service) or `DPS` (this service calculated it). The Sync
  service ignores events with source `NOMIS`. This stops it writing the record back to NOMIS.
- `detailUrl` points to `GET /imprisonment-status/{imprisonmentStatusId}`. The base of the URL comes from
  `SERVICE_BASE_URL`.
- If the publish fails, the service logs the error and sends it to Sentry. It does not send the event again. The
  record is already saved, so the HTTP response stays `201`, and the calculation does not fail.

Example message:

```json
{
  "eventType": "imprisonment-status.created",
  "version": 1,
  "description": "An imprisonment status record has been created",
  "detailUrl": "https://legal-status-api-dev.hmpps.service.justice.gov.uk/imprisonment-status/3f6c2b1e-8f0a-4c55-9a43-1b2c3d4e5f60",
  "occurredAt": "2026-12-11T11:14:04.123Z",
  "personReference": { "identifiers": [ { "type": "NOMS", "value": "A1234BC" } ] },
  "additionalInformation": {
    "imprisonmentStatusId": "3f6c2b1e-8f0a-4c55-9a43-1b2c3d4e5f60",
    "source": "NOMIS"
  }
}
```

You can see the events in the dev environment at https://offender-events-ui-dev.prison.service.justice.gov.uk/messages.

### Environment variables

The following environment variables are required in order for the app to start:

#### General

| Name           | Description                                |
|----------------|--------------------------------------------|
| SERVER_PORT    | The port that the application will run on  |
| HMPPS_AUTH_URL | The URL for OAuth 2.0 authorisation server |
| SERVICE_BASE_URL | The public URL of this service. The service uses it to make the `detailUrl` in the domain events that it emits |

#### Database

| Name      | Description                       |
|-----------|-----------------------------------|
| DB_SERVER | The host of the DB server         |
| DB_NAME   | The name of the database instance |
| DB_USER   | The application's DB username     |
| DB_PASS   | The DB user's password            |

#### Application Insights

| Name                                   | Description                              |
|----------------------------------------|------------------------------------------|
| APPINSIGHTS_INSTRUMENTATIONKEY         | The instrumentation key for App Insights |
| APPLICATIONINSIGHTS_CONNECTION_STRING  | The connection string for App Insights   |
| APPLICATIONINSIGHTS_CONFIGURATION_FILE | A configuration file for App Insights    |

#### APIs

| Name                                    | Description                                                                     |
|-----------------------------------------|---------------------------------------------------------------------------------|
| PRISONER_SEARCH_API_URL                 | The URL of the Prisoner Search API                                              |
| PRISONER_SEARCH_API_CLIENT_ID           | hmpps-auth oauth2 client-id for connecting to the Prisoner Search API           |
| PRISONER_SEARCH_API_CLIENT_SECRET       | hmpps-auth oauth2 client-secret for connecting to the Prisoner Search API       |
| PRISON_API_URL                 | The URL of the Prison API                                              |
| PRISON_API_CLIENT_ID           | hmpps-auth oauth2 client-id for connecting to the Prison API           |
| PRISON_API_CLIENT_SECRET       | hmpps-auth oauth2 client-secret for connecting to the Prison API       |
| MANAGE_OFFENCES_API_URL                 | The URL of the Manage Offences API                                              |
| MANAGE_OFFENCES_API_CLIENT_ID           | hmpps-auth oauth2 client-id for connecting to the Manage Offences API           |
| MANAGE_OFFENCES_API_CLIENT_SECRET       | hmpps-auth oauth2 client-secret for connecting to the Manage Offences API       |
| REMAND_AND_SENTENCING_API_URL           | The URL of the Remand and Sentencing API                                        |
| REMAND_AND_SENTENCING_API_CLIENT_ID     | hmpps-auth oauth2 client-id for connecting to the Remand and Sentencing API     |
| REMAND_AND_SENTENCING_API_CLIENT_SECRET | hmpps-auth oauth2 client-secret for connecting to the Remand and Sentencing API |
| PERSON_LOCATION_API_URL                 | The URL of the Person Location API                                              |
| PERSON_LOCATION_API_CLIENT_ID           | hmpps-auth oauth2 client-id for connecting to the Person Location API           |
| PERSON_LOCATION_API_CLIENT_SECRET       | hmpps-auth oauth2 client-secret for connecting to the Person Location API       |
| SLACK_WEBHOOK_URL                       | The URL of the slack webhook to post notifications                              |
