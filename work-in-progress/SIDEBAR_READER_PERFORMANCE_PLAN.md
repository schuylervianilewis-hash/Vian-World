# Sidebar and Reader Responsiveness Plan — Branch 009

**Date:** 9 December 2026  
**Base:** Branch 008, commit `382b6cd47bc5734e2bc039d194e259da0ac886b0`  
**Scope:** Main-process Sidebar first Home Grid open/close; Floating Reader fold/unfold and on-demand initialization.  
**Explicitly out of scope:** Floating Notes, Add Element redesign, Firewall enforcement changes, NetSpeedManager sampling/service ownership, unrelated UI refactors.
**Separate, independent resource commit in this branch:** restore the original Lite Reader adaptive icon for the Add Element picker and Sidebar catalog; do not alter the folded Reader control glyph.

## Source audit

- `SidebarWindowCoordinator.closeSidebar()` previously unregistered the Sidebar window after every close. `SidebarWindow.onDestroy()` then discarded its view tree, so the next open rebuilt the window and Sidebar view.
- Sidebar page creation is already lazy through `SidebarPageViewHolder.ensureLoaded()`. Preserve this. Do not reduce ViewPager2 offscreen retention or eagerly inflate other pages.
- `HybridGridPageView.onPageUnselected()` already releases rendered grid children and stops AppWidgetHost listening. Use that lifecycle to suspend the active page while retaining the shell; keep `ElementRuntimeResolver.releaseAll()` on close.
- The touch shield is a separate full-screen overlay. It must be detached on close and recreated on every reopen; the cached Sidebar must never leave an invisible/stale shield intercepting touches.
- `FloatingWindowManager.foldWindow()` previously removed the Reader overlay root, and unfold re-added it. Reader's live content instance was already retained, so use a Reader-only attached-but-`GONE` fold path.
- `foldAllExceptActive()` and `foldAll()` are memory/bulk paths. They must continue to detach retained Reader views so the optimization cannot pin them during memory pressure.
- `ReaderMiniAppInstance.createContentView()` previously constructed Library, Reading and Folder Browser screens eagerly. Construct only the active screen; retain the created instance for subsequent screen switches.
- `ReaderReadingView` previously created Android TextToSpeech during view construction. Initialize it only after the user taps Speak; cancel pending initialization safely during stop/release.

## Implementation

1. **Sidebar warm shell**
   - Normal close: finish the existing close animation, suspend the selected page, release element runtime instances, hide the registered Sidebar root and detach the touch shield.
   - Reopen on the same edge: recreate the shield, apply current runtime state, show the same root, resume the selected page and animate it in.
   - If the edge or display geometry (width, height or density) changes, overlay registration fails, or the cached root is not attached, fall back to full teardown/rebuild.
   - On `TRIM_MEMORY_BACKGROUND` or higher, evict a hidden cached shell.
   - Make `SidebarView.detach()` idempotent and ensure it cancels the page scope/page factory even if WindowManager detached the root first.

2. **Reader fold/unfold**
   - Opt in only Reader app types (`reader`, `ebook_reader`) to attached-but-`GONE` normal folding.
   - Reuse the attached root on unfold. Keep all other mini-apps on their existing detach/re-attach behavior.
   - Force detach for bulk folding and memory trimming, including already-folded retained Reader roots.

3. **Reader on-demand work**
   - Create Library, Reading and Folder Browser views on first use; keep the same view instances after creation.
   - Do not instantiate Android TextToSpeech until Speak is requested. Handle asynchronous initialization, stop-before-ready and view destruction without starting stale speech.
   - Keep auto-scroll scheduling and all Reader feature behavior unchanged.

4. **Diagnostics**
   - Add transition-only elapsed-time logs under `SidebarPerf` and `FloatingWindowPerf`.
   - Log no reading content, book titles, EPUB paths, selected text, tracker content, credentials or network payloads.
   - Do not add per-frame/per-touch logging; one next-frame marker is recorded after visible transitions.

## Risks and controls

| Risk | Control |
|---|---|
| Hidden Sidebar shell retains memory | Release selected page work and element runtimes on close; evict cache at background memory pressure |
| A stale touch shield blocks the screen | Detach it after every close; create a new shield before showing the cached shell |
| A hidden page keeps running | Call its existing `onPageUnselected()`; resume with `onPageSelected()` |
| Reader retained overlay increases memory | Reader-only opt-in; bulk and memory-trim paths force detach |
| Other mini-apps change behavior | Base opt-in defaults to false; regression test covers Reader vs Notes/other app types |
| Async TTS callback arrives after release | Generation token invalidates callbacks; release shuts down engine and clears pending speech |

## Verification gates

### Automated

- Run the repository GitHub Actions workflow for launcher, Firewall and app unit tests.
- Assemble and upload the debug APK.
- Inspect the exact workflow commit, test reports, APK artifact, size and SHA-256.
- Fix only failures introduced by this branch; rerun after any correction.

### Physical-device QA — still required

- Sidebar: cold first open, repeated open/close, first Home Grid visible frame, all four handle/edge paths, page navigation, outside tap, back, touch shield, keyboard, popup dimming, edit mode, folders, widgets and app actions.
- Sidebar memory: close it, trigger background memory trim, reopen, and confirm a clean reconstruction without stale overlay or shield.
- Reader: repeated fold/unfold, rapid taps, window stacking, toolbar/sticker behavior, chapter/scroll/selection preservation and reopen after memory trim.
- Reader features: Library/Folder navigation, TOC, bookmarks, search, text selection, auto-scroll, TTS initialization/pause/resume/stop and Reader destruction while TTS is initializing.
- Run Firewall and Internet Speed Monitor continuously during the interaction tests. Confirm their notifications, enforcement and sampling remain active.
- Apply memory pressure and verify Android process-kill recovery restores the last book/chapter/scroll state.
- Confirm Notes behavior is unchanged.

## Current status

- Source implementation and regression tests are staged in branch 009.
- CI and APK verification: pending.
- Physical-device QA: pending. CI cannot prove Android WindowManager, AppWidgetHost, overlay touch, process-pressure or OEM behavior.

## Separate Lite Reader icon commit

- Copy the original foreground/background adaptive-icon layers from the public `Viabhron-Core-Dev/Literader` source repository, preserving all supplied density variants.
- Register one `mipmap-anydpi-v26/ic_literader.xml` adaptive resource and reference that same `R.mipmap.ic_literader` from both the Add Element mini-app picker and Sidebar floating-window catalog.
- Keep the folded Reader bubble/book symbol independent; it is intentionally not the app/tile icon.
- Add a resource regression test that resolves the adaptive drawable and checks the Sidebar catalog mapping.
