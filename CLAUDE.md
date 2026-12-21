# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Lunch Buddy helps a parent decide what to give their kid (breakfast, lunch, snack, dinner). Shown to people as "Lunch Buddy" (an app called LunchBuddy already exists); folders and code names keep the old name on purpose. The app ID is `com.obliprabu.lunchbuddy` (changed 2026-12-13); the Kotlin package is still `com.obliprabu.lunchbuddy`.

Android (this folder, Kotlin, Views built in code) and iOS (SwiftUI, xcodegen) in `~/Downloads/LunchBuddy (iOS version)`. No AI. Meal ideas work offline.

## Commands

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
python3 tools/recipes.py                          # regenerate both apps' food and dish data
./gradlew testDebugUnitTest assembleDebug         # Android tests and build
./gradlew testDebugUnitTest --tests "com.obliprabu.lunchbuddy.LunchPickerTest.tiredMeansNoCooking"
./gradlew lintDebug
```

In the iOS folder: `./tests/run.sh` (rule checks on the Mac), `xcodegen generate` after adding files or editing `project.yml`, then `xcodebuild -project LunchBuddy.xcodeproj -scheme LunchBuddy -destination 'generic/platform=iOS' -derivedDataPath build/dd build`. `swift tools/icon.swift` redraws the logo for both apps.

Do not start emulators or simulators unless asked.

## How it fits together

- **Data is generated.** Never edit `LunchData.kt` / `LunchData.swift`. `tools/recipes.py` holds the ordinary foods, dishes, meals, effort and amounts; `tools/steps.py` their step-by-step instructions (one sentence becomes one tick box); `tools/cuisines.py` the cuisine-only foods and dishes and which ordinary dishes belong to each cuisine.
- **Rules** are in `LunchPicker.kt` and `LunchPicker.swift` (change both together): diet, allergies and won't-eat foods are absolute; "tired" limits effort; with no cuisine a dish needs a picked food and at most two extras, with a cuisine all its dishes show. Gluten-free filters nothing; gluten foods are relabelled.
- **Admin additions** (`Catalog`) are foods and dishes stored in Firestore and merged on top. Anything with an unknown allergen or food type is dropped, so filters can be trusted. They have no cuisine.
- **Online** (`Online`, `Account`): Google or email sign-in, or none. Stored online: account email and dates, feedback, admin additions, and for signed-in users their kids and choices in `profiles/{uid}` (`Sync.kt` / `Sync.swift`, same document shape; only that account can read it). The database rules (`firestore.rules`) are what actually protect admin data; the in-app admin check only hides screens.
- Android is one Activity that redraws the whole screen from `Store` (SharedPreferences); iOS uses `Profile` as the matching store.

## Public repos

`ObliPrabu/LunchBuddy-Android` and `ObliPrabu/LunchBuddy-iOS` are public. Ask before pushing. Never commit the admin's email, `firestore.rules`, `Admin.plist` or the Firebase files (see `FIREBASE_SETUP.md`). The `local-history` branch holds old history with the address in it: never push it.

## Added 2026-12-14

- Signed-in parents can share one family: `families/{code}` (12-letter code, rules allow get but not list). `Sync` follows the code stored in `profiles/{uid}.family`.
- "Delete my data" removes the profile, user record, own feedback, owned family and the sign-in. Keep it covering any new online data.
- Evening reminder and "Today's lunch" widget read the week plan; unsafe or unknown dishes are left out. The iOS widget gets its text through the app group `group.com.obliprabu.lunchbuddy` and is not in the Mac build.

Store paperwork drafts are in `store/` (privacy policy, listing text, data answers, publish checklist). Keep the privacy policy true whenever data stored online changes.

Store paperwork drafts are in `store/` (privacy policy, listing text, data answers, publish checklist). Keep the privacy policy true whenever data stored online changes.
