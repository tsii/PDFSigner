# PDF Signer — Project Description (authoritative for scope)

> Status: binding scope definition, agreed with the client.
> Working title: **PDF Signer**. Project language: English; UI language: English first, i18n
> architecture from V1 (see `AGENTS.md`).

## 1. Purpose

A native Android app with which a user can **fill out and sign PDF documents** directly on the
device. The app takes a PDF (opened from the device or shared into the app), presents it with
touch-optimized form filling, lets the user sign freehand or with a saved signature, and exports
the result either as a finished, flattened PDF or as a PDF with filled form fields.

## 2. Product identity

- **Native Android app**, one screen-centric, gesture-first interaction model.
- **Material Design 3** throughout: minimalist, sleek, no decorative chrome.
- **Small and snappy**: minimal APK footprint, instant-feeling interactions. Responsiveness of
  the UI to user input is a first-class quality criterion, not an afterthought.
- **Target device (from `AGENTS.md`):** GrapheneOS on Pixel 10 Pro XL hardware; storage ADR and
  hardening decisions must respect GrapheneOS (USB permissions, no GMS dependency). The app must
  work without Google services.
- Documents and saved signatures stay on the device; no network requirement for any core feature.

## 3. Functional requirements

### F1 — Import and open PDFs
- Open PDFs from device storage (system file picker) and **receive PDFs shared into the app**
  (Android share intent for `application/pdf`).
- Support **multi-page documents**: page-by-page scrolling/fling with fluid page turning, and a
  way to jump to a page quickly.

### F2 — Fill pre-marked form fields
- Support **all AcroForm field types**: text fields, checkboxes, radio buttons, dropdowns/choice
  lists, and signature fields.
- The user can **tap pre-marked form fields** to fill them; **tapping a signature field opens the
  pen directly**.
- Text is rendered in a **font size and typeface that come as close as possible to the document**,
  resolved in three stages:
  1. the field's declared font properties, where present;
  2. otherwise **inferred from the text runs surrounding the field rectangle** (nearest text
     objects on the page);
  3. otherwise the closest available heuristic fallback, so the filled value blends into the page.
- **Checkboxes** can be marked and unmarked by tapping; radio groups and dropdowns are filled
  by selecting an option.

### F3 — Freehand signing
- The user signs **with a finger on the display** using a pen tool.
- The stroke is **velocity-sensitive**: the stroke width varies with the speed of the finger
  movement, with the exact direction fixed by client clarification 2026-11-29: **the line
  becomes THIN when the finger moves fast, and it STAYS THICK when the finger moves slowly**
  (faster = thinner, slower = wider; stationary = widest). Implemented as a strictly
  monotonically decreasing width-in-speed mapping — see `ink/WidthProfile.kt`.
- The user can choose the **pen colour** and the **pen thickness** (base width; the
  velocity-dependent modulation applies on top).
- The user can save **one** signature and **insert it later by tapping** a position on the
  document. After insertion the signature can be moved and rescaled (drag/pinch) before the
  placement is finalized.

### F4 — Free text on the page
- The user can **write text anywhere on the PDF**: tap a position, then type.
- The **default font size is inferred from the surrounding text** of the page (same three-stage
  resolution as F2); the user can **adjust the font size** explicitly for each free-text item.
- Free-text items are part of the document state and are exported like all other fill content.

### F5 — Export and documents
- Save the document to device storage and **share** it out (system share sheet).
- Export modes:
  1. **Flattened final PDF** — the filled values and drawings are baked into the page content and
     are no longer editable form fields.
  2. **PDF with prefilled form fields** — text/checkbox values remain real, editable form fields;
     freehand signatures and free text are embedded as page annotations/content.
- The document can be re-opened and edited again (load a previously saved state).

### F6 — Session/document lifecycle
- Save and load work in progress; the user never loses entered state through navigation or app
  suspension.
- **No home screen / document library:** documents enter the app only via the system file picker
  and the share sheet (F1); there is no additional document management UI.

## 4. Non-functional requirements

| ID | Requirement |
|---|---|
| N1 | **Responsiveness:** every user-visible interaction must feel immediate; frame drops and input lag are defects, not tuning items. |
| N2 | **Footprint:** keep APK size and memory use small; no unnecessary dependencies. |
| N3 | **Material Design 3** look & feel, minimalist and sleek; dark/light theming per system. |
| N4 | **Offline-first:** all core features work without any network access. |
| N5 | **No telemetry.** |
| N6 | English UI first; i18n-ready architecture from V1. |
| N7 | **Minimal permissions:** the app declares the smallest possible permission set and **no
  network permission at all**; documents are accessed through the system picker/SAF and the
  share sheet, so no broad storage permission is required either. |

## 5. Out of scope

- Editing or restructuring PDF page content (text editing, page reordering, merging).
- PDF creation from scratch or conversion of other file formats.
- Certificate-based / PAdES digital signatures with cryptographic validation; the signing feature
  in scope is the freehand visual signature (and form filling).
- Cloud services, accounts, or sync.

## 7. Technical decisions (client-confirmed)

| Topic | Decision |
|---|---|
| PDF engine | The **best-suited library that permits open-source distribution of the app** — default: Apache PDFBox (Apache-2.0, Android-capable) for AcroForm filling and export; final selection is an implementation-lane decision within that licence constraint. |
| min SDK | **Current stable Android only** (no backwards-compatibility code); target device GrapheneOS on Pixel 10 Pro XL. |
| UI stack | **Hybrid (expert consultation, binding):** Jetpack Compose for all app chrome (M3 theming, top/bottom bars, sheets, dialogs, navigation, settings); **one `AndroidView`-hosted custom View/ViewGroup owns the entire document surface** — tiled software-Canvas PDF rendering, velocity-sensitive ink, and all overlay widgets (form fields, free text, signature placement) inside that one view subtree. Rationale: `View.onTouchEvent` + historical samples + synchronous draw is the lowest-latency ink path (N1); software tiling is memory-controllable; one transform matrix keeps pan/zoom/hit-testing trivial; only heavy dependency is the Compose runtime (~2–4 MB). Known risks to manage: Compose/AndroidView IME and touch-dispatch interop (editable widgets and IME live in the custom View), no double-buffering on the ink path, bounded LRU tile cache for large pages. **First de-risking prototype:** velocity-sensitive ink stroke (historical samples → quadratic-Bézier smoothing → synchronous draw) in that custom View, benchmarked for touch latency before any other UI work builds on it. |
| Signature store | Exactly **one** saved signature, on-device. |

## 8. Acceptance and gates

- Every functional requirement (F1–F6) is witnessed by an emulator-validated run; the release
  gate from `AGENTS.md` applies: **all emulator validation runs green before the APK is
  delivered**; real-device testing is the client's step after APK handover.
- UI/UX acceptance follows the routing in `AGENTS.md` (design roles vs. acceptance/review/
  validation are separate seats).

### Delivery channel (client instruction, this project)

- When the first validated candidate is complete, deliver the APK by **direct SMTP to
  `ts@ii.de`**: connect to the recipient's MX (`mail.ii.de`, port 25, unauthenticated, envelope
  From `@ii.de`) and send the APK as a **MIME attachment**.
- Budget **≤ 3 send attempts**; SMTP response codes are logged in the delivery report.
- The client has accepted the deliverability risk of unauthenticated submission
  (rejection/spam filtering).
