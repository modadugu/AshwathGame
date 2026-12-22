# SkillQuest + PlayControl — Security & Privacy Architecture

**Version:** 2.0 (Phase 0A, native iOS/Android with on-device storage)

Section 0 covers the MVP (on-device). Sections 1–6 below remain the design for the future remote authority and server; where they mention JWTs, PostgreSQL, RLS or device signatures, they apply only once that exists.

---

## 0. MVP Security Model (on-device)

### 0.1 Data stays on the device
- No account, no network calls, no analytics or ad SDKs. The `RemoteHttpClient` exists but has no base URL configured; a test asserts that MVP builds make no network requests.
- Data minimization is unchanged: nickname, birth year, age group, grade; preset avatars only; no photos, location, contacts, advertising IDs, chat or public profiles.
- Deleting a child profile removes its rows (keeping only anonymized ledger totals if needed for consistency); uninstalling the app deletes everything.

### 0.2 Protecting parent capabilities from the child
| Threat | Control |
|---|---|
| Child opens Parent Mode | Parent PIN (6 digits minimum), first **HMAC-peppered with a non-exportable 256-bit key in iOS Keychain / Android Keystore** and then hashed with Argon2id / PBKDF2-SHA256 (≥ 310k iterations) + per-row random salt (defeating offline GPU brute-forcing of a 6-digit space even if `skillquest.db` were extracted); 5 failed tries → 15-minute lockout, increasing; Parent Mode auto-exits after 5 minutes idle and when the app goes to background |
| Child watched the PIN | "Change PIN" in Parent Mode; optional biometric confirmation (device owner's biometrics; parents should be aware a child's face/finger may be enrolled) |
| Child edits balances or policies | No child-context use case writes wallets, policies, rewards or enforcement settings (enforced by type: those use cases require `ParentContext`) |
| Child removes enforcement | iOS `.child` authorization + `denyAppRemoval`; Android Tier B `DISALLOW_UNINSTALL_APPS`; Android Tier A can only detect and report (honestly labelled) |
| Child changes the clock | Monotonic session timing + wall-clock high-water mark + pause and warn (ARCHITECTURE §8.5); Tier B blocks clock changes |

### 0.3 Data at rest
- iOS: database in Application Support with Data Protection (`completeUntilFirstUserAuthentication`), excluded from backups. Android: app-private storage, `allowBackup=false` and data-extraction rules excluding the database, OS file-based encryption.
- Opaque iOS app tokens and Android package lists are stored only on the device.
- SQLCipher (database-level encryption) is optional; decision at the Phase 5 privacy review.

### 0.4 Honest limitations of on-device authority
- On a jailbroken or rooted device, or by decompiling the Android app, a determined user could read answer keys or modify the database. Accepted for MVP evaluation with synthetic profiles; server authority (Part B of API_SPECIFICATION) removes this.
- Without a server, there is no verifiable parental consent flow. MVP builds are for **evaluation with synthetic profiles only**. COPPA review (including the 2025 rule amendments) is required before any public release; please confirm specifics with counsel.

### 0.5 Logging
- Debug logs never include PINs, child names or app tokens. Release builds log only error codes locally.

---

# Future Remote Authority Security Design (v1, deferred)

**Version:** 1.0 (applies once the remote authority exists)  
**Compliance Target:** COPPA (US Children's Online Privacy Protection Act) & applicable US state child-privacy frameworks (e.g., CCPA/CPRA minors provisions)  
**Source of Truth:** [Product_Requirements.md](./Product_Requirements.md) (§2, §12, §16)  

---

## 1. Child-Directed Privacy by Design

SkillQuest + PlayControl targets children aged 4–13. Privacy protections are structural database and architectural constraints, not post-hoc policy text:

1. **Parent-Managed Child Accounts Only:** Children cannot self-register. Every `children` record must be created under an authenticated `families` tenant owned by a verified `PARENT`.
2. **Verifiable Parental Consent (VPC):**
   - Upon registration, `families.consent_status` starts as `PENDING`.
   - Before activating full data-collecting child workflows in commercial production (Phase 5), parents complete a documented COPPA-aligned VPC flow (e.g., payment-card micro-authorization or KBA/verified identity provider integration). In Phase 0–4 non-production environments, synthetic test accounts record explicit test consent metadata.
   - Parents can view, export, and trigger **hard deletion** of child and family data at any time.
3. **Strict Data Minimization:**
   - Store only child **nickname/display name**, **birth year** (not full date of birth), **age group**, and **grade level**.
   - **No child profile photos** (preset illustrated avatars only) — eliminates accidental upload of sensitive images.
   - **No geolocation tracking**, **no advertising IDs (IDFA/GAID)**, **no third-party ad/retargeting SDKs**, and **no behavioral profiling**.
   - **No child-to-child messaging**, **no free-text public comments**, **no public leaderboards**, and **no public child profiles**.
4. **Data Retention & Verifiable Deletion:**
   - Configurable retention windows for `game_sessions`, `device_sessions`, and inactive accounts.
   - Account deletion workflow anonymizes/purges child PII across PostgreSQL, invalidates all `auth_sessions`, revokes all `device_registrations`, and preserves only de-identified financial/compliance ledger tombstones where legally required.

---

## 2. Authorization & Role-Based Access Control (RBAC + ABAC)

Every API request passes through:
1. **Authentication Guard** (verifies JWT signature, expiry, session revocation state, or Device Ed25519 signature).
2. **Role & Permission Guard** (verifies RBAC role + granular permission codes).
3. **Tenant Ownership Guard (ABAC)** (verifies requested `familyId`/`childId`/`deviceId` belongs to the caller's `familyId`).
4. **PostgreSQL Row-Level Security (RLS):** Transaction-scoped `app.current_family_id` and `app.actor_role` settings enforce tenant isolation at the database engine layer on the remote authority server.

### 2.1 Role Permission Matrix

| Capability / Resource | `CHILD` | `PARENT` | `CONTENT_ADMIN` | `PLATFORM_ADMIN` |
|---|---|---|---|---|
| Play games, courses, missions (own) | Allow | Read-only (own family) | Sandbox preview only | Read-only |
| View own wallet & submit redemption | Allow (own) | View all family children | **Deny** | Read aggregated / support |
| Modify token balances directly | **Deny** | **Deny** (except bonus gaming time via audited flow) | **Deny** | Audited `ADMIN_ADJUSTMENT` only |
| Approve / reject / revoke redemptions | **Deny** | Allow (own family) | **Deny** | **Deny** |
| Configure PlayControl policies & Emergency Lock | **Deny** | Allow (own family) | **Deny** | **Deny** |
| Register / revoke family devices | **Deny** | Allow (own family) | **Deny** | Emergency disable only |
| Access child PII / family member details | Own minimal profile | Own family only | **STRICTLY DENIED** (PRD §12) | Scoped & audited |
| Create / edit / publish / rollback CMS content | **Deny** | **Deny** | Allow (within token caps) | Allow |
| Configure global token rewards & mastery rules | **Deny** | **Deny** | Within authorized caps | Allow |
| View global audit logs & system health | **Deny** | Own family audit subset | Own CMS actions only | Allow |

### 2.2 Content Administrator PII Isolation (PRD §12)
- `CONTENT_ADMIN` endpoints operate strictly on catalog/content tables (`games`, `game_versions`, `courses`, `lessons`, `missions`, `content_packages`, `assets`) and anonymized aggregate analytics views (minimum cohort $k$-anonymity threshold $\ge 10$ families).
- `CONTENT_ADMIN` tokens are rejected (`403 Forbidden`) by all `/families`, `/children`, `/wallet`, `/redemptions`, `/parent-controls`, and `/devices` routes, reinforced by PostgreSQL RLS.

---

## 3. Authentication, Credential & Session Security

1. **Password Hashing:** Argon2id (`memoryCost: 65536`, `timeCost: 3`, `parallelism: 1`) with unique per-user salts. Never bcrypt-truncated or unsalted hashes.
2. **JWT Signing:** Asymmetric EdDSA (Ed25519) or RS256 keys stored in KMS/environment secrets with `kid` header support for seamless key rotation.
3. **Refresh Token Rotation & Theft Detection:** Refresh tokens are cryptographically random (256-bit), stored hashed (SHA-256) in `auth_sessions`, and rotated on every `/auth/refresh`. Presenting a previously rotated refresh token immediately revokes the entire session family and alerts the parent.
4. **Shared-Device Parent/Child Boundary:** When a parent hands a tablet to a child via `POST /auth/child-sessions`, the parent JWT is cleared from browser storage and replaced with a strictly scoped `CHILD` cookie. Returning to Parent Dashboard requires `POST /auth/parent-unlock` with Parent PIN (Argon2id hashed, 5-attempt lockout) or Parent password.
5. **Admin MFA:** Mandatory TOTP MFA for `PLATFORM_ADMIN` and `CONTENT_ADMIN` accounts in staging/production.

---

## 4. Token Economy & Game Anti-Tamper Controls

| Threat | Defense |
|---|---|
| Client submits fabricated `tokensAwarded: 9999` | Backend ignores/rejects client-submitted reward fields (`forbidNonWhitelisted: true`); looks up reward exclusively from server-stored `game_versions` / `platform_configurations`. |
| Duplicate completion replay attack (double-spend/double-earn) | Every session has a single-use `game_session_id` (`UNIQUE` in `game_results`) + mandatory `Idempotency-Key` (`UNIQUE` in `token_transactions`). Second submission returns original result with zero extra tokens. |
| Race condition on concurrent redemptions causing negative balance | PostgreSQL `SELECT ... FOR UPDATE` locks the child's `wallets` row inside an ACID transaction + database-level `CHECK (current_balance >= 0)` constraint. |
| Overlapping redemptions bypassing daily/weekly limits | Same per-child transactional lock aggregates `daily_usage_records` + all in-flight (`PENDING_APPROVAL`, `APPROVED`, `DISPATCHING`, `ACTIVE`) minutes before permitting reservation. |
| Answer key inspection in browser DevTools | `game_questions.correct_answer_json` is stripped by server serializer during `POST /games/:id/start`; scoring occurs server-side on `complete`. |

---

## 5. Device Authentication & Command Integrity

1. **Secure Device Pairing:** Parent initiates pairing in the Parent Dashboard → backend issues a 10-minute, single-use, high-entropy pairing code bound to `(familyId, childId)`. Native agent generates an **Ed25519 keypair inside OS secure hardware** (Apple Secure Enclave/Keychain, Android Keystore, Windows DPAPI/TPM CNG) and registers its public key.
2. **Signed Device Requests (Anti-Replay):** Every device API call includes `X-Device-Id`, `X-Device-Timestamp` (UTC epoch ms), `X-Device-Nonce` (UUIDv4), and `X-Device-Signature` (`Ed25519(method + path + timestamp + nonce + sha256(body))`). Backend rejects timestamps skewed > ±60s and caches nonces in Redis for 120s.
3. **Signed Offline Policies & Leases:** Backend signs every `device_policies` bundle and `redemption_sessions` lease with the server's Ed25519 policy-signing private key. Native agents verify the signature locally before unlocking any app, preventing local MITM or unsigned file tampering.
4. **Key Rotation & Revocation:** Parents can revoke any lost/compromised device immediately; device keys support seamless overlapping rotation (`key_version`).

---

## 6. Encryption, Secrets & Logging Hygiene

- **In Transit:** TLS 1.3 enforced across all web, API, CDN, and device channels; HSTS enabled (`max-age=63072000; includeSubDomains`).
- **At Rest:** PostgreSQL volume encryption (AES-256) + S3 SSE-KMS + application-level envelope encryption for sensitive secrets (e.g., MFA secrets, device opaque metadata if needed).
- **Secrets Management:** Zero secrets in source code or `.git` history. `.env.example` documents required variables; production injects secrets via KMS/Vault/Secret Manager.
- **Structured Log Redaction:** Centralized Pino/NestJS logger redacts `authorization`, `cookie`, `password`, `pin`, `refreshToken`, `email`, `displayName`, `deviceFingerprint`, `publicKeyPem`, and opaque device tokens before log emission. IP addresses in `audit_logs` are stored as keyed SHA-256 hashes (`ip_hash`), not raw PII.
- **Security Headers & Web Hardening:** Helmet/CSP headers, strict CORS allowlist, CSRF double-submit / SameSite cookie protections, and automated dependency vulnerability scanning (`npm audit`) in CI.
