# Dumlo for Android

A native app in Kotlin. It uses only what Android itself provides, plus one speech library for listening, so there is little to keep up to date.

## What is where

| File | What it does |
| --- | --- |
| `Moves.kt`, `Plan.kt`, `WorkoutTimer.kt` | The same moves, plans and clock as `core/`. `MoveData.kt` is made from `core/moves.js`. |
| `Session.kt` | One running workout: what gets said, beeped and saved. |
| `App.kt` | The service that keeps a workout going with the screen off, with lock screen controls. |
| `Voice.kt`, `Ears.kt` | The phone's own voice and beeps, and listening for "Dumlo, pause". |
| `Claude.kt`, `Desk.kt` | Planning with Claude, and the built-in planner as the fallback. |
| `Vault.kt` | The person's own Claude API key. |
| `MainActivity.kt`, `TabScreen.kt`, `RunScreen.kt`, `Kit.kt`, `Drawn.kt` | The screens. Green is work and blue is rest, in the dark and in the light. |

If you change anything in `core/`, run `node android/gen-moves.js` and `node android/gen-parity.js`. The tests then check that the app still counts and speaks exactly like the page.

## Your own Claude key

Claude is off until someone pastes their own API key in Settings. The key is encrypted with a secret that Android's keystore makes and keeps on that phone. It is shown masked, never logged, left out of backups and transfers, and sent only to `api.anthropic.com`. Removing it in Settings deletes it. Nothing in this repo is or contains a key, and none should ever be added.

Requests are plain HTTPS calls to the Messages API, not the Java SDK, to keep the app small. The timer, the plans, the built-in planner and listening all work without a key and without a connection.

## Listening

Off until someone turns it on. During a workout it then waits for "Dumlo" followed by pause, resume, skip, go back, say again, how long, more time or how to. Without "Dumlo" in front, nothing counts. It runs on the phone with [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0) and its small keyword model. The build fetches both from their own releases and checks them, because they are too big to keep here.

## Build it

You need JDK 17 or later, Node, Gradle 8.14 and the Android SDK (platform 36).

```
cd android
gradle :app:testDebugUnitTest :app:assembleDebug
```

Every push to `android-app` also builds a test version on GitHub and tries it on an emulator. Test versions are called `app.dumlo.test`, so they can sit beside a released one. Each is signed with a throwaway key, so remove the old test version before installing a newer one.

Releases need one signing key that stays the same for good. It is never kept in this repo.

The fonts are Barlow and Barlow Condensed, under the SIL Open Font License.
