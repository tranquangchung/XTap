# Design: Quick lookup ("Tra từ nhanh") — XTap 1.4.0

## Goal
While reading in another app (X, Facebook, a news app), the user meets a hard word.
They must look it up **without switching apps**: a small lookup box floats over every
app, they type or paste the word, and the meaning shows right there.

## UX
- Home screen: a second button **under "Start translate"**: `OutlinedButton`,
  icon Search, label "Tra từ nhanh" (when on: "Tắt tra từ nhanh"), height 56dp,
  plus one line of help text below it.
- Tapping it opens a floating box (works on its own, no screen capture needed):
  - **Full screen width** (6dp side margin so rounded corners show), near the top
    (y = 64dp), height ≈ 260dp: header 44dp + input row 44dp + result area 150dp.
    Top placement keeps the box clear of the keyboard.
  - Header: bubble logo, title "Tra từ nhanh", `—` collapse (hides body, header bar
    only), `✕` close (stops the service). Drag the header to move the box up/down.
  - Input row: EditText (hint "Nhập hoặc dán từ cần tra…", IME action Search),
    `📋` paste-from-clipboard (pastes and looks up at once), blue "Tra" button.
  - Result: selectable text, scrollable: **word** (bold) / translation /
    small grey "English → Tiếng Việt".
- Colors: brand blue #0A5FA8, teal #16D2C4 border, light/dark surfaces follow
  the system night mode.

## Lookup logic
- Source = settings.sourceLanguage ("auto" if Auto), target = settings.targetLanguage,
  engine = settings.translationEngine; call `TranslateEngine.translateBlocks(listOf(word), …)`.
- ML Kit Language ID on the query: if a language is found, use it as the source.
- **Reverse lookup:** if the query is already in the target language (e.g. a
  Vietnamese word), translate into the reading language instead (source setting,
  or English when source is Auto / same as target).
- Errors: show "Không tra được: <message>" in the result area.

## Android design
- `ui/QuickDictService` — foreground service, type **specialUse**
  (`FOREGROUND_SERVICE_SPECIAL_USE` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` in the
  manifest), its own MIN-importance notification channel `xtap_quick_dict`,
  notification with a "Tắt" action. `running: StateFlow<Boolean>` drives the
  Home button. `start(ctx)` / `stop(ctx)` companions.
- Window: `TYPE_APPLICATION_OVERLAY`, MATCH_PARENT × WRAP_CONTENT,
  flags `NOT_FOCUSABLE | NOT_TOUCH_MODAL | WATCH_OUTSIDE_TOUCH`,
  `SOFT_INPUT_ADJUST_NOTHING`.
- **Focus rule (important):** the box only takes keyboard focus while typing.
  Touching the EditText (or 📋) clears `FLAG_NOT_FOCUSABLE` and shows the keyboard;
  `ACTION_OUTSIDE` on the root, "Tra", collapse → set `FLAG_NOT_FOCUSABLE` again and
  hide the keyboard, so the app underneath gets touches and keyboard back.
- Clipboard: Android 10+ lets only the focused window read it, so take focus first,
  then read on the next frame (`post {}`).
- Overlay permission missing → MainActivity shows a toast and opens
  `ACTION_MANAGE_OVERLAY_PERMISSION` for the package.
- UI built with plain Views (like the other overlays), no Compose inside the window.

## Out of scope (later)
- Real dictionary entries (IPA, word types, examples): the backend only translates.
- History of looked-up words, TTS.

## Acceptance
1. `bash /tmp/xtap-quicklookup/build.sh` → rc=0 (unit tests + debug build).
2. A Robolectric screenshot test `QuickDictShotTest` renders the box (light + dark)
   with a sample result to `app/build/shots/quick-dict*.png`; the PNGs look right:
   full width, nothing clipped, text readable.
3. README "Usage" mentions Quick lookup; CHANGELOG 1.4.0 entry exists.
