# Testing and Verification

This document covers how the backend and GUI were checked:

1. **Unit tests:** JUnit 5 tests of the model and the Garden Simulation API.
2. **Real-time & accelerated API runs:** the API driven by a script for 24 real hours (and accelerated 6-species verification runs), the way the graders will test it.
3. **Balance check:** thousands of simulated 24-day runs to tune healing and damage.
4. **GUI endurance run:** an 8-hour continuous real-time run at `256x` speed.

How to run the API and read `log.txt` is in [API.md](API.md) and [LOG_GUIDE.md](LOG_GUIDE.md).

---

## 1. Unit tests

```bash
scripts/test.sh
```

The script builds the whole project and runs all **75 tests**. It also compiles the API with only the plain JDK visible, so if the model or the API ever starts to depend on JavaFX, the build fails. (The API document asks for a standalone implementation.)

| Test class | Tests | What it checks |
|---|---|---|
| `GardenConfigTest` | 12 | Config parsing:<br>• the format from the API document;<br>• loose plant names (`"cherry"`, `"Japanese-Maple"`);<br>• whitespace and key order;<br>• duplicate entries are added together;<br>• bad entries are skipped with a warning, and huge amounts are capped;<br>• every variety and at least 10 plants are always planted;<br>• a missing or broken file falls back to the defaults. |
| `SpeciesTest` | 7 | `Species.fromName`:<br>• display and enum names, ignoring case, spaces, `-` and `_`;<br>• unknown names give `null`.<br>Parasite matching:<br>• ignores case, plurals and spacing;<br>• never matches another species' parasite or part of a name;<br>• the parasite list can't be changed from outside. |
| `PlotTest` | 17 | Damage:<br>• each kind of damage: drought (5/s), wind, frost, heat stress above 40°C, root rot, parasites;<br>• the biggest damage is named as the cause.<br>Healing:<br>• 2 health/s, which is 20% a day;<br>• never above 100;<br>• **no healing while anything still hurts the plant**;<br>• the healing rate can be changed for API runs.<br>Death:<br>• a plant dies at 0 and remembers why;<br>• a dead plant neither heals nor takes damage. |
| `WateringSystemTest` | 9 | On/off switching:<br>• the sprinkler turns on below 30%, stays off in the middle band, and stays on until 90%, so it doesn't flicker;<br>• a closed pipe or a dead tree keeps it off;<br>• switching the module off stops every sprinkler.<br>Also: water use is counted, and a running sprinkler wets the soil. |
| `GardenSimulationAPITest` | 22 | Each rule in the API document, on a fake clock (one day = 1 second):<br>• the config and relative paths;<br>• day length;<br>• health carrying over from day to day;<br>• rain sized by each plant's water need, resetting after one day;<br>• temperature resetting at day end;<br>• the shade cloth;<br>• parasites infesting only vulnerable plants;<br>• a general name like `"insects"` infesting every living plant with a parasite from its own list, and pest control clearing it with no deaths;<br>• a really unknown name (`"locusts"`) infesting nothing;<br>• **pest control never healing**;<br>• dead types leaving `getPlants()`;<br>• calls before `initializeGarden()`;<br>• bad input logged instead of thrown;<br>• the example script's names `parasites()` and `getStatus()`;<br>• a full random run with no errors. |
| `PlantNeedsTest` | 8 | A plant's own needs:<br>• planting without choices uses the type's needs;<br>• chosen needs are trimmed, kept within 1-100 mm and can't be changed from outside;<br>• a plant set to twice its type's water need dries twice as fast.<br>GUI parasite outbreaks:<br>• only a plant's own parasites infest it, building up to twice a fresh infestation;<br>• an infestation eats 3 health/s;<br>• 4 leaf sprays clear it without healing, and the plant heals afterwards;<br>• an outbreak infests only vulnerable living plants;<br>• with pest control on the plant survives, with it off the infestation kills it. |

Two tests switch a module off on purpose and check that plants then suffer:
- `untreatedParasitesKillAndDeadTypesLeaveGetPlants`: with pest control off, an infestation kills its plants.
- `withoutClimateControlA105DegreeDayHurtsMaples`: with climate control off, a 105°F day hurts the maples.

This is our evidence that survival comes from the modules and is not hard-coded.

---

## 2. API runs (24 real hours & 6-species verification)

`ApiDemo` copies the example script in the API document. (It was called `GardenSimulator` during the runs below, and was renamed so it can't clash with a grader's script of that name.)
1. It calls `initializeGarden()` and `getPlants()`.
2. Every simulated day (one real hour by default) it makes one or two random calls:
   - rain, from 0 up to twice a plant's daily water need;
   - a temperature from 40 to 120°F;
   - or a parasite picked from `getPlants()`.
3. After 24 days it calls `getState()`.

```bash
java -cp out ApiDemo 24 3600000 <seed>
```

A run passes when:
- `log.txt` has no `| ERROR` lines;
- there are 24 `END_OF_DAY` lines, each spaced one day apart;
- the final `getState()` report matches the log.

The Mac was kept awake with `caffeinate`, and its power log (`pmset -g log`) was checked afterwards to confirm the 24-hour runs were continuous.

| Run | Code | Result | Continuous? |
|---|---|---|---|
| Nov 17-18 | `831342e` | 0 errors, 40/40 alive | **No.** The Mac went to sleep with the lid closed and was awake for only about 7 of the 24 hours. Not counted. |
| **Nov 20-21** (seed 1120) | `831342e` | **0 errors, 24 days, 40/40 alive, 33 warnings, 0 alerts** | **Yes.** No sleep in the power log; days ended exactly an hour apart. |
| Nov 22-23 | `jay-api` | 0 errors, 24 days, 40/40 alive, 31 warnings, 0 alerts | **No.** The Mac slept 243 times, and some days ended up to 28 minutes late. Every call still landed on the right day, because the API catches up with the clock. |
| **Nov 23-24** (seed 1123) | `0f80f70` | **0 errors, 24 days, 40/40 alive, 24 warnings, 0 alerts** | **Yes.** No sleep in the power log; days ended exactly an hour apart. |
| **Dec 8** (4-hour, 6-species) | final | **0 errors, 24 days, 40/40 alive, 24 warnings, 0 alerts** | **Yes.** 10 min/day (`600.0 s`) across all 6 species (`7 Juniper, 7 Cherry Blossom, 7 Japanese Maple, 7 Pine, 6 Rose, 6 Tomato`). |

### The Nov 20-21 24-hour run

The script's calls hurt every species, and the modules responded each time:

| Species | Final health | Lowest during the run | When and why |
|---|---|---|---|
| Juniper | 100% | 87% | day 13, scale insects |
| Cherry Blossom | 100% | 79% | day 22, spider mites |
| Japanese Maple | 100% | 80% | day 21, heat stress (the script set 115°F; the shade cloth went up, but the beds still passed 40°C) |
| Pine | 100% | 76% | day 16, root rot after heavy rain |

Over the 24 days:
- the drains opened 370 times;
- pest control found and cleared 270 infestations with 1,140 sprays;
- the sprinklers used 1,306 L.

### The Dec 8 4-hour 6-species run

A continuous 4-hour run (`03:06:46` to `07:06:47`, `dayMillis = 600000`) tested the full 6-species configuration (`7 Juniper, 7 Cherry Blossom, 7 Japanese Maple, 7 Pine, 6 Rose, 6 Tomato`) against heatwaves up to `115°F`, heavy rainstorms up to `59 mm/day`, and species-specific parasite outbreaks (`hornworms`, `aphids`, `whiteflies`, `scale insects`, `caterpillars`, `spider mites`):

| Species | Final health | Lowest during the run | When and why |
|---|---|---|---|
| Juniper (7/7) | 100% | 94% | day 5, scale insects infestation |
| Cherry Blossom (7/7) | 100% | 85% | day 1, heat stress (`115°F`) |
| Japanese Maple (7/7) | 100% | 80% | day 1, heat stress (`115°F`) |
| Pine (7/7) | 89% | 88% | day 24, root rot after `42 mm` rain |
| Rose (6/6) | 100% | 87% | day 19, aphids infestation |
| Tomato (6/6) | 100% | 88% | day 2, hornworms infestation |

Over the 24 simulated days:
- `0` errors and `0` alerts (all `40/40` plants survived);
- the drains opened `353` times (`31` open at end of day 24);
- pest control cleared `226` infestations with `930` sprays;
- the sprinklers used `1,020 L`.

---

## 3. Balance check

```bash
java -cp out:out-test garden.api.BalanceCheck 1000 20 8
```

This plays 1,000 random 24-day runs for each healing rate on a fake clock, with events like the graders' script, and takes about 12 seconds. The numbers below are for the final garden: 40 plants of six types.

| Healing per day | Plants alive | Avg final health | Plants below 100% | Plants below 90% | Lowest final | Lowest ever | Runs with a death |
|---|---|---|---|---|---|---|---|
| **20% (current)** | 100% | 99.0% | 9.4% | 3.7% | 40% | 27% | 0 of 1000 |
| 8% | 100% | 97.7% | 35.1% | 8.6% | 38% | 10% | 0 of 1000 |

At 20% a day, almost all damage from the first ~20 days has healed by day 24, so the final state can look as if nothing happened. We handle that in the report instead: `getState()` lists each plant's **lowest health during the run, with the day and the cause**.

Slowing healing to 8% a day for API runs only would leave more damage visible at the end, with still no deaths. Slower healing is not used in the GUI, because there it let cherry trees die in windstorms.

**Decision:** Keep the default **20% healing per day** (`Plot.RECOVERY = 2.0` health/s) across both the GUI and API so behavior remains unified, while exposing historical damage via `getState()`'s lowest-health tracking.

The balance check also fixed a real problem during development. Pines died of root rot in 17% of random runs, for two reasons:
- rain arrived all at once;
- the soil couldn't dry during a rainy day.

Spreading the rain over the day brought that to 9%. Adding the Drainage module brought it to 0.

### Daily `parasites("insects")`

The API document's example script calls `parasites("insects")`. That name matches no single parasite, so every living plant gets the first parasite on its own list, which hits all 40 plants at once. A grader could make that call every day, so we checked it separately on the fake clock, 1,000 runs per scenario, at 20% healing a day:

| Scenario | Runs with a death | Lowest health ever |
|---|---|---|
| 1-2 random calls a day, every parasite call being `"insects"` | 0 of 1000 | 21% |
| `"insects"` every day, nothing else | 0 of 1000 | 94% |
| `"insects"` every day plus one random rain or temperature, like day 2 of the example script | 0 of 1000 | 3% |
| *For comparison:* a named parasite every day plus 1-2 more random calls (3 calls a day) | 3 of 1000 | 0% |
| `"insects"` every day plus 1-2 more random calls, including named parasites (3 calls a day) | 33 of 1000 | 0% |
| `"insects"` and 120°F every day | 1000 of 1000 | 0% |

With the one or two calls a day that the API document describes, nothing dies. The garden starts losing plants only under three calls a day, which loses a few even with named parasites, or under the hottest possible day every day. We think that is the honest result: the garden is not hard-coded to survive, and the worst cases kill it.

---

## 4. GUI endurance run (8 real hours at 256x speed)

To verify long-term UI stability, memory safety, and automated subsystem coordination under heavy accelerated load, the JavaFX application (`garden.GardenApp`) was left running continuously unattended for **8 real hours (9:00 AM – 5:00 PM)** at **`256x`** simulation speed with all four automated modules enabled (`Watering`, `Heating`, `Pest control`, and `Auto-replanting`).

### Recorded metrics at Year 874 (Autumn · Month 8, Day 25 · 16:30)

| Metric | Value | Notes |
|---|---|---|
| **Simulated time elapsed** | **Year 874** (Month 8, Day 25) | Over 873 full simulated years (`314,545` simulated days) |
| **Alive** | **40 / 40** | Zero empty beds (`Empty: 0`) and zero dead trees (`Dead: 0`) |
| **Wilting** | **0** | Automated watering kept average soil moisture at `61%` |
| **Errors recovered** | **0** | Zero unhandled or caught runtime exceptions across ~8 hours |
| **Harvested** | **2,620,173** | Continuous planting, growth, and auto-harvest cycles |
| **Trees died / replaced** | **17** | Rare intruder/pest losses cleared and replanted automatically |
| **Cockroaches killed** | **4,471** | Automated pest control tank refilled and sprayed continuously |
| **Water used** | **26,752,709 L** | Sensor-driven hysteresis sprinklers across all 5 pipe rows |
| **Heating energy used** | **9,770,960.7 kWh** | Seasonal winter frost protection across 873 winters |

---

## 5. Verification scope and limitations

- **GUI verification:** The JavaFX UI has no automated JUnit suite (to keep the core test suite runnable on a plain JDK without a display server) and was verified interactively by hand across all controls, rare events, and module toggles. Its Log tab was also checked by a standalone harness that opened the real window, confirmed live entry population, and closed cleanly.
- **Long-duration stability:** Continuous 24-hour real-time stability was verified on the API (`Nov 20–21` and `Nov 23–24`, 0 errors) alongside the 4-hour 6-species run (`Dec 8`, 0 errors), while GUI endurance was verified over an 8-hour unattended run (9:00 AM – 5:00 PM) at `256x` speed reaching Year 874 with `Errors recovered: 0`.