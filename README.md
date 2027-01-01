# Dumlo

Dumlo is a voice-led interval timer for home workouts, in the style of a Pomodoro timer. It times each move and each break, calls out what comes next, and shows a drawing of the move, so nobody has to watch a clock.

## What it does

- Runs a workout in blocks (warm-up, strength, conditioning, stretch) with rests and longer breaks.
- Speaks short cues, with beeps for the last three seconds.
- Pause, back, skip, say again, add 15 seconds, how to, and swap a move, all in one tap.
- Asks Claude for a new workout, a change to one, or a quick answer about a move. Without Claude, a built-in planner does the job.
- Fills the screen with green for work and blue for rest, in a light or a dark look.
- Keeps plans and a log of finished workouts for each person separately.

## Layout

| Folder | What is in it |
| --- | --- |
| `core/` | The parts any app can reuse: `moves.js` (moves, tips, drawings), `plan.js` (the plan format, checks, built-in planner), `timer.js` (the clock and the spoken lines). No page code. |
| `web/` | The page, made to run as a Claude artifact. |
| `android/` | The Android app. Each person can add their own Claude key in it. See `android/README.md`. |
| `tests/` | Checks for the core and the page. |

## Use it

```
npm install
npm test
npm run build
```

`npm run build` puts the page in `dist/`. To use your own first workout, copy `web/my-workout.sample.js` to `web/my-workout.js` and edit it. Git ignores that copy, so it stays with you.

The page asks Claude through `claude.use("sample")`, which works inside a Claude artifact with the viewer's own sign-in. There is no API key in this code, and none should ever be added to it.

## Plan format

```js
{
  title: "Sample session",
  blocks: [{
    name: "Strength",
    lead: 30,   // break before the block, in seconds
    rounds: 2,
    gap: 60,    // break between rounds
    items: [{ n: "Wall push-ups", s: 40, r: 20 }]  // move, work seconds, rest after it
  }]
}
```

The moves are general exercise ideas, not medical advice. Stop any move that hurts.
