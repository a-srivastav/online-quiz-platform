# Online Quiz Management System

A server-rendered quiz platform for creating quizzes, taking timed multiple-choice tests, and reviewing results. The application uses Java 21, Spring Boot 3.3.5, Maven, Thymeleaf, Spring JDBC, and MySQL.

## Features

- Session-based login and logout with BCrypt password hashing and three roles: administrator, creator, and participant.
- Successful login rotates the HTTP session ID while retaining the authenticated user session.
- Creators can create quizzes, manage questions, publish quizzes, and review participant scores.
- Participants can browse published quizzes, start timed attempts, submit answers, view results, and review attempt history.
- After submission, participants can review each question, their selected answer, the correct answer, correctness, and marks awarded. Participants can review only their own attempts; creators can review attempts for their quizzes, and administrators follow the existing result access rules.
- Existing questions become read-only for editing and deletion as soon as a quiz has any attempt. This preserves answer-review accuracy without a schema change; creators may still add new questions.
- Administrators can view account summaries, quizzes, and attempt reports. Password hashes are not selected for or passed to the admin dashboard.
- Parameterized JDBC queries and generated database keys for newly inserted users, quizzes, and attempts.
- Validation for registration, quiz, and question inputs; safe page responses for common errors.
- CSRF protection for state-changing HTTP requests. Authentication remains session-based and role checks remain in the application; Spring Security form login, HTTP Basic, and its logout handler are disabled.
- Quiz start is a POST operation. Creator quiz ownership and participant attempt ownership are checked before protected operations.
- Quiz answer and result writes run in a transaction. Timer scheduling and cancellation happen only after the associated transaction commits.

## Architecture

`Thymeleaf page → Controller → Service → DAO → JdbcTemplate → MySQL`

- `controller`: HTTP routes, form handling, and role-aware pages.
- `service`: authentication, quiz workflow, validation, and scoring.
- `dao`: parameterized SQL, generated-key retrieval, and row mapping.
- `model`: user, quiz, question, attempt, and safe user-summary objects.
- `thread`: timed attempt expiration scheduling.
- `config`: password encoding and web security/CSRF configuration.
- `util`: session role checks.
- `exception`: domain exceptions and safe HTTP error responses.

## Database setup

Install and start MySQL 8 or later. Execute `database/schema.sql` and then `database/seed.sql` in MySQL Workbench or with the MySQL client. The schema script creates the `quiz_platform` database and required tables. The seed script creates demo users and a sample quiz; do not rerun it against a database where you do not want its seed data applied.

Configure these environment variables for the application:

- `QUIZ_DB_URL`, such as `jdbc:mysql://localhost:3306/quiz_platform?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`
- `QUIZ_DB_USER`
- `QUIZ_DB_PASSWORD`

PowerShell, for the current terminal session (replace the sample values locally):

```powershell
$env:QUIZ_DB_URL = "jdbc:mysql://localhost:3306/quiz_platform?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:QUIZ_DB_USER = "root"
$env:QUIZ_DB_PASSWORD = "your_mysql_password"
```

Keep real credentials out of source control. No fallback database credentials are configured in the application.

## Run and test

With JDK 21, Maven 3.9+, MySQL running, and the three database variables set in the current terminal:

```powershell
mvn clean test
mvn spring-boot:run
```

If Maven needs a user-home override for its local repository, set it for the current PowerShell process before running Maven:

```powershell
$env:JAVA_TOOL_OPTIONS = '-Duser.home=C:\Users\Anant'
mvn clean test
```

Open <http://localhost:8080>. The automated suite runs with `mvn clean test`; it includes unit and MVC/security regression tests and does not replace a live MySQL/browser smoke test. Manual verification steps are listed below.

## Demo accounts

The seed script creates local classroom demo accounts. Ask the project owner for their shared demo password; do not use these accounts outside local development.

| Role | Email |
|---|---|
| Admin | `admin@quizplatform.local` |
| Creator | `creator@quizplatform.local` |
| Participant | `participant@quizplatform.local` |

These are local classroom demo credentials. Use private credentials for any non-demo deployment.

## Automated test coverage

The current automated suite executes **60 tests** with `mvn clean test`:

| Category | Tests | What they verify |
|---|---:|---|
| Unit tests | 19 | User roles, scoring, authentication validation, successful and rejected quiz submission, submitted-answer review state/marks, timer expiry/cancellation, and post-commit/rollback timer callbacks. |
| MVC/controller tests | 35 | CSRF, session rotation, registration and quiz/question validation, role and ownership restrictions including answer-review access, question locks after attempts, missing resources, invalid identifiers, and safe HTTP error responses. |
| DAO tests | 6 | Generated-key handling for user, quiz, and attempt inserts, the safe user-summary SQL projection, attempt/quiz scoped answer-review query, and attempt existence lookup. |
| Integration tests | 0 | No automated test currently runs against a database. |

The MVC tests use MockMvc with mocked application services/DAOs, except registration validation, which uses the real `AuthService` with a mocked `UserDao`. DAO tests mock `JdbcTemplate` and `KeyHolder`. Unit tests use mocks where they cross service boundaries. Timer tests use a controlled scheduler and test transaction manager so they do not wait for a quiz timeout. The suite does not currently measure code coverage or verify SQL against MySQL. Review tests verify that correct answers are returned only for submitted attempts, unanswered questions display as unanswered, role-based access is enforced before service retrieval, and active quiz HTML contains no correctness metadata.

Run the full suite with `mvn clean test`. The count above reflects the latest successful full-suite run and should be updated when tests are added or removed.

## Manual runtime verification

Manual MySQL/browser runtime verification is separate from, and is not included in, the 60 automated tests. Live checks have exercised demo-role dashboards, quiz and question creation, publication, attempt submission and scoring, answer review, history/report views, and server-side expiration against a configured MySQL instance. Automated MySQL integration tests are not present; the DAO tests mock `JdbcTemplate` and do not connect to MySQL.

Manual application checks require a configured MySQL instance and browser:

1. Sign in with each demo role and confirm the appropriate dashboard loads.
2. As a creator, create a quiz, add/edit/delete questions before attempts, and publish it. After any attempt exists, verify existing questions show as locked and direct edit/delete requests are rejected; adding a new question remains available.
3. As a participant, start a quiz, submit a mix of correct, incorrect, and unanswered responses, open the result, and select **Review answers**. Confirm the selected/correct answers, correctness state, and marks are shown only after submission. Confirm that visiting a quiz start URL with GET does not create an attempt.
4. Try role-restricted pages and another creator's quiz/question/attempt URLs; access should be denied or the resource should appear unavailable.
5. Leave an attempt open until its time expires and confirm it reaches the expired state.

## Common setup issues

- `mvn` is not recognized: install Maven and add its `bin` folder to `PATH`.
- Database connection fails: start MySQL and verify the host/port, database name, username, and password in the environment variables.
- Unknown database/table: execute `schema.sql` before starting the application.
- Port 8080 is occupied: stop the process using it or set another `server.port` locally.
- Java version mismatch: select JDK 21 and check `java -version`.

## Viva topics

Explain the MVC/DAO request flow, parameterized SQL, BCrypt, session-based role checks, CSRF tokens, generated keys, transaction boundaries, post-commit timer behavior, and how answer choices are scored and stored.
