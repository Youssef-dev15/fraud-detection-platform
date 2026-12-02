# SafeLedger (Intelligent Financial Fraud Detection Platform)

A distributed web application for managing and monitoring financial transactions, with a machine-learning model that scores every transaction for fraud risk and a human review workflow for ambiguous cases.

> **Project status: work in progress** (last updated 2026-12-02).
> The data model, API contract, architecture and the **machine-learning part, including its scoring service, are complete and tested**. The Spring Boot backend is under construction: the domain model and the **scoring client** (Spring Boot → FastAPI, with timeouts and failure handling) are done and tested. **Authentication is the next step, so the backend is not secured yet.** The Angular frontend and the Docker setup are still to be built. See [Progress](#progress) for the exact state.

This is a **portfolio / learning project**. It uses fictional accounts and a synthetic dataset. It is not a production banking system (see [Limitations](#limitations)).

---

## Table of contents

1. [Progress](#progress)
2. [Architecture](#architecture)
3. [Tech stack](#tech-stack)
4. [How a transaction is decided](#how-a-transaction-is-decided)
5. [Machine-learning component](#machine-learning-component)
6. [Design decisions](#design-decisions)
7. [Data model](#data-model)
8. [API](#api)
9. [Repository structure](#repository-structure)
10. [Getting started](#getting-started)
11. [Testing](#testing)
12. [Limitations](#limitations)
13. [Roadmap](#roadmap)

---

## Progress

Status legend: ✅ done · 🚧 in progress · ⏳ planned. Percentages are rough estimates by effort.

| Level | Milestone | Status | Progress |
|---|---|---|---|
| M0 | Scoping, C4 architecture, database schema, API contract | ✅ Done | `██████████` 100 % |
| M1 | ML: data exploration, training, evaluation, model selection, robustness checks, model export | ✅ Done | `██████████` 100 % |
| M2 | ML scoring service (FastAPI) with automated tests | ✅ Done | `██████████` 100 % |
| M3 | Backend core (Spring Boot): domain model, scoring client, JWT auth, transactions, decision engine | 🚧 In progress | `███░░░░░░░` 30 % |
| M4 | Review workflow, notifications, repeated-block convocations, statistics, email verification | ⏳ Planned | `░░░░░░░░░░` 0 % |
| M5 | Frontend (Angular): login, transactions, analyst queue | ⏳ Planned | `░░░░░░░░░░` 0 % |
| M6 | Docker Compose, end-to-end tests, demo video | ⏳ Planned | `░░░░░░░░░░` 0 % |

**Feature checklist**

| Feature | Status |
|---|---|
| Fraud-scoring model (Random Forest) trained, evaluated and exported | ✅ |
| Model robustness check against training/serving skew | ✅ |
| Unit tests for feature engineering and the model | ✅ |
| Scoring REST API (`/predict`, `/health`) protected by an API key | ✅ |
| JPA domain model: 6 entities, UUID identifiers, `BigDecimal` money | ✅ |
| Global JSON error handling | ✅ |
| Scoring client in Spring Boot (1 s connect / 3 s read timeouts, API key, graceful failure) with tests | ✅ |
| JWT authentication and role-based access (client / analyst / admin) | ⏳ Next |
| Transaction creation, scoring and automatic decision | ⏳ |
| Manual review queue for analysts | ⏳ |
| In-app notifications (polling) | ⏳ |
| Convocation rules for repeated blocked transactions | ⏳ |
| Per-user statistics for analysts and admins | ⏳ |
| Email verification and convocation emails (Mailpit in development) | ⏳ |
| One-command startup with Docker Compose | ⏳ |

---

## Architecture

The system is a **polyglot, service-oriented architecture**: each component uses the technology best suited to its job.

```text
[ Web client (Angular) ]
          │  HTTPS / REST (JSON) + JWT
          ▼
[ Business backend (Spring Boot, modular monolith) ] ── JDBC ──> [ PostgreSQL ]
          │                         │
          │ REST (JSON)             │ SMTP (async)
          │ 1 s connect / 3 s read  │
          ▼                         ▼
[ Scoring service (FastAPI) ]   [ SMTP server (Mailpit in dev) ]
          │
          ▼
   [ ML model (joblib) ]
```

- **Angular** only talks to Spring Boot. The scoring service is never exposed to the client.
- **Spring Boot** is the single entry point: authentication, business rules, persistence, decisions.
- **FastAPI** is a stateless scoring service. It loads the model once at startup and does not access the database. Spring Boot authenticates to it with an `X-API-Key` header.
- The model is **trained offline** (`train.py`) and exported as a single scikit-learn `Pipeline`, so training and serving apply identical transformations.

C4 diagrams (context and containers) are in [`docs/`](docs/): `c4-1-context.png` and `c4-2-containers.png` (PlantUML sources included).

---

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | Angular |
| Backend | Java, Spring Boot 4, Spring Data JPA (Hibernate), Lombok, Maven; Spring Security (JWT) planned next |
| Database | PostgreSQL |
| Scoring service | Python, FastAPI, Pydantic, Uvicorn |
| Machine learning | scikit-learn, pandas, NumPy, joblib |
| Testing | pytest (ML service); JUnit 5 and Spring's `MockRestServiceServer` (backend) |
| Dev tooling | Docker Compose, Mailpit (test SMTP), PlantUML (C4 and ER diagrams) |

---

## How a transaction is decided

Every transaction receives a **risk score between 0 and 1**. Two configurable thresholds turn it into a decision:

| Risk score | Status | What happens |
|---|---|---|
| < 0.40 | `APPROVED` | Executed automatically |
| 0.40 – 0.75 | `PENDING_REVIEW` | An analyst decides; balances are untouched until approval |
| > 0.75 | `BLOCKED` | Blocked automatically |

An analyst's decision produces `APPROVED_BY_ANALYST` or `REJECTED_BY_ANALYST`, and is stored with the analyst's identity, timestamp and comment (audit trail).

**If the scoring service is unavailable** (timeout, error, service down), the transaction is neither approved nor blocked blindly: it goes to `PENDING_REVIEW` with `scoringStatus = UNAVAILABLE`, and can be re-scored later by a scheduled job. The scoring client already turns every failure into a single `ScoringUnavailableException`, which the decision engine will translate into this status.

**Repeated blocks trigger a convocation.** If a client accumulates too many blocked or rejected transactions inside a sliding window, a convocation to a branch is created and their account moves to `UNDER_REVIEW` (new transactions then go straight to manual review):

| Window | Blocked / rejected transactions |
|---|---|
| 7 days | 3 |
| 30 days | 5 |
| 60 days | 7 |
| 180 days | 12 |
| 365 days | 20 |

Rules are configuration-driven, so thresholds can change without code changes.

---

## Machine-learning component

### Dataset

[PaySim](https://www.kaggle.com/datasets/ealaxi/paysim1): a **synthetic** mobile-money transaction log (6,362,620 rows, 8,213 frauds = **0.129 %**). The CSV is not versioned (about 470 MB); see [Getting started](#getting-started).

Findings from the exploration (`explore.py`):

- Fraud only occurs in `TRANSFER` (0.77 % of transfers) and `CASH_OUT` (0.18 %); the other types contain none.
- Fraudulent amounts are much larger (mean ≈ 1.47 M vs ≈ 178 k; median ≈ 441 k vs ≈ 75 k).
- A transaction that empties the origin account is about **125× more likely** to be fraud (0.53 % vs 0.0042 %), yet 99.5 % of emptying transactions are legitimate: no single rule is enough, which is why a model is used.
- `isFlaggedFraud` (output of an older rule system) is excluded to avoid leakage, as are account identifiers and `step`.

### Training protocol

1. Stratified 80/20 train/test split **before** any resampling, so the test set keeps the real 0.129 % fraud rate (1,272,524 rows, 1,643 frauds).
2. Undersampling of the **training set only**: all 6,570 frauds + 10 legitimate transactions per fraud (72,270 rows).
3. A scikit-learn `Pipeline`: feature engineering, one-hot encoding of the transaction type, then the model.
4. Two models compared: logistic regression (baseline) and Random Forest (200 trees, `max_depth=12`, `min_samples_leaf=5`).
5. Evaluation with precision, recall, F1 and **AUC-PR** (accuracy is meaningless at 0.129 % fraud: predicting "never fraud" scores 99.87 %).

### Model selection

| Model | AUC-PR | AUC-ROC |
|---|---|---|
| Logistic regression | 0.6904 | 0.9931 |
| **Random Forest** | **0.9986** | 0.9993 |

AUC-ROC makes both models look almost equal; AUC-PR, which ignores the millions of easy legitimate transactions, shows the real gap. The Random Forest dominates the baseline at every threshold: fraud is a *combination* of conditions (type, large amount, emptied account) that a linear model cannot express.

### Training/serving skew (found and fixed)

The first model used the post-transaction balances (`newbalanceOrig`, `newbalanceDest`). In PaySim these are sometimes inconsistent for frauds, which the model exploited. In this application the backend **computes** those balances, so they are always consistent and that signal would never appear.

Simulating production conditions showed the effect: recall at threshold 0.90 fell from 0.994 to 0.491. A second check showed that zeroing the destination balance for non-transfer types, as the application does, produced about 50,000 false alerts at threshold 0.40.

**Final model (v2)** therefore:

- uses only inputs the application can supply faithfully: `type`, `amount`, `oldbalanceOrg`, `oldbalanceDest`;
- derives `isAccountEmptied`, `amountToBalanceRatio`, `destWasEmpty` from them;
- applies the business rule "no internal destination account outside `TRANSFER`" **inside the Pipeline**, so training, evaluation and serving always behave identically.

### Final results (v2, held-out test set, real fraud rate)

AUC-PR **0.9976**

| Threshold | Precision | Recall | False positives | Missed frauds |
|---|---|---|---|---|
| 0.20 | 0.917 | 0.998 | 148 | 4 |
| **0.40** | 0.981 | 0.998 | 31 | 4 |
| 0.50 | 0.995 | 0.998 | 9 | 4 |
| **0.75** | 0.999 | 0.998 | 1 | 4 |
| 0.90 | 0.999 | 0.998 | 1 | 4 |

The 0.40 / 0.75 thresholds were chosen from this table and verified under production-like conditions.

### Scoring service API (FastAPI)

```http
POST /predict
X-API-Key: <ML_API_KEY>
{ "type": "TRANSFER", "amount": 9500.0, "oldbalanceOrg": 9500.0, "oldbalanceDest": 0.0 }

200 → { "score": 0.97, "modelVersion": "1.0.0" }
401 → missing or wrong API key
422 → invalid input      503 → model not loaded
```

`GET /health` returns `{ "status": "ok", "model_loaded": true, "modelVersion": "1.0.0" }`. The API key is read from the environment variable `ML_API_KEY` and is never stored in the code or in version control. Interactive documentation is served at `/docs`.

---

## Design decisions

| Decision | Reasoning |
|---|---|
| **Modular monolith, not microservices** | One developer, bounded scope; microservices would add network and deployment complexity without benefit. The ML service is already a natural separate boundary. |
| **No API gateway** | Spring Boot is the only service exposed. A gateway would be added if the backend were split. |
| **Synchronous scoring call, not a callback** | Scoring takes milliseconds, timeouts are trivial to handle, and the scoring service stays stateless and unaware of the backend. A message queue would only make sense for slow or high-volume scoring. |
| **Service-to-service authentication with an API key** | A shared secret read from an environment variable keeps the scoring service from being called directly. It does not encrypt traffic, so in production both services would sit on a private network or use HTTPS. |
| **Polling for notifications, no WebSocket** | Simple, works with JWT unchanged; SSE is the noted upgrade path. |
| **Unavailable scoring → manual review** | Auto-approving lets an attacker exploit outages; auto-blocking penalises every customer during an outage. |
| **Risk score hidden from clients** | Exposing it would let a fraudster probe for the threshold. Only analysts and admins see it. |
| **Model and rules in one Pipeline** | Guarantees identical behaviour in training and serving. |
| **Pessimistic locking, taken after scoring** | Account balances are locked only for the short balance update. The scoring call (up to 3 s) happens before the lock, so a slow scoring service never blocks an account. The balance is re-checked once the lock is held. |
| **`BigDecimal` with 3 decimals for money** | The Tunisian dinar has 3 decimals (1 TND = 1000 millimes). Binary floating point is not used for money, so comparisons and sums are exact. |
| **UUID identifiers, one account per client** | UUIDs are not guessable or enumerable. A single account per client keeps the demo model simple. |
| **Contract-first API design** | OpenAPI definitions in `docs/` before implementation. |

---

## Data model

The JPA entities in `backend/` are the current source of truth: Hibernate creates the tables at startup. The initial design is kept in [`docs/schema.sql`](docs/schema.sql) with the diagram [`docs/db-erd.png`](docs/db-erd.png). **These two files still show the first design** (numeric ids, 2-decimal money, a `version` column, several accounts per user) and are being updated.

| Table | Purpose |
|---|---|
| `users` | Clients, analysts, admins (BCrypt password hashes, roles, status) |
| `accounts` | One fictional account per client, with its balance (`NUMERIC(15,3)`) and status |
| `transactions` | Amount, type, balance snapshot, risk score, model version, features snapshot (JSONB), status |
| `transaction_reviews` | Analyst decisions (one final decision per transaction) |
| `convocations` | Branch convocations (one active per client, enforced in the service layer) |
| `notifications` | In-app notifications |
| `email_verifications` | Verification tokens (single use, expiring): planned with authentication |

Each transaction stores the score, the model version and the exact features sent, for audit and future retraining. Hibernate cannot create the partial unique index of the initial design, so the "one active convocation per client" rule is checked in the service.

---

## API

- Backend (Spring Boot, consumed by Angular): [`docs/api-backend.yaml`](docs/api-backend.yaml), OpenAPI 3
- Scoring service (FastAPI, internal only): [`docs/api-ml-service.yaml`](docs/api-ml-service.yaml), OpenAPI 3

The backend contract is the design reference; once implemented, the live Swagger UI is generated from the code. The contract files are being aligned with the current design (UUID identifiers, one account per client exposed as `GET /api/accounts/me`, the 4-field prediction request).

---

## Repository structure

```text
fraud-detection-platform/
├── frontend/                 # Angular (planned)
├── backend/                  # Spring Boot (in progress)
│   └── src/main/java/org/example/backend/
│       ├── auth/             # JWT, login, registration (next)
│       ├── user/             # users and roles
│       ├── account/          # one account per client
│       ├── transaction/      # creation, decision engine, history
│       ├── scoring/          # REST client to the FastAPI service
│       ├── review/           # analyst decisions
│       ├── convocation/      # repeated-block rules
│       ├── notification/     # in-app notifications and emails
│       ├── statistics/       # per-user statistics
│       └── common/           # exceptions, configuration
├── ml-service/
│   ├── app/
│   │   ├── features.py       # shared feature engineering (used by training AND serving)
│   │   ├── schemas.py        # Pydantic request/response models
│   │   ├── predictor.py      # loads the model once, exposes predict()
│   │   └── main.py           # FastAPI routes
│   ├── data/raw/             # PaySim CSV (not versioned)
│   ├── models/               # model.joblib, model_metadata.json
│   ├── tests/                # pytest
│   ├── explore.py            # data exploration
│   ├── train.py              # training, evaluation, export
│   └── requirements.txt
├── docs/                     # C4, ER diagram, SQL schema, OpenAPI contracts
├── docker-compose.yml        # planned
└── README.md
```

Each backend feature package follows the same layout: `controller`, `dto`, `enums`, `model`, `repository`, `service` (only the parts a feature needs).

---

## Getting started

The ML component and the backend scoring client are runnable today. The rest of the backend, the frontend and Docker Compose will be documented as they are completed.

### Scoring service

**Prerequisites:** Python 3.11+.

```bash
cd ml-service
python -m venv venv
source venv/bin/activate          # Windows PowerShell: venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

**1. Get the dataset.** Download PaySim from [Kaggle](https://www.kaggle.com/datasets/ealaxi/paysim1) and place `PS_20174392719_1491204439457_log.csv` in `ml-service/data/raw/`. It is git-ignored.

**2. Train and export the model.**

```bash
python train.py
```

This evaluates the models and writes `models/model.joblib` and `models/model_metadata.json`.

**3. Run the scoring service.** Choose an API key and set it as an environment variable before starting (the backend must use the same value):

```bash
export ML_API_KEY="a-long-random-value"     # Windows PowerShell: $env:ML_API_KEY="..."
uvicorn app.main:app --reload --port 8000
```

Generate a random key with `python -c "import secrets; print(secrets.token_urlsafe(32))"`. Open <http://localhost:8000/docs> for the interactive documentation.

> Use the same scikit-learn and pandas versions for training and serving. A `.joblib` file must be loaded with the version that created it; versions are pinned in `requirements.txt`.

### Backend (in progress)

**Prerequisites:** Java 17+ and a running PostgreSQL server with an empty database named `fraud_detection`. The Maven wrapper is included.

1. Set the environment variables referenced in `backend/src/main/resources/application.properties`: the database credentials and `ML_API_KEY` (same value as the scoring service).
2. Start the scoring service as described above.
3. Run the backend (port 8081). Hibernate creates the tables at startup.

```bash
cd backend
./mvnw spring-boot:run            # Windows: mvnw.cmd spring-boot:run
```

---

## Testing

```bash
# Scoring service
cd ml-service
python -m pytest -v

# Backend
cd backend
./mvnw test
```

| Test area | What it verifies |
|---|---|
| Feature engineering | Emptied-account flag, zero-balance safety, destination rule outside `TRANSFER`, input not mutated |
| Model | Score in [0, 1], deterministic output, no effect of the destination balance outside `TRANSFER` |
| Scoring API | Health, valid prediction, input validation (422), API-key enforcement |
| Backend scoring client | Successful call, server error and network failure both mapped to `ScoringUnavailableException` (HTTP calls simulated with `MockRestServiceServer`) |

Further backend and end-to-end tests are planned (decision thresholds and their boundary cases, convocation windows, authentication and access control, concurrent balance updates).

---

## Limitations

- **Synthetic data.** PaySim frauds follow regular patterns, so the near-perfect metrics do **not** reflect what real banking data would give.
- **Scores are not calibrated probabilities.** Undersampling inflates them; they are relative risk scores and the thresholds were chosen empirically.
- **The review band is almost empty on PaySim.** Scores are very separated: in the test set, 0.40–0.75 contains about 30 legitimate transactions and no fraud. On real, messier data that band would matter far more.
- **4 frauds are missed** (scores below 0.20) in the test set.
- **Not a banking product.** All accounts are fictional; there is no real KYC, no real banking integration, and the project makes no regulatory-compliance claim. Real-world use would require identity verification, anti-money-laundering controls and a security audit.
- **One account per client.** This keeps the demo simple, but nothing prevents a fraudster from registering several users with different email addresses.
- **Schema generated by Hibernate** (`ddl-auto=update`) instead of versioned migrations. Acceptable for a demo; a real system would use a migration tool such as Flyway.
- **The API key protects the scoring service but does not encrypt traffic.** Production would need a private network or HTTPS between the two services.
- **Token storage** in `localStorage` (planned) is exposed to XSS; an HttpOnly cookie would be safer.

---

## Roadmap

1. Spring Security: JWT authentication, role-based access, registration with email verification (M3).
2. Transactions: creation, decision engine, locked balance updates, history (M3).
3. Review workflow, notifications, convocations, statistics (M4).
4. Angular frontend (M5).
5. Docker Compose, end-to-end tests, demo video (M6).

**Possible improvements:** gradient boosting and SHAP explanations, retraining from analyst decisions (feedback loop), drift monitoring, SSE for real-time alerts, a message queue for high-volume scoring, refresh tokens.

---

## Author

Youssef ben othmen · [LinkedIn](https://www.linkedin.com/in/youssef-ben-othmen-463b99331) · [GitHub](https://github.com/Youssef-dev15)
