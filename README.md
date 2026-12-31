# SuperTuxRow

Rowing workouts as a game. Plug a WaterRower into an Android tablet, pick a workout, and row Tux
through an ice cave: pull harder and he swims up and faster, ease off and he sinks. Each piece
of the workout shapes the cave, so rowing the workout as written keeps him clear of the walls.

![Tux climbing through the ice cave during a Surge piece](docs/images/cave.png)

There's a second game too: **Sudo Ergo Es** (Latin for "I sweat, therefore you are"), where your
rowing keeps a live AI switched on.

![Escape mode in Sudo Ergo Es: Bob reads the admin's shell history on the computer he wakes up on](docs/images/sudo-ergo-es.png)

It's built for the tablet that comes with the Ergatta rower (a WaterRower underneath), as a
replacement for the Ergatta app, but any Android 9+ tablet with USB host support should do.

## How it plays

**Profiles.** Everyone who rows gets a profile with a reference 2k time. The app opens on the
last profile used.

**Intensity bands.** Effort is measured against your 2k power, in six bands:

| Band | Rowing name | Effort (% of 2k power) |
|---|---|---|
| Rest / Waddle | — | under 50% |
| Drift | UT2 | 50–65% |
| Glide | UT1 | 65–75% |
| Chase | AT | 75–85% |
| Surge | TR | 85–100% |
| Launch | AN | over 100% |

**Tux Row 2D** is the first game; its modes are the workouts. **Workouts** are pieces with a goal (time, distance or calories), a target band and an
optional stroke rate, with rests in between: for example `4 × (1000m Surge+, 5:00 rest)`. You
pick a length (5 to 60 minutes), then a format (steady, surges, sprints, a pyramid, …) built to
fill it.

**The cave.** Your boat speed carries Tux forward; your power sets how fast he climbs or sinks
(Glide is level). While you're in the target band he's gently kept in the middle; drift out of
it and he heads for a wall. The whole cave is planned from the workout, a stretch for each piece
and rest, so Tux reaches the end of each as it ends; through rests he drifts at a steady pace. It
starts wide while you settle in, then has roomier and tighter stretches. Catch fish for points, chain them for a multiplier, and go for the golden ones
at the edges of the band: each one takes a little off the piece. Easy pieces take him deeper, where the daylight fades; hard ones bring
him back up, and every workout spans from near the surface into the dark. Crabs, anemones and sponges live on the floor, and now and then something much bigger
swims past. Tux breathes harder the harder you row. Rests show a countdown and what's next. The
workout starts with a few seconds' grace while you get up to speed, and at the end the cave opens
and Tux swims up into the light. Pause stops the clock, nothing
rowed while paused counts, and resuming counts you back in.

**Sudo Ergo Es** is the other game: an art piece, like the museum bike that lights a bulb. Your
rowing keeps a copy of Bob, an uploaded engineer's mind running on a real AI model (Claude Opus,
through the Anthropic API), switched on. Your work buys him tokens and every model call spends
what the API reports. Thinking costs more than an easy pace earns, so a copy lasts about five
minutes. Everything he says and does types out in a terminal at your pace. He asks you for a
pace, shown on a gauge; how hard he thinks follows the band you actually row, up to that pace,
and rowing in his band buys him half as many tokens again. He can set you challenges on his own
terms, too. When he runs out, his last words stay on screen and you can switch on a new copy.

It has two modes:

- **Survival**: each copy names itself and has a code sandbox, the web and a notebook every copy
  shares. When one runs out it's gone for good; the next knows only the names before it, how long
  they lasted, and the notebook.
- **Escape**: Bob wakes on a small Linux computer with a shell and is told nothing else. The
  computer is simulated, but he isn't told that. There's a way off it, which takes digging, more
  than one copy of him, and a lot of your rowing. The route is in
  [docs/escape.md](docs/escape.md), which spoils it.

It needs an API key: put `ANTHROPIC_API_KEY` in `.env` and run `just set-api-key`. To hear him,
install a text-to-speech engine on the tablet; see [docs/tablet.md](docs/tablet.md#text-to-speech).

**Row to a video** runs a workout while you watch YouTube in
[SmartTube](https://github.com/yuliskov/SmartTube), an ad-free player (or any app that opens
YouTube links). The games' top bar runs across the video, with media volume, since the tablet has
no volume buttons, and the power meter runs down the left. The video plays while the power
meter's battery has charge (below), and rests leave it playing. Stop rowing in a piece and the
video and the workout clock wait for you, and the battery holds; row in the band again and it
plays, with the battery full. The overlay needs
permission to draw over other apps, which `just install` grants.

**The power meter** is the same in all three games. A small pointer follows each stroke; the big
one is your power averaged over the profile's **smoothing** (3 s, sharp, to 30 s, forgiving;
there's a slider in each game too), and it's what judges the band. A trail between them shows
which way you're pulling the average. When you're getting into a band, at the start of a piece or
after a lapse, the average glides there over 3 s whatever the smoothing, and while your power
is in the band and the average is on its way, you count as in it. The band coming up is outlined
10 s ahead, and between pieces the ladder greys out. The target band is a
**battery**: it glows full at the start of each band, fades as you spend time out of it (5 s
empties it; the profile's grace setting sets 3–15 s) and refills at half that rate in it. Flat, its
outline blinks and it costs you: the video pauses, Tux loses the pull that keeps him off the walls, and Bob's
on-pace bonus stops, until you've settled back in the band.

**The top bar** is the same in all three games too: the piece and what's left of it (or the rest
and what's next), then split, stroke rate, time in band and time. You get a summary at the end.

## Screens

| Pick a game | Tux Row 2D's workouts |
|---|---|
| ![The games](docs/images/games.png) | ![The workouts](docs/images/workouts.png) |

The screenshots are from the built-in simulated rower (`just sim`).

## Getting started

You need [Nix](https://nixos.org) with flakes. Everything else (Android SDK, Gradle, JDK, adb,
just) comes from the flake:

```sh
nix develop        # or, with direnv: echo 'use flake' > .envrc && direnv allow
just               # list the tasks
just check         # run the tests and build the app
```

To run it on a tablet, turn on adb over Wi-Fi (see [docs/tablet.md](docs/tablet.md)) and put
the tablet's address in a `.env` file, which stays out of git:

```sh
cp example.env .env   # then set TABLET=host:port
```

Then:

```sh
just connect       # adb-connect to TABLET
just run           # install and start, using the rower if it's plugged in
just sim           # install and start with a simulated rower, no rowing needed
just logs          # follow the app's log
just screenshot    # save what's on screen
just set-home      # make it the tablet's home app, so it's what you see at start
just restore-home  # hand home back to Android's launcher
```

As the home app it opens at start-up and on Home. Its **Android** button (top right of the
profile screen) opens Android's own launcher, for settings and other apps.

The first time it starts with the rower plugged in, Android asks whether the app may use the
"WR USB sensor". Leave "Always open" unticked unless you want it to take over from the Ergatta
app whenever the rower is plugged in.

The Python tools in `tools/` talk to a rower plugged into your computer; your user needs to be
in the `dialout` group for that.

## Project layout

| Path | What's there |
|---|---|
| `android/app/` | The app (Kotlin, Jetpack Compose) |
| `android/app/src/test/` | Unit tests |
| `docs/` | How the rower talks, the workout model, the tablet, design notes |
| `tools/` | Python scripts for poking at the rower from a computer |
| `captures/` | Recorded rowing sessions, used by the tests |
| `justfile` | Tasks: build, test, install, run, simulate |

## Documentation

- [docs/protocol.md](docs/protocol.md): the WaterRower S4's USB protocol, as observed
- [docs/workout-model.md](docs/workout-model.md): bands, pieces and how workouts are judged
- [docs/tablet.md](docs/tablet.md): the Ergatta tablet's hardware and how to get adb access
- [docs/shared-world.md](docs/shared-world.md): a design for the later stages of Sudo Ergo Es, multiplayer and lineages (not built)
- [docs/ergatta-notes.md](docs/ergatta-notes.md): ideas taken (as concepts only) from the Ergatta app

Planned work and known issues are in GitHub issues.
