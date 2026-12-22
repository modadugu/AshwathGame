# SKILLQUEST + PLAYCONTROL
## Master Product Requirements Document (PRD) and Technical Build Specification

**Project:** SkillQuest – Kids Learning, Games & Rewards Platform  
**Integrated module:** PlayControl – Parental Controls and Gaming Time Management  
**Document Version:** 1.0  
**Status:** Initial Product Build Specification  
**Development Environment:** Google Antigravity  
**Target Market:** Families with children aged 4–13  
**Initial Delivery:** Responsive Web Application / PWA  
**Future Platforms:** iOS, iPadOS, Android and Windows

---

# 1. PRODUCT VISION

Build a multi-age children's learning and entertainment platform that motivates children to learn through gamification and rewards.

Children earn tokens by completing educational games, learning activities, self-paced courses, assessments and weekly missions.

Earned tokens can be exchanged for time on parent-approved entertainment applications such as:

- Minecraft
- Roblox
- YouTube
- Other parent-approved applications

Entertainment applications must be restricted by default. Children should only receive access when they have earned sufficient tokens and the applicable parental-control policies authorize the session.

The product must provide two integrated experiences:

**SkillQuest**
- Educational games.
- Self-paced courses.
- Adaptive skill progression.
- Missions and achievements.
- Token earning.
- Rewards marketplace.

**PlayControl**
- Application restrictions.
- Parent-defined gaming policies.
- Token-based redemption.
- Time-limited application access.
- Automatic relocking.
- Usage monitoring.
- Parent overrides.

## 1.1 Core product philosophy

Learn → Complete → Earn → Level Up → Unlock → Play.

The application must feel like an adventure game to children and a measurable learning and parental-control platform to parents.

## 1.2 Primary objectives

1. Encourage consistent learning through engaging game mechanics.
2. Support multiple age groups with appropriate learning experiences.
3. Track actual skill mastery rather than simply time spent.
4. Create a secure token economy.
5. Enforce parent-defined gaming restrictions.
6. Allow weekly content updates without requiring app-store releases.
7. Support multiple children under one family account.
8. Support multiple devices under one family account.
9. Establish a foundation for a future commercial subscription product.

---

# 2. USER ROLES

The system must support four primary roles.

## 2.1 Parent / Guardian

The parent owns the family account and controls all child permissions.

Capabilities:
- Register and authenticate.
- Create and manage multiple child profiles.
- Configure age groups.
- Assign learning activities.
- View learning progress.
- Configure token rewards.
- Manage approved entertainment applications.
- Configure gaming schedules.
- Configure daily and weekly limits.
- Approve or reject redemption requests.
- Lock or unlock applications.
- View device status.
- View gaming history.
- Revoke active gaming sessions.
- Manage subscriptions and family settings.

## 2.2 Child

Children have a restricted experience.

Capabilities:
- View their dashboard.
- Play educational games.
- Complete courses.
- Complete missions.
- View skill progression.
- Earn tokens.
- View token wallet.
- Browse approved rewards.
- Request gaming time.
- View achievements.
- Customize their avatar.

Restrictions:
- Cannot modify token balances.
- Cannot change parental policies.
- Cannot approve their own requests when approval is required.
- Cannot add entertainment applications.
- Cannot disable parental controls.
- Cannot change account ownership or security settings.

## 2.3 Content Administrator

Capabilities:
- Create games.
- Create courses.
- Create missions.
- Create assessments.
- Manage age groups.
- Configure difficulty.
- Configure rewards within authorized limits.
- Publish content.
- Schedule releases.
- Roll back content versions.
- View content analytics.

## 2.4 Platform Administrator

Capabilities:
- Manage families and accounts.
- Manage platform configuration.
- Manage application catalog.
- Manage device integrations.
- Monitor system health.
- Review audit logs.
- Manage subscriptions.
- Manage content administrators.

---

# 3. AGE GROUPS AND LEARNING EXPERIENCES

The platform must support three initial age segments.

## Explorer: Ages 4–6

Learning areas:
- Alphabet.
- Counting.
- Shapes.
- Colors.
- Basic mathematics.
- Memory.
- Basic vocabulary.

UX requirements:
- Large interactive buttons.
- Visual instructions.
- Optional audio instructions.
- Minimal text.
- Simple navigation.
- Short learning sessions.
- Friendly characters and animations.

## Adventurer: Ages 7–9

Learning areas:
- Addition and subtraction.
- Multiplication and division.
- Reading comprehension.
- Spelling.
- Science.
- Logic.
- Problem solving.

UX requirements:
- Interactive challenges.
- Skill trees.
- Adventure maps.
- Daily missions.
- Achievements.
- Progress indicators.

## Champion: Ages 10–13

Learning areas:
- Advanced mathematics.
- Fractions.
- Science.
- Coding.
- Financial literacy.
- Critical thinking.
- Advanced vocabulary.

UX requirements:
- More sophisticated challenges.
- Less childish interface.
- Personal achievement tracking.
- Advanced progression.
- Independent learning paths.

Age group, grade level and individual subject proficiency must be stored separately.

The platform must allow a child to have different proficiency levels across different subjects.

---

# 4. CHILD APPLICATION – UX REQUIREMENTS

Create a colorful, polished, game-oriented interface.

The design should resemble a premium educational adventure game, not a traditional school management portal.

## 4.1 Main navigation

The child application must have five primary navigation sections:

1. Home
2. Explore Worlds
3. My Progress
4. Rewards Store
5. My Profile

## 4.2 Home dashboard

Display:

- Child avatar.
- Child name.
- Current game level.
- Available token balance.
- Daily missions.
- Recommended learning activities.
- Weekly challenge.
- Recent achievements.
- Next unlockable skill.
- Rewards shortcut.

The dashboard must be responsive across desktop, tablet and mobile.

## 4.3 Adventure worlds

Create four initial educational worlds.

### Math Kingdom
Games:
- Number Quest.
- Addition Challenge.
- Multiplication Challenge.
- Fraction Ninja.

### Word Explorer
Games:
- Alphabet Adventure.
- Word Builder.
- Spelling Challenge.
- Reading Comprehension.

### Science Galaxy
Games:
- Science Explorer.
- Planet Discovery.
- Human Body Challenge.
- Nature Quiz.

### Logic Universe
Games:
- Memory Match.
- Pattern Master.
- Brain Teasers.
- Code Breaker.

Each game must support:
- Age group.
- Difficulty.
- Subject.
- Skill mapping.
- Game instructions.
- Question configuration.
- Scoring.
- Completion status.
- Reward configuration.
- Game version.

Initial MVP should contain at least 10–12 functional games.

Games should use reusable game templates instead of implementing every game as an independent application.

---

# 5. LEARNING AND SKILL PROGRESSION ENGINE

Build a centralized Skill Progression Engine.

This engine must operate independently of the individual games.

## 5.1 Hierarchy

Subject → World → Skill → Level → Challenge → Assessment → Mastery.

Example:

Mathematics
- Addition.
- Subtraction.
- Multiplication.
- Division.
- Fractions.
- Word Problems.

Each skill contains multiple levels.

## 5.2 Progress tracking

Track:
- Total attempts.
- Correct answers.
- Incorrect answers.
- Accuracy.
- Completion time.
- Number of retries.
- Assessment scores.
- Retention assessments.
- Mastery status.

## 5.3 Mastery rules

Implement configurable mastery thresholds.

Initial suggested scoring:

- Accuracy: 50%.
- Independent completion: 20%.
- Retention assessment: 20%.
- Consistency: 10%.

Initial mastery requirement:
- Minimum 80% assessment score.
- Successful completion of at least two challenge types.
- Successful revision assessment.

All scoring thresholds must be configurable by an authorized administrator.

## 5.4 Separate game progression and academic progression

Game Level:
- Represents overall game-world progress.

Skill Level:
- Represents actual learning mastery.

Do not treat these as interchangeable.

A child must not gain academic mastery simply by spending time playing games.

## 5.5 Adaptive difficulty

For the initial release:
- Provide configurable difficulty levels.
- Recommend challenges based on previous performance.
- Identify weak skills.
- Offer revision activities.
- Prevent advancement when mastery requirements are unmet.

Advanced AI-generated personalization is a future enhancement.

---

# 6. SELF-PACED LEARNING COURSES

Build a course management module.

Initial courses:
1. Mathematics Fundamentals.
2. Reading Comprehension.
3. Introduction to Science.
4. Logical Thinking.
5. Introduction to Coding.

Each course must contain:

- Course title.
- Description.
- Age group.
- Learning objectives.
- Course image.
- Lessons.
- Video or interactive content.
- Practice exercises.
- Assessments.
- Completion criteria.
- Token rewards.
- Certificate or achievement.

## Course completion rules

A course must not be marked complete simply because the child opened or watched the content.

Completion should require:
- Required lessons completed.
- Practice activities completed.
- Assessment passed.
- Minimum configurable score achieved.

The backend must verify course completion before awarding tokens.

---

# 7. TOKEN ECONOMY

Build a centralized server-authoritative Token Engine.

Tokens are the primary reward currency.

## 7.1 Initial earning configuration

Suggested default values:

| Activity | Tokens |
|---|---:|
| Complete learning mission | 10 |
| Complete course lesson | 10 |
| Pass course assessment | 20 |
| Complete homework | 15 |
| Master a skill | 30 |
| Complete weekly mission | 40 |
| Complete revision challenge | 10 |

All token values must be configurable through the admin dashboard.

## 7.2 Token wallet

Every child must have an independent wallet.

Wallet fields:
- Child ID.
- Current balance.
- Total earned.
- Total redeemed.
- Total pending.
- Last transaction timestamp.

## 7.3 Ledger

Do not implement the wallet as a simple mutable balance field.

Implement a transaction ledger.

Transaction fields:
- Transaction ID.
- Child ID.
- Transaction type.
- Source activity.
- Amount.
- Timestamp.
- Status.
- Idempotency key.
- Related redemption ID.

Transaction types:
- EARN.
- RESERVE.
- REDEEM.
- REFUND.
- ADMIN_ADJUSTMENT.
- EXPIRE, if an expiration policy is introduced.

All token changes must be transactional.

Duplicate game completion requests must not create duplicate rewards.

Clients must never be permitted to submit arbitrary token amounts.

## 7.4 Initial redemption pricing

Suggested default configuration:

| Entertainment time | Token cost |
|---|---:|
| 15 minutes | 20 |
| 30 minutes | 35 |
| 60 minutes | 65 |

Parents must be able to configure individual prices per application.

---

# 8. PLAYCONTROL – PARENTAL CONTROL ENGINE

This is a core product module.

The application must support strict lock-by-default behavior.

Entertainment applications must remain restricted unless an authorized gaming session exists.

## 8.1 Application catalog

Initially support configuration for:

- Minecraft.
- Roblox.
- YouTube.
- Other parent-defined applications.

Store:
- Application name.
- Platform.
- Application identifier / package identifier / bundle identifier.
- Supported device types.
- Website domains where applicable.
- Default restriction status.
- Parent-configured token prices.
- Allowed durations.
- Application integration status.

Application identifiers must be verified for each operating system and supported app edition.

Do not assume that the same identifier applies across Windows, Android and Apple devices.

## 8.2 Parent control settings

Parents must configure:

- Lock by default.
- Approved applications.
- Restricted applications.
- Token cost per application.
- Minimum and maximum gaming duration.
- Maximum daily gaming time.
- Maximum weekly gaming time.
- Allowed gaming schedules.
- Weekday restrictions.
- Weekend restrictions.
- Parent approval requirement.
- Emergency lock.
- Session revocation.
- Device selection.

## 8.3 Default policy

New child profiles should have entertainment restrictions enabled by default.

No entertainment application should be automatically granted access simply because the child registered.

The initial configuration must require the parent to authorize the supported device integration.

## 8.4 Token redemption flow

1. Child opens Rewards Store.
2. Child selects an approved application.
3. Child selects a duration.
4. Application displays token cost.
5. Backend validates token balance.
6. Backend checks parent policies.
7. Backend checks daily and weekly allowances.
8. If approval is required, create a pending request.
9. Parent approves or rejects the request.
10. Backend creates a time-limited authorization.
11. Authorized device receives the session instruction.
12. Device applies the temporary unlock.
13. Device reports session status.
14. Session ends at expiration.
15. Device restores application restrictions.
16. Backend finalizes token redemption.
17. Child receives a completion notification.

## 8.5 Transaction reliability

Implement:
- Atomic token reservation.
- Idempotent redemption requests.
- Unique session IDs.
- Session expiration.
- Session revocation.
- Refund on failed device authorization.
- Audit history.

Do not permanently deduct tokens if the device fails to enforce the authorized unlock.

Do not permit overlapping sessions to bypass daily limits.

## 8.6 Emergency lock

Parents must have a global emergency-lock action.

It must:
- Revoke active gaming authorizations.
- Issue device restriction commands.
- Mark sessions as revoked.
- Prevent new unlocks until authorized.
- Record the action in the audit log.

Device restrictions must remain active during temporary network outages.

---

# 9. MULTI-DEVICE CONTROL ARCHITECTURE

Target platforms:
- iOS.
- iPadOS.
- Android.
- Windows.

A browser-based web application cannot directly lock other installed applications.

Implement native device integrations as separate components.

## 9.1 Shared device-control architecture

Create a common Device Control API.

Each native platform must implement a platform-specific adapter.

Common operations:

- Register device.
- Authenticate device.
- Retrieve policies.
- Retrieve approved applications.
- Apply restrictions.
- Authorize gaming session.
- Revoke session.
- Track active session.
- Report enforcement status.
- Report device connectivity.

Common adapter interface:

DeviceControlAdapter:
- registerDevice()
- getDeviceStatus()
- syncPolicies()
- applyRestrictions()
- authorizeSession()
- revokeSession()
- getActiveSession()
- reportUsage()
- emergencyLock()

## 9.2 Apple integration

Use:
- FamilyControls.
- ManagedSettings.
- DeviceActivity.

Requirements:
- Parent-authorized family controls.
- Application selection.
- Application shielding.
- Time-limited authorization.
- Device Activity monitoring.
- Automatic restriction restoration.
- Parent emergency override.

Investigate and obtain Apple's Family Controls distribution entitlement before production distribution.

Use native Swift implementation for Apple-specific device functionality.

Do not assume the web PWA can perform these operations.

## 9.3 Android integration

Investigate supported Android parental-control approaches.

Requirements:
- Native Android companion application.
- Parent-authorized device setup.
- Application restriction support.
- Session monitoring.
- Session expiration.
- Policy synchronization.
- Offline restriction behavior.

Evaluate differences between:
- Ordinary consumer-installed applications.
- Managed Android devices.
- Dedicated child profiles.
- Device-owner or enterprise-managed configurations.

Do not rely on unrestricted Accessibility API usage or undocumented operating-system behavior.

Confirm Google Play policy eligibility before selecting the production implementation.

Use Kotlin for the native Android component.

## 9.4 Windows integration

Investigate a Windows companion agent.

Requirements:
- Parent-configured child account.
- Device registration.
- Application identification.
- Supported application restrictions.
- Time-limited gaming sessions.
- Local session expiration.
- Automatic restriction restoration.
- Tamper resistance.
- Offline policy enforcement.
- Secure cloud communication.

Do not implement process termination as the only restriction mechanism.

Investigate Windows account controls, supported parental-control interfaces and managed-device policies.

Use C#/.NET for the Windows companion component.

## 9.5 Browser-based entertainment

Where relevant, support parent-configured website restrictions.

Examples:
- Roblox web access.
- YouTube web access.
- Other entertainment domains.

Browser restrictions must be evaluated separately from native application restrictions.

Do not claim that blocking one application automatically blocks its website, alternative launcher or other editions.

## 9.6 Device integration feasibility requirement

Before implementing platform enforcement, perform a feasibility investigation for each operating system.

Document:
- Required permissions.
- API availability.
- Distribution restrictions.
- App-store approval requirements.
- Device setup requirements.
- Bypass scenarios.
- Offline behavior.
- Supported operating-system versions.

Create a platform compatibility matrix.

A platform must not be marked SUPPORTED until its actual restriction and automatic relocking behavior have been tested on a real device.

If an integration is not available, display NOT SUPPORTED or NOT CONNECTED.

Never represent a simulated lock as actual device enforcement.

---

# 10. WEEKLY CONTENT MANAGEMENT SYSTEM

Build an internal Content Management System.

The purpose is to publish new learning experiences without publishing a new frontend application release.

## 10.1 Content types

- Games.
- Game versions.
- Levels.
- Questions.
- Question banks.
- Courses.
- Lessons.
- Assessments.
- Missions.
- Weekly challenges.
- Seasonal events.
- Reward configurations.
- Game assets.

## 10.2 Publishing requirements

The CMS must support:
- Draft.
- Review.
- Approved.
- Scheduled.
- Published.
- Archived.
- Rollback.

Every content package must have:
- Unique ID.
- Version.
- Release date.
- Age group.
- Subject.
- Difficulty.
- Content dependencies.
- Asset references.
- Status.

## 10.3 Weekly content releases

The platform must support:
- Scheduled weekly releases.
- Immediate releases.
- Targeted releases by age group.
- Targeted releases by subject.
- Feature flags.
- Version compatibility.
- CDN distribution.
- Background asset downloads.
- Content rollback.

## 10.4 Configuration-driven games

Games must be reusable and configuration-driven wherever practical.

Example configuration:

{
  "gameId": "math-multiplication-001",
  "version": 1,
  "ageGroup": "7-9",
  "subject": "mathematics",
  "skill": "multiplication",
  "difficulty": "intermediate",
  "durationMinutes": 10,
  "rewardTokens": 10,
  "questionCount": 10,
  "minimumAccuracy": 80
}

The backend must validate all game configurations before publishing.

Reward amounts and mastery rules must always be verified server-side.

---

# 11. PARENT DASHBOARD

Build a responsive parent dashboard.

## 11.1 Overview

Display:
- Number of children.
- Weekly learning time.
- Completed activities.
- Courses completed.
- Skills mastered.
- Tokens earned.
- Tokens redeemed.
- Pending gaming requests.
- Active gaming sessions.
- Connected devices.
- Device enforcement status.

## 11.2 Child management

Allow parents to:
- Create child profiles.
- Set birth year or age group.
- Set grade level.
- Configure learning goals.
- Configure allowed subjects.
- View individual progress.
- Manage rewards.
- Manage devices.

## 11.3 Gaming management

Display:
- Installed or configured applications.
- Application restriction status.
- Active gaming sessions.
- Daily usage.
- Weekly usage.
- Token cost.
- Parent approvals.
- Session history.

## 11.4 Parent approval workflow

Parents can:
- Approve.
- Reject.
- Revoke.
- Adjust allowed duration within policy.
- Grant bonus time.
- Apply emergency lock.

Every action must be audited.

---

# 12. ADMIN DASHBOARD

Build an internal administrative dashboard.

Modules:

1. Overview.
2. Family management.
3. Child profiles.
4. Games.
5. Game versions.
6. Courses.
7. Lessons.
8. Question banks.
9. Missions.
10. Token configuration.
11. Application catalog.
12. Device integration status.
13. Content publishing.
14. Analytics.
15. Audit logs.
16. Platform configuration.

Content administrators must not have unrestricted access to child personal information.

Use role-based permissions.

---

# 13. TECHNICAL ARCHITECTURE

Build the first release using a modular monolith.

Do not introduce unnecessary microservices.

## 13.1 Recommended technology stack

Frontend:
- Next.js.
- React.
- TypeScript.
- Tailwind CSS.
- Responsive design.
- PWA support.

Game framework:
- Phaser.js.
- Reusable game templates.
- Configuration-driven game logic.

Backend:
- NestJS.
- TypeScript.
- REST APIs.
- Background job processing.

Database:
- PostgreSQL.

ORM:
- Prisma.

Cache:
- Redis.

Storage:
- S3-compatible object storage.

CDN:
- Cloudflare or equivalent.

Authentication:
- Parent-managed authentication.
- Child profile sessions.
- Secure device authentication.
- Role-based authorization.

Native integrations:
- Swift for Apple.
- Kotlin for Android.
- C#/.NET for Windows.

## 13.2 Backend domain modules

Create the following modules:

- AuthModule.
- FamilyModule.
- ParentModule.
- ChildModule.
- GameModule.
- LearningModule.
- SkillProgressionModule.
- CourseModule.
- TokenModule.
- WalletModule.
- RewardModule.
- RedemptionModule.
- ParentControlModule.
- DeviceModule.
- ContentModule.
- MissionModule.
- NotificationModule.
- AnalyticsModule.
- AdminModule.
- AuditModule.

Modules must have clearly defined responsibilities and interfaces.

---

# 14. DATABASE REQUIREMENTS

Create normalized PostgreSQL tables.

Core tables:

## Identity
- users
- families
- parents
- children
- family_memberships
- child_profiles

## Learning
- subjects
- skills
- skill_levels
- child_skill_progress
- assessments
- assessment_attempts

## Games
- games
- game_versions
- game_sessions
- game_results
- game_questions

## Courses
- courses
- lessons
- course_enrollments
- lesson_progress
- course_assessments
- course_completions

## Rewards
- wallets
- token_transactions
- rewards
- redemption_requests
- redemption_sessions

## Parental Controls
- parental_policies
- approved_applications
- restricted_applications
- gaming_schedules
- daily_usage_records
- device_registrations
- device_policies
- device_commands
- device_sessions

## Content
- content_packages
- content_releases
- missions
- achievements
- assets

## Administration
- administrators
- roles
- permissions
- audit_logs
- feature_flags

Requirements:
- Use UUID primary keys.
- Include created_at and updated_at.
- Add appropriate indexes.
- Enforce foreign-key relationships.
- Apply database transactions for token operations.
- Store timestamps in UTC.
- Use explicit family and child ownership boundaries.
- Enforce tenant isolation at the API and database-access layers.

Create database migrations and seed data.

---

# 15. API REQUIREMENTS

Implement versioned REST APIs.

Base path:

/api/v1

## Authentication
- POST /auth/register
- POST /auth/login
- POST /auth/logout
- POST /auth/refresh

## Family and children
- GET /families/me
- POST /children
- GET /children
- GET /children/:id
- PATCH /children/:id

## Games
- GET /games
- GET /games/:id
- POST /games/:id/start
- POST /games/:id/complete
- GET /children/:id/game-history

## Learning
- GET /subjects
- GET /children/:id/skills
- GET /children/:id/progress
- GET /children/:id/recommendations

## Courses
- GET /courses
- GET /courses/:id
- POST /courses/:id/enroll
- POST /lessons/:id/complete
- POST /courses/:id/assessments/submit

## Tokens
- GET /wallet
- GET /wallet/transactions
- GET /rewards
- POST /redemptions
- GET /redemptions
- POST /redemptions/:id/approve
- POST /redemptions/:id/reject
- POST /redemptions/:id/cancel

## Parental controls
- GET /parent-controls/policies
- POST /parent-controls/policies
- PATCH /parent-controls/policies/:id
- POST /parent-controls/emergency-lock
- GET /parent-controls/usage

## Devices
- POST /devices/register
- GET /devices
- GET /devices/:id/status
- POST /devices/:id/sync
- POST /devices/:id/sessions/authorize
- POST /devices/:id/sessions/revoke
- POST /devices/:id/heartbeat

## Content administration
- POST /admin/games
- PATCH /admin/games/:id
- POST /admin/courses
- POST /admin/missions
- POST /admin/content/publish
- POST /admin/content/rollback

All APIs must enforce authorization and validate input.

Never trust child-submitted reward amounts, application permissions or device authorization claims.

---

# 16. SECURITY AND PRIVACY

This is a child-directed product.

Privacy and security must be part of the initial architecture.

Requirements:

- Parent-managed child accounts.
- Appropriate verifiable parental consent.
- Minimal personal data collection.
- No behavioral advertising to children.
- No unrestricted child-to-child messaging.
- No public child profiles.
- Secure authentication.
- Encryption in transit.
- Encryption at rest.
- Secure token ledger.
- Secure device registration.
- Device authentication and key rotation.
- Audit logs.
- Account deletion.
- Data retention controls.
- Parent access to applicable child information.
- Secure session expiration.
- Rate limiting.
- Input validation.
- Protection against replay attacks.
- Protection against duplicate reward requests.
- Protection against unauthorized device commands.

Design for COPPA and applicable US state privacy requirements.

Do not use actual children's personal information in development seed data.

Use synthetic test accounts.

Do not expose sensitive device identifiers or child data in logs.

---

# 17. NON-FUNCTIONAL REQUIREMENTS

Performance:
- Initial dashboard load target under 3 seconds on a reasonable broadband connection.
- Game interactions should be responsive.
- APIs should support pagination.
- Content assets should use CDN caching.

Reliability:
- Transactional token operations.
- Retry-safe API operations.
- Idempotent requests.
- Device session expiration.
- Background job retries.
- Device connectivity monitoring.

Scalability:
- Multiple families.
- Multiple children per family.
- Multiple devices per child.
- Hundreds of games.
- Versioned content.
- Expandable reward catalog.

Accessibility:
- Keyboard navigation.
- Readable text.
- Appropriate contrast.
- Audio support for younger children.
- Responsive layouts.
- Accessible interactive elements.

Compatibility:
- Current supported Chrome.
- Edge.
- Safari.
- Firefox.
- Windows desktop.
- iPad.
- Android tablets.
- Mobile browsers.

---

# 18. ANALYTICS AND REPORTING

Track product engagement without collecting unnecessary personal data.

Key metrics:

- Family onboarding completion.
- Child activation.
- Daily active children.
- Weekly active children.
- Games completed.
- Learning sessions.
- Course completion.
- Skill mastery.
- Token earning.
- Token redemption.
- Parent approval rate.
- Redemption failure rate.
- Device connection success.
- Gaming session enforcement success.
- Four-week family retention.

The platform should measure meaningful learning outcomes, not simply screen time.

Provide parents with weekly summaries.

---

# 19. DEVELOPMENT PHASES

Antigravity must implement this product in controlled phases.

Do not attempt to generate the entire platform in one operation.

## Phase 0 – Project foundation

Deliver:
- Architecture document.
- Repository structure.
- Database schema.
- Development environment.
- Design system.
- Authentication architecture.
- API conventions.
- Initial deployment setup.

## Phase 1 – Functional web MVP

Implement:
- Parent registration.
- Family management.
- Child profiles.
- Child dashboard.
- Four educational worlds.
- At least 10 functional games.
- Skill progression.
- Token wallet.
- Reward store.
- Parent dashboard.
- Basic admin dashboard.

## Phase 2 – Learning and content management

Implement:
- Self-paced courses.
- Course assessments.
- Mastery engine.
- Weekly missions.
- Content CMS.
- Versioned game configuration.
- Scheduled publishing.
- Weekly notifications.

## Phase 3 – PlayControl

Implement:
- Application catalog.
- Parental policies.
- Strict lock-by-default configuration.
- Redemption requests.
- Parent approval.
- Token reservations.
- Device-control API.
- Device registration.
- Platform feasibility investigations.
- Actual device-level enforcement for the first supported platform.

## Phase 4 – Multi-device enforcement

Implement and validate:
- Apple native integration.
- Android native integration.
- Windows companion agent.
- Device synchronization.
- Session expiration.
- Offline restrictions.
- Emergency lock.
- Device usage reports.

## Phase 5 – Commercial readiness

Implement:
- Subscription management.
- Payment integration.
- Family plans.
- Usage analytics.
- Operational monitoring.
- Privacy and compliance review.
- Security testing.
- Production deployment.

---

# 20. ACCEPTANCE CRITERIA

The product is not complete merely because the pages render.

## Child experience

- Parent can create a child profile.
- Child sees the correct age-specific interface.
- Child can access assigned games.
- Child can complete a game.
- Backend calculates the reward.
- Token balance updates correctly.
- Child can view skill progression.
- Child can complete a course.
- Child can request gaming time.

## Token engine

- Tokens are awarded only after validated completion.
- Duplicate requests do not create duplicate rewards.
- Token balances cannot become negative.
- Redemption is atomic.
- Failed device authorization releases reserved tokens.
- Every transaction has an audit record.

## Parent experience

- Parent can manage multiple children.
- Parent can configure applications.
- Parent can configure gaming schedules.
- Parent can configure daily limits.
- Parent can approve and reject requests.
- Parent can revoke active sessions.
- Parent can apply emergency lock.

## Device enforcement

For every platform claimed as supported:

- Restricted applications are blocked by the authorized control mechanism.
- An approved gaming session permits the selected application.
- The session expires at the configured time.
- Restrictions are automatically restored.
- Unauthorized applications remain restricted.
- Emergency lock revokes access.
- Offline behavior has been tested.
- Common bypass scenarios have been tested.
- Actual enforcement is demonstrated on physical hardware.

A simulated device integration must never pass production acceptance criteria.

## Content management

- Admin can create a game.
- Admin can publish a new version.
- Client receives updated content.
- Older compatible clients receive supported content.
- Rollback restores the previous version.
- Content changes do not require an application rebuild when only configuration or supported assets change.

---

# 21. ANTIGRAVITY DEVELOPMENT INSTRUCTIONS

These instructions govern how the coding agent should work.

## 21.1 Before implementation

First inspect the existing repository.

Do not overwrite existing code without understanding its structure.

Create:

- PRODUCT_REQUIREMENTS.md
- ARCHITECTURE.md
- DATABASE_SCHEMA.md
- API_SPECIFICATION.md
- IMPLEMENTATION_PLAN.md
- SECURITY.md
- DEVICE_INTEGRATION.md
- TEST_PLAN.md
- CHANGELOG.md

If the repository is empty, create the project structure from scratch.

## 21.2 Development approach

Work incrementally.

For every phase:

1. Read the applicable requirements.
2. Create an implementation plan.
3. Identify dependencies.
4. Implement backend functionality.
5. Implement frontend functionality.
6. Implement database migrations.
7. Write automated tests.
8. Run tests.
9. Resolve errors.
10. Update documentation.
11. Demonstrate the working functionality.
12. Obtain review before moving to the next major phase.

Do not silently skip incomplete requirements.

## 21.3 Coding standards

- Use TypeScript for web and backend code.
- Use strict type checking.
- Follow modular architecture.
- Use reusable components.
- Avoid duplicated business logic.
- Validate all inputs.
- Use centralized error handling.
- Use structured logging.
- Document public APIs.
- Write automated tests.
- Avoid hardcoded secrets.
- Use environment variables.
- Maintain development and production configurations separately.

## 21.4 Design standards

The product must have a premium, polished visual identity.

Children's interface:
- Colorful.
- Friendly.
- Adventure-oriented.
- Interactive.
- Age-appropriate.
- Reward-oriented.

Parent interface:
- Clean.
- Professional.
- Easy to understand.
- Data-oriented.
- Focused on control and visibility.

Admin interface:
- Efficient.
- Structured.
- Suitable for managing large content catalogs.

Use a shared design system.

Avoid generic unstyled dashboard templates.

## 21.5 Mock data policy

Use seed data for:
- Families.
- Children.
- Games.
- Courses.
- Skills.
- Missions.
- Tokens.
- Rewards.
- Applications.
- Devices.

Clearly identify all simulated integrations.

Never present mock data as live device enforcement or actual usage tracking.

## 21.6 Completion reporting

At the end of each phase, provide:

- Features implemented.
- Files created or modified.
- Database changes.
- APIs implemented.
- Tests executed.
- Tests passed and failed.
- Outstanding issues.
- Security concerns.
- Known limitations.
- Next implementation phase.

Maintain a requirements traceability matrix mapping each requirement to implementation status and tests.

---

# 22. FIRST EXECUTION TASK FOR ANTIGRAVITY

Do not immediately start implementing every feature.

Start with the following task:

**TASK 1: Establish the architecture and project foundation.**

1. Inspect the repository.
2. Analyze the requirements in this document.
3. Create the architecture and technical design documents.
4. Create the repository structure.
5. Select and configure the development stack.
6. Design the database schema.
7. Define the backend modules.
8. Define the frontend navigation and design system.
9. Define the API contracts.
10. Investigate device-control feasibility for Apple, Android and Windows.
11. Identify platform-specific permissions and distribution dependencies.
12. Create a phased implementation backlog.
13. Create a requirements traceability matrix.

Present the proposed architecture and implementation plan before starting Phase 1.

Do not claim any device-control integration works until it has been implemented and tested on the relevant operating system.

---

# 23. DEFINITION OF PRODUCT SUCCESS

The product is successful when:

1. Children enjoy completing educational games.
2. Children return voluntarily to complete new missions.
3. Children demonstrate measurable learning progression.
4. Tokens motivate meaningful learning activity.
5. Parents can configure and control entertainment access.
6. Gaming access is actually enforced on supported devices.
7. Weekly content releases can be published without app rebuilds.
8. Multiple children and devices can be managed through one family account.
9. Families continue using the platform over multiple weeks.

**Final product principle:**

Learning should unlock entertainment. Parents should retain control. Children should feel rewarded rather than restricted.

End of Product Requirements Document.
