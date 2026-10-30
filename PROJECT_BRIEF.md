# Project Directive: Vulcan Android Client (M3 Expressive)

## Objective

Build a lightweight, personal Android client for Dzienniczek VULCAN using Kotlin, Jetpack Compose with Material 3 Expressive, and an offline-first Room database architecture.

Do not reverse engineer the Vulcan API from scratch. Adapt existing open-source protocols, authentication flows, and crypto routines from active community projects.

---

## Reference Repositories & SDKs

Reference these public codebases for networking, payload schemas, and authentication logic:

1. `wulkanowy/wulkanowy-sdk` (Kotlin)
   - Primary reference for native Android/Kotlin implementations.
   - Inspect for: Local RSA-2048 keypair generation in Android KeyStore, PIN/Token/Symbol device enrollment, request digest hashing, and timestamped signature headers.

2. `Pengwius/freewulkanowy` (Kotlin / Android)
   - Community-maintained fork of Wulkanowy.
   - Inspect for: Recent patches to endpoints, updated mobile API routing, and bug fixes for modern Vulcan instances.

3. `bbrjpl1310b/iris` (Python)
   - Multi-backend implementation supporting both classic UONET+ and newer eduVULCAN routing.
   - Inspect for: Account registration flows, certificate handling, and payload structures.

4. `hypedevss/hebece` (Node.js / TypeScript)
   - Modern client for HebeCE mobile endpoints.
   - Inspect for: JSON request and response models for grades, timetables, and attendance.

---

## Architectural Requirements

### 1. Security & Authentication Layer

- Manage keys securely using the native Android `KeyStore` provider (RSA-2048).
- Perform initial device pairing using user-provided credentials: `PIN`, `Token`, and `Symbol` (from web portal mobile access).
- Implement an HTTP interceptor (Ktor or OkHttp) that automatically hashes request bodies and signs headers with the private key on every authenticated call.
- Validation checkpoint: Verify auth independently by running a standalone unit test that executes registration, fetches the raw `/grade` endpoint, and prints JSON to logcat before building UI.

### 2. Data & Persistence Layer (Strict Offline-First)

- Stack: Room Database + Ktor/Retrofit + Kotlin Coroutines & Flow.
- The UI must never observe live network requests directly. All screens consume data solely via `StateFlow` from Room DAOs.
- Network sync runs asynchronously in repository classes: fetch remote JSON -> `upsert` into Room -> Room emits updated state to the UI.
- Handle Vulcan server timeouts and morning traffic surges gracefully without freezing the UI or dropping cached data.

### 3. Presentation Layer (Material 3 Expressive)

- Use Compose Material 3 Expressive (`androidx.compose.material3:material3:1.3.0+` or `1.4.0+`).
- Required opt-in: `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`.
- Motion & Animation: Forbid static `tween()`. Use spring physics via `MotionScheme.expressive()` or `spring(dampingRatio = Spring.DampingRatioMediumBouncy)`.
- Typography: Use bold, high-contrast type scales (`headlineLarge`, `displayMedium` with heavy weights) for grades and subject titles.
- Shapes: Use expressive corner geometry (16dp to 24dp asymmetric corner scales, `RoundedPolygon` where applicable).
- Dynamic Theming: Implement `dynamicColorScheme(context)` with fallbacks to high-contrast dark and light palettes.
- Architecture: Unidirectional Data Flow (MVI/MVVM). Composables must be stateless, taking `(state: UiState, onEvent: (UiEvent) -> Unit)` with a `Modifier` as the first optional parameter.

---

## Execution Milestones

1. Milestone 1: Port `wulkanowy-sdk` crypto and registration logic into a clean Kotlin network module. Verify with a CLI/unit test fetching raw grades.
2. Milestone 2: Define Room entities, DAOs, and repository sync logic for Grades, Timetable, and Attendance.
Milestones 3 and 4 are covered by `docs/superpowers/specs/2026-10-30-expressive-redesign-design.md`, which goes further than the list below.

3. Milestone 3: Configure `Theme.kt` with M3 Expressive typography, motion schemes, and color tokens.
4. Milestone 4: Build expressive composables: Grade cards with spring tap expansions, timetable daily pager, and animated semester grade-point average counters.
