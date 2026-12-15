# Design: Quick search at the bottom + IPA + pronunciation — XTap 1.6.0

## 1. Panel at the bottom of the screen
- Window gravity `BOTTOM | START`, default `y = 16dp` (y now counts up from the bottom,
  keeps the box above the navigation bar). Every fresh open starts at the bottom;
  bubble → panel restores the last (possibly dragged) spot.
- Header drag still works; with BOTTOM gravity dragging up must **increase** y
  (invert the delta). Clamp y to [0, screenHeight − 120dp].
- **Keyboard must not cover the box.** When the EditText takes focus the IME opens at
  the bottom too. Lift the window by the IME height:
  - `softInputMode = SOFT_INPUT_ADJUST_PAN` (system fallback), and
  - `ViewCompat.setOnApplyWindowInsetsListener(root)`: `ime = insets.getInsets(Type.ime()).bottom`;
    window `y = baseY + ime` (baseY = user position), `updateViewLayout`. When the keyboard
    closes (ime = 0) go back to baseY.
- Screenshot test background shows the box at the bottom of the page.

## 2. IPA (offline, English)
- Source: CMUdict (BSD, Carnegie Mellon University), already downloaded to
  `/tmp/xtap-quicklookup/cmudict.dict` (`word PH1 PH2…`, variants as `word(2)`).
- `tools/build_ipa.py`: ARPAbet → IPA (US). First pronunciation only; skip `(2)` variants.
  Stress: `1` → ˈ, `2` → ˌ before the syllable (put the mark before the onset consonants of
  that syllable — a simple rule: before the last consonant run preceding the vowel, max 1
  consonant is fine). Vowels: AA ɑ, AE æ, AH0 ə, AH1/2 ʌ, AO ɔ, AW aʊ, AY aɪ, EH ɛ,
  ER0 ɚ, ER1/2 ɝ, EY eɪ, IH ɪ, IY i, OW oʊ, OY ɔɪ, UH ʊ, UW u. Consonants: B b, CH tʃ, D d,
  DH ð, F f, G ɡ, HH h, JH dʒ, K k, L l, M m, N n, NG ŋ, P p, R ɹ, S s, SH ʃ, T t, TH θ,
  V v, W w, Y j, Z z, ZH ʒ.
  Output `app/src/main/assets/ipa_en.tgz` (`word<TAB>ipa`, lowercase, sorted, gzip).
  Named `.tgz`, not `.tsv.gz`: AGP decompresses and renames any asset ending in `.gz`,
  so the APK would ship a plain `ipa_en.tsv` and `assets.open("…tsv.gz")` would fail;
  a non-`.gz` name keeps the gzip bytes intact. Check: ubiquitous → juˈbɪkwɪtəs,
  pronunciation → pɹəˌnʌnsiˈeɪʃən, schedule → ˈskɛdʒʊl (close is fine). Commit
  script + .tgz (~0.8 MB).
- `core/IpaDictionary.kt`: loads the asset once, lazily, on Dispatchers.IO into a
  HashMap; `suspend fun lookup(text): String?` — lowercase, strip punctuation; one word →
  its IPA; 2–4 words → join each word's IPA with spaces (null if any word missing); longer → null.
  Lazy in AppContainer.
- Show only when the query's language is English (detected `en`, or source English / Auto
  with Latin text that has an IPA hit). Reverse lookups (Vietnamese → English): show the IPA
  of the **English result** instead.

## 3. Pronunciation audio (offline)
- Android `TextToSpeech` (system engine, offline voices). Create it in QuickDictService
  lazily on first use, `shutdown()` in onDestroy.
- 🔊 button in the result's first line; tapping it speaks the English side (the query, or
  the result for reverse lookups) with `Locale.US`, speech rate 0.9.
  If `setLanguage` returns LANG_MISSING_DATA / NOT_SUPPORTED → show
  "Máy chưa có giọng đọc tiếng Anh (Cài đặt › Chuyển văn bản thành giọng nói)".
- Tapping the bold word itself also speaks.

## 4. Result layout
```
ubiquitous  /juˈbɪkwɪtəs/  🔊
phổ biến khắp nơi, có mặt ở khắp mọi nơi
English → Tiếng Việt
```
Word bold, IPA grey in slashes, 🔊 a 40dp touch target at the end of the line.
No IPA → line shows just word + 🔊.

## Acceptance
1. `bash /tmp/xtap-quicklookup/build.sh` → rc=0.
2. Unit test `IpaDictionaryTest` (Robolectric, reads the real asset): ubiquitous, hello,
   "good morning" non-null; "xyzzyq" null; IPA has a ˈ mark.
3. QuickDictShotTest: box at the bottom with the new result line (light + dark); PNGs look right.
4. README: Quick search section mentions IPA + 🔊; Credits: CMUdict (BSD, CMU).
   versionCode 9 / versionName 1.6.0, CHANGELOG 1.6.0.
