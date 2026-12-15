# Design: Quick search bubble — XTap 1.5.0

Follow-up to `quick-lookup.md`. The user liked the lookup box; now:

## 1. Rename "Tra từ nhanh" → "Quick search"
Everywhere the user sees it: Home button ("Quick search" / when on: "Tắt Quick search"),
box header title, notification ("Quick search đang bật"), channel name
("XTap · Quick search"), README, CHANGELOG, KDoc comments.

## 2. Empty result area
Remove the placeholder "Đang đọc ở app khác mà gặp từ khó?…". The result area starts
empty (the input hint is enough). Error/loading messages stay.

## 3. Panel ⇄ bubble
- Header keeps only **✕** (remove the "—" collapse button and the collapse code).
- **✕ on the panel** = minimize: drop focus / hide keyboard, remove the panel window,
  show the **Quick search bubble**. The service keeps running; typed text and the last
  result are kept (reuse the same QuickDictBox instance).
- **Tap the bubble** → hide the bubble, show the panel again (same position as before).
- **Hold the bubble ~2 s** → the same swell / shake / pop animation as the translate
  bubble, then the Quick search service stops (toast "Đã tắt Quick search").
- Notification tap → show the panel (if minimized, bubble → panel).
- Home button "Tắt Quick search" still stops everything (panel or bubble).

## 4. The bubble
- **Reuse `FloatingBubbleView`** (drag, edge snap, dim, hold-to-pop all come free).
  Add constructor params, defaults keep the translate bubble unchanged:
  - `iconRes: Int = R.drawable.ic_xt_bubble`
  - `startYFraction: Float = 1f / 3` (initial y = screenHeight × fraction)
- Quick search bubble uses `iconRes = R.drawable.ic_qs_bubble`, `startYFraction = 0.55f`
  so it does not sit on top of the translate bubble when both are on.
- Same size setting as the translate bubble (`settings.iconSize`), autoMoveDim from settings.

## 5. New icon `res/drawable/ic_qs_bubble.xml`
Same family as `ic_xt_bubble.xml` (open it and copy its structure: white rim, gradient disc
#16D2C4 → #0A5FA8, soft ripple), but the centre is a **magnifying glass** instead of the X:
white lens ring (thick stroke, ~40% of the disc), white handle at 45° to the bottom-right,
and a small amber #FFB020 accent (e.g. a short highlight arc inside the lens or the handle tip).
Must read clearly at 45dp. Vector only (minSdk 32).

## Acceptance
1. `bash /tmp/xtap-quicklookup/build.sh` → rc=0.
2. IconShotTest: new test renders ic_qs_bubble to `qs-bubble.png` (192px) next to the
   existing `bubble.png`. Look at both side by side: same family, clearly different icon.
3. QuickDictShotTest still passes and shows the header "Quick search" with only ✕.
4. versionCode 8, versionName 1.5.0; CHANGELOG 1.5.0 entry; README Usage updated.
