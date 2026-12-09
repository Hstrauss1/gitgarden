# Computerized Bonsai Garden (JavaFX + FXML)

CSEN 275 garden project. A Stardew Valley-style farm of 40 small plots. Each plot grows a tree with a Java port of
**cbonsai**'s recursive branching algorithm, drawn as coloured ASCII on a `Canvas`.
Keep your bonsai alive through droughts, storms and cockroaches, across days, months and years.

## Documentation

- **User Manual:** [docs/USER_MANUAL.md](docs/USER_MANUAL.md) (also available in-app via the **Help** button)
- **Garden Simulation API:** [docs/API.md](docs/API.md) (no-GUI scripted interface that logs to `log.txt`)
- **Log Guide:** [docs/LOG_GUIDE.md](docs/LOG_GUIDE.md) (GUI log and API `log.txt` formats, levels, and search examples)
- **Requirements & Object-Oriented Analysis:** [docs/ANALYSIS.md](docs/ANALYSIS.md) (use cases, user stories, scenarios, traceability, gardener interviews, and horticultural sources)
- **UML Diagrams:** [docs/UML.md](docs/UML.md) (use case, class, state, sequence, and activity diagrams)
- **Testing & Verification:** [docs/TESTING.md](docs/TESTING.md) (75 JUnit 5 tests, 24-hour real-time API runs, 1,000-run balance checks, and 8-hour `256x` GUI endurance run)
- **Presentation Outline:** [docs/PRESENTATION.md](docs/PRESENTATION.md) (12-slide demo and architecture walkthrough)

## Playing

| Do this | What happens |
|---|---|
| Click a plot | Water it (+35% moisture) |
| Click a grown tree (gold star) | Harvest it; a new one is planted (grown trees also auto-harvest after 10 s) |
| Click a cockroach | Stomp it before it eats your tree |
| Click a dead tree 3 times | Chop it down, leaving a stump |
| Click an empty bed (stump with a green +) | Choose what to plant (any of the six types) and set its water need and parasites |
| Click a spigot | Shut off (or turn on) that row's overhead pipe |
| Change weather menu | Start rain, a drought or a windstorm right now |
| Trigger event menu | Bring in a Ghost Rider (sets a row of trees on fire) or a Hulk (smashes trees), or start a parasite outbreak |
| Click a burning tree | Throw water on it and put the fire out |
| Click the Hulk 5 times | Calm him down so he leaves early |
| Speed | 1x up to 256x (a full year in about 14 seconds) |

Hover a plot for its species, traits, moisture, health and age. A health bar appears on a bed's
front edge once its tree is hurt. Trees lose health from dry soil, cockroaches, parasite infestations, wind, frost and (for pines, roses, and tomatoes)
waterlogged roots; at 0 they die. The auto-replanting module clears a tree that has been dead for a day,
or you can chop and replant it sooner yourself.

## Automated modules

Four standalone modules (each a `GardenModule` subclass) run every simulation step. Each has a card in the
**Systems** tab with a checkbox to switch it off. Nothing is hardcoded to keep the garden alive: switch the
modules off and the trees die of drought, frost and pests.

| Module | Sensor | What it does |
|---|---|---|
| `WateringSystem` | `MoistureSensor` per bed | Sprinkler on below 30% soil moisture, off at 90%; a closed spigot overrides it |
| `HeatingSystem` | `TemperatureSensor` | Bed heating cables on below 3°C, off above 6°C (+8°C to the beds); they glow orange |
| `PestControlSystem` | `PestSensor`, leaf sensors | Confirms a feeding cockroach for 2 s, then sprays it (15% of a slowly refilling tank); finds parasite infestations after 1 s and leaf-sprays them until they're gone (never heals) |
| `ReplantingSystem` | plot states | Chops trees dead for a day, replants beds empty for half a day |

*(In the headless Garden Simulation API, `WateringSystem` runs alongside `Drainage`, `ClimateControl`, and `ParasiteControl`; see [docs/API.md](docs/API.md).)*

## The log

`GardenLog` records every event (weather, sensors, sprinklers, heaters, pests, deaths, harvests, every user
click, and a daily report) in the **Log** tab (filter by category or level, and search) and in
`logs/garden_<start time>.log` (rotating into 20 MB parts). See [docs/LOG_GUIDE.md](docs/LOG_GUIDE.md).

## Robustness

Each module, each plot's update, each plot's drawing and each whole frame runs inside its own `try/catch`.
A problem is logged as `ERROR` with its stack trace and counted in the status bar, and the garden carries on.
There is also a default uncaught-exception handler. An unattended 8-hour GUI endurance run at `256x` speed
(reaching simulated **Year 874** with over 2.62 million harvests; at 1x a simulated year takes one real hour)
finished with `0` errors recovered and `40/40` plants alive (`0` wilting, `0` dead) with the modules on.
Conversely, with the modules switched off, all 40 trees die within a few simulated days/years.

**Life** sets tree size and **Multiplier** sets how often it branches, just like `cbonsai -L` and `-M`.

### Time, seasons and weather

One day is 10 simulated seconds; a month is 30 days and a year is 12 months.
Months 1-3 are spring, 4-6 summer, 7-9 autumn and 10-12 winter.

| Season | Weather odds | Growth | Soil drying | Cockroaches |
|---|---|---|---|---|
| Spring | Mostly rain | 115% | 90% | normal |
| Summer | Mostly drought | 100% | 125% | 160% |
| Autumn | Mostly wind | 85% | 100% | normal |
| Winter | Wind or rain, no drought | 45% | 60% | 30% |

| Species | Water (mm/day) | Drought | Windstorm | Rain | Frost (bed below 0°C) | Parasites |
|---|---|---|---|---|---|---|
| Juniper | 10 | Hardy: soil dries at half speed | -1 health/s | normal | -0.3 health/s | spider mites, scale insects |
| Cherry Blossom | 20 | normal | Fragile: -2.5 health/s | Grows 80% faster | -2.5 health/s | aphids, caterpillars, spider mites |
| Japanese Maple | 25 | Thirsty: soil dries 1.7x faster | -2 health/s | Grows 20% faster | -1.5 health/s | aphids, scale insects |
| Pine | 15 | normal | Wind-proof | Roots rot (-1.5 health/s) when soil is over 95% wet | immune | pine beetles, aphids |
| Rose (shrub) | 20 | Dries 1.3x faster | -1.5 health/s | Roots rot slowly (-0.3 health/s) | -1 health/s | aphids, spider mites, japanese beetles |
| Tomato (vegetable) | 30 | Thirsty: dries 1.6x faster | -2 health/s | Grows 30% faster; roots rot slowly (-0.3 health/s) | Tender: -3 health/s | hornworms, whiteflies, aphids |

Rose and Tomato are the two non-tree plants. The same generator grows them with a much shorter life, so they come out as low bushes with green stems and pink flowers or red fruit.

## How it works

| Class | Role |
|---|---|
| `BonsaiGenerator` | cbonsai's `branch()` / `setDeltas()` / `chooseString()`: weighted dice rolls pick each step's `dx, dy`; branches spawn trunk splits, left/right shoots, and leafy `DYING`/`DEAD` sprays as their life runs out. |
| `Plot` | One plot: tree glyphs, soil moisture, health, the plant's own needs (water a day, parasites) and any infestation, and the simulation step (drying, sprinklers, growth, damage from drought, wind, rot and parasites, dying, chopping, empty beds). |
| `Species` | Juniper, Cherry Blossom, Japanese Maple, Pine, plus the non-tree Rose and Tomato: leaf characters, colours, life/multiplier tweaks, weather reactions, water needs and parasites. |
| `GameClock` | Turns simulated seconds into hours, days, months, seasons and years; each `Season` changes weather odds, growth, drying and pests. |
| `Weather` / `WeatherSystem` | Clear, drought, rain and windstorm, and the random event roller (odds set by the season). |
| `WeatherView` | Draws rain streaks, drought haze and sun glow, wind gusts and blowing leaves, season tints and night over the whole lawn. |
| `Bug` | Base class for anything that moves on the field: smooth steering plus shared drawing helpers. |
| `Ladybug`, `Bee`, `Cockroach` | Ladybugs drift around; bees visit leafy trees and pollinate them (faster growth); cockroaches sneak in under the nearest fence, eat a tree's health, and must be stomped. |
| `GhostRider`, `Hulk` | Rare events: a pixel-art biker who rides along a row setting trees on fire, and a pixel-art brute who smashes trees until he is calmed down. |
| `PixelSprite` | Draws pixel art written as rows of characters, mirrored for the other direction. |
| `Critters` | Owns every bug and splat, spawns cockroaches, handles stomping, and answers bugs' questions about the field. |
| `Pest`, `Wildlife` | The model's view of the creatures: who is eating which tree, and how to spray one. `Cockroach` and `Critters` implement them, so the model and the API need no JavaFX. |
| `Pipe` | One overhead pipe per row of plots, with an open/closed valve. A closed pipe can't water its plots. |
| `Irrigation` | Draws the metal pipes across the field (through the fence on both sides), couplings, nozzles, and the falling spray. |
| `Spigot` | The chrome cross-handle tap on each pipe. Click to turn it a quarter turn: blue cap = open, red cap = shut off. |
| `GrassTexture` | Draws a small seamless tile of grass tufts (2-3 blades each) and repeats it as the lawn and field background. |
| `Garden` | The model: plots, pipes, clock, weather and modules; `step()` advances everything, each part guarded by `try/catch`; air temperature; daily reports. |
| `GardenModule` | Base class of the four automated modules: name, description, on/off, `run()` and a status line. |
| `WateringSystem`, `HeatingSystem`, `PestControlSystem`, `ReplantingSystem` | The automated modules (see above). |
| `Sensor`, `MoistureSensor`, `TemperatureSensor`, `PestSensor` | Noisy sensor readings that the modules act on. |
| `GardenLog` | The event log: file plus in-memory list, levels, categories, rotation at 20 MB; never throws. |
| `HelpWindow` + `help.md` | The in-app user manual. |
| `PlantDialog` | The window that opens on an empty bed: pick the plant type and set its water need and parasites. |
| `GardenController` + `garden.fxml` | Main window, toolbar, calendar/weather bar, the Systems and Log sidebar, and the `AnimationTimer` loop (sub-stepped so high speeds stay accurate). |
| `PlotController` + `plot.fxml` | One plot, loaded once per plot: a trapezoid soil bed with the tree standing out of it; soil colour shows moisture, leaves brown and fall as health drops, trees sway in wind, shake when chopped, and leave a stump. |
| `GardenSimulationAPI`, `ApiGarden`, `ApiLog`, `GardenConfig` | Headless scripted simulation API, config loader (`garden-config.json`), and `log.txt` writer; compiles and runs on a plain JDK 21 without JavaFX. |

## Running and testing

You need **Java 21 with JavaFX 21** for the GUI (or any plain **JDK 21** for the headless API and test suite). Step-by-step instructions for macOS, Linux, Windows and IntelliJ are in
the user manual, under [Installing and running](docs/USER_MANUAL.md#installing-and-running).

### GUI Application (with a JDK that includes JavaFX)

```bash
mkdir -p out/garden && cp src/garden/*.fxml src/garden/*.css src/garden/*.md out/garden/
javac -d out $(find src -name '*.java')
java -cp out garden.GardenApp
```

In IntelliJ: set the project SDK to a JDK 21 that includes JavaFX (such as BellSoft Liberica JDK 21 "Full" or Azul Zulu 21 "JDK FX"), mark `src` as a Sources Root, and run `garden.GardenApp`. No extra VM options are needed with such a JDK.

### Unit Tests & API Simulation (plain JDK 21, no JavaFX required)

```bash
scripts/test.sh                # compiles the standalone API + model and runs all 75 JUnit 5 tests
java -cp out ApiDemo 24 5000   # runs a 24-day API demo (5 seconds per simulated day) and writes log.txt
```

## References

- **cbonsai** by John Allbritten, https://gitlab.com/jallbrit/cbonsai (GPL-3.0). `BonsaiGenerator` is a Java
  port of its tree-growing algorithm (`branch`, `setDeltas`, `chooseString`).
- JavaFX 21 (OpenJFX) API documentation, https://openjfx.io/javadoc/21/.
- **Bonsai Empire** care guides (outdoor bonsai, juniper, pine, Japanese maple, cherry, overwintering), https://www.bonsaiempire.com/.
- **UC IPM** (University of California Agriculture and Natural Resources) Pest Notes & home garden guides (aphids, spider mites, roses, whiteflies, tomatoes, hornworms), https://ipm.ucanr.edu/.
- Domain practitioner interviews with **Sue Ivy** (46-year gardener, Pleasanton, CA) and **Luis Lopez** (SCU Facilities Landscaper), documented in [docs/ANALYSIS.md](docs/ANALYSIS.md#93-gardener-interviews-sue-ivy--luis-lopez).
- Horticultural and simulation threshold baselines were cross-checked via a structured technical consultation with **Gemini Hydrogen** (documented in [docs/ANALYSIS.md](docs/ANALYSIS.md#94-reference-consultation-gemini-hydrogen-horticultural--simulation-parameter-check)).
- Parts of this project were developed with AI coding assistance in accordance with course guidelines.

## License

Copyright (C) 2026 Hudson Strauss and the CSEN 275 team.

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. It is distributed WITHOUT ANY WARRANTY; see
[LICENSE](LICENSE) for the full terms.

The project is GPL-3.0 because `BonsaiGenerator` is a port of cbonsai, which is GPL-3.0 licensed.