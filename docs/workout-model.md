# Workout model

How SuperTuxRow describes intensity and structures workouts. It blends rowing's traditional
training bands, Concept2-style interval structure and Peloton-style effort cues; see
`ergatta-notes.md` for what we deliberately do differently from Ergatta.

## Intensity bands

Each profile stores a **reference 2k time**. Bands are fractions of the power at that 2k pace
(watts = 2.8·v³), following the rowing training bands:

| Band ID | Rowing band | % of 2k power | Rough stroke rate | Penguin name |
|---|---|---|---|---|
| `rest` | — | below 50% | — | Rest / Waddle |
| `ut2` | UT2, aerobic base | 50–65% | 18–20 | Drift |
| `ut1` | UT1, aerobic endurance | 65–75% | 20–23 | Glide |
| `at` | AT, threshold | 75–85% | 24–28 | Chase |
| `tr` | TR, transport / VO2 max | 85–100% | 28–32 | Surge |
| `an` | AN, anaerobic | above 100% | 32+ | Launch |

- **Band IDs are internal and stable.** Workouts and profiles store IDs; each mode supplies its own
  display names. The penguin games use the names above, with rest shown as Rest or Waddle
  depending on the game (e.g. resting means hopping out onto the ice and waddling about). Other
  modes can use plain names.
- **Colours** run cool to hot, from ice blue (`rest`) to orange-red (`an`), and are the same in
  every mode so a band is recognisable at a glance.
- **Defaults are editable.** A new profile picks a starting 2k time (beginner 9:00, fit 8:00,
  strong 7:00); the band boundaries follow from it. Either the 2k time or any boundary can then be
  edited. A calibration row (#7) will later set the 2k time from a real test.

## Structure

A **workout** has a name, a mode (free row, Tux Swim, video, ...) and a list of **pieces**:

- **Goal**: a time, distance or calories, or open-ended.
- **Target**: a band, optionally with a stroke-rate range.
- **Rest after**: a fixed time, until ready (start the next piece when you like), or none. Rest
  can be a full stop or easy rowing.
- **Tag**: warm-up, work or cool-down, which the overlay shows differently.
- **Open top**: rowing above the target band counts as in it, so the band is a floor to stay
  over. Written with a `+` (`Chase+`). Hard pieces in interval formats are open-topped; steady
  rows, warm-ups and cool-downs aren't, since going over defeats their point.

**Repeats** group pieces into sets. Compact notation:

```
4 × (500m @ surge+, 1:00 rest)
30:00 @ ut1 r20–22
warm-up 5:00 @ ut2; 8 × (1:00 @ an, 1:00 rest); cool-down 5:00 @ ut2
```

## Feedback

- **Time in band**: the share of each piece, and of the whole workout, spent in the target band
  (and stroke-rate range, if set). Shown live and at the end.
- **Judging the band** (`Effort`): single strokes vary about 12%, too much to hold a band by, so
  the band is judged on power averaged over the profile's smoothing (3–30 s). You're in once the
  average is inside the band's edges, where the meter shows it, and stay in until it's 3% of 2k
  power past one; time in band, the meter and the battery all use this one judgement. Getting
  into a band (a new one, or with the battery flat) the average follows over 3 s instead, until
  it's been in the band a second with your stroke-by-stroke power near it, so it glides rather
  than leaps and overshooting doesn't count as arriving. While your power is inside the band but
  the average hasn't caught up (into a new band, or back after a dip), you count as in it, for
  the battery and time in band; just outside never counts. A flat battery recovers after a
  second of your power back in the band. Between pieces, where nothing is judged, the average
  follows over 1 s, so it settles in a rest. Paused, the average and the battery hold still. Time out of the band drains a battery (5 s from
  full by default, the profile's grace setting, refilling at half that rate in it), shown as the
  target band greying out; each game decides what a flat battery costs.
- **The power meter** (`PowerMeter`) is the same in every game: the band ladder, your judged
  average and a pointer for each stroke, the target band (with an open top, it and every band
  above it outlined together), and the next band dashed once it's 10 s away or less. Between
  pieces the ladder greys out, all but the band coming up. Other
  platforms judge loosely too: Ergatta asks for 60–80% of an interval in zone, and Garmin and
  Zwift show 3 s power rather than instant.
- No pass/fail threshold and no stretching pieces until a target is met. Scores or stars are up
  to individual game modes.

## Formats

You pick a length (5, 10, 15, 20, 30, 45 or 60 minutes), then a **format**, which builds a
workout to fill it (`model/Formats.kt`). The warm-up is 15% of the time and the cool-down 10%,
each between 2 and 5 minutes (cool-down from 1), and none under 10 minutes. The main set fills
what's left, and any time it leaves over goes into the warm-up, so timed workouts come out exact.
Distance formats estimate piece times from the profile's 2k pace. A format too long for a length
isn't offered at it.

| Format | Main set | From |
|---|---|---|
| Just row | the whole time, no target | 5 |
| Recovery | the whole time in UT2, no warm-up | 5 |
| Steady | UT1, rate 19–21 | 5 |
| Power tens | UT1, rate 19–21, with 0:20 in AN (about ten strokes) every 4:00 | 10 |
| Rate steps | four equal blocks UT2 → UT1 → AT → TR at rate 18–20 → 24–26, no warm-up | 10 |
| Waves | 2:00 AT+ / 2:00 UT1, no stopping | 10 |
| Threshold | AT+ blocks of a quarter of the time (3–8 min), 1:00 rest | 15 |
| Surges | 1:00 TR+ / 1:00 rest | 5 |
| Sprints | 0:20 AN / 0:40 rest | 5 |
| Pyramid | rungs 1-2-…-k-…-2-1 units of TR+, rest half the rung | 10 |
| 500m repeats | 500m TR+, 1:30 rest | 15 |

These follow common erg sessions: steady state, power strokes in a steady row, rate ladders,
alternating ("castle") rows, threshold pieces, short intervals (Concept2's 20 s on / 40 s off),
pyramids and 500m repeats. The 2k test isn't a workout; calibrating a profile's 2k time will be
its own feature on the profile page (issue #7).

## Sources

- Concept2 workout types and variable intervals:
  <https://www.concept2.nl/en/service/monitors/pm5/how-to-use/understanding-workout-types>,
  <https://www.concept2.com/products/setting-variable-interval-workout>
- Peloton Row pace targets: <https://www.pelobuddy.com/ten-pace-target-levels-row/>
- Erg sessions: <https://www.concept2.com/blog/exercise-snacks-5-efficient-workouts-in-15-minutes-or-less>,
  <https://www.concept2.com/node/10828>,
  <https://trainingpeaks.com/blog/training-alternatives-rowing-ergometer-training-for-endurance-athletes>
- Training bands: <https://plus.britishrowing.org/wp-content/uploads/2023/01/GBRowingTeam_TrainingMatrix.pdf>,
  <https://getwatta.pages.dev/calculators/training-pace-calculator>,
  <https://www.threeriversrowing.org/post/science-and-secrets-pt-2-how-to-set-your-training-zones>
