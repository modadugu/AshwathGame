# SkillQuest + PlayControl

Multi-age children's educational adventure & token-backed parental-control platform (Ages 4–13).

## Architecture Overview (v2.1 — Native iOS + Android with On-Device Authority)
- **`shared/`** — Kotlin Multiplatform (KMP) shared domain core (`commonMain`), SQLDelight on-device SQLite schema & migrations (`skillquest.db`, WAL mode, `PRAGMA foreign_keys = ON`, `CHECK` constraints), hardware-peppered PBKDF2-HMAC-SHA256 Parent PIN engine, transactional append-only Token Ledger, configuration-driven Content Pack Validator, and Touchlab SKIE Swift bridging.
- **`androidApp/`** — Native Android application (Kotlin + Jetpack Compose, minSdk 28, targetSdk 35) with age-adaptive themes (`Explorer 4–6`, `Adventurer 7–9`, `Champion 10–13`), PIN-protected Parent Mode, and two-tier PlayControl architecture (`Tier A Standard` & `Tier B Dedicated Child Device`).
- **`iosApp/`** — Native iOS / iPadOS application skeleton (Swift + SwiftUI, iOS 16.0+) structured for `FamilyControls`, `ManagedSettings`, and `DeviceActivity` extensions.
- **`content/`** — Configuration-driven JSON content packs (`packs/starter-v1/pack.json`), JSON Schemas (`schemas/content-pack.schema.json`), and shared design tokens (`design-tokens/tokens.json`).
- **`tools/content-validator/`** — CLI / Gradle validator enforcing content schema, template compatibility, reward caps, and answer-key integrity.

## Specification & Architecture Suite
- [Product_Requirements.md](./Product_Requirements.md) — Master PRD
- [ARCHITECTURE.md](./ARCHITECTURE.md) — System architecture & ADRs (`ADR-001` through `ADR-009`)
- [DATABASE_SCHEMA.md](./DATABASE_SCHEMA.md) — Normalized SQLDelight / SQLite schema & ledger invariants
- [API_SPECIFICATION.md](./API_SPECIFICATION.md) — In-process KMP `Authority` contract (Part A) & future REST contract (Part B)
- [SECURITY.md](./SECURITY.md) — On-device child privacy & security model + future server controls
- [DEVICE_INTEGRATION.md](./DEVICE_INTEGRATION.md) — iOS & Android OS enforcement feasibility & honest Platform Compatibility Matrix
- [TEST_PLAN.md](./TEST_PLAN.md) — Automated JVM/SQLite, UI, and physical-hardware (`HW-01…HW-10`) test suites
- [IMPLEMENTATION_PLAN.md](./IMPLEMENTATION_PLAN.md) — Phased roadmap & review gates
- [REQUIREMENTS_TRACEABILITY_MATRIX.md](./REQUIREMENTS_TRACEABILITY_MATRIX.md) — End-to-end PRD traceability
- [CHANGELOG.md](./CHANGELOG.md) — Release & milestone log

## Running Builds & Automated Tests

```powershell
# Run KMP shared core automated test suite (against real SQLite)
.\gradlew.bat :shared:jvmTest

# Validate all bundled JSON content packs
.\gradlew.bat :tools:content-validator:run --args="content"

# Build Android debug APK
.\gradlew.bat :androidApp:assembleDebug
```
