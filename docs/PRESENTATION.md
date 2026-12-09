# Presentation Outline

Presentation outline for the final demo: 12 slides, around 15 minutes including a live demo. Every claim below points to the doc that backs it.

## Timing

| Part | Slides | Minutes | Speaker |
|---|---|---|---|
| Problem and requirements | 1-3 | 3 | _Benjamin_ |
| Object-oriented design | 4-7 | 5 | _Hudson_ |
| Live demo (GUI, then API) | 8-9 | 4 | _Hudson_ |
| Testing and results | 10-11 | 2 | _Jay and Benjamin_ |
| Lessons learned, questions | 12 | 1 + Q&A | _Hudson, Jay, and Benjamin_ |

## Slides

**1. Title.** Computerized Bonsai Garden: CSEN 275, team names (Hudson Strauss, Benjamin Castillo, Jay Im), repo link (github.com/Hstrauss1/gitgarden). Background: the garden screenshot (`docs/images/garden-overview.png`).

**2. The problem.** A garden that keeps 40 plants of six types alive through weather, seasons and pests with as little human help as possible. It must log every event, run unattended for 24+ hours, and expose an API a grading script can drive without the GUI. Source: ANALYSIS.md section 1.

**3. Requirements and research.**
- Functional and non-functional requirements (F1-F33, NF1-NF12), use cases UC1-UC28, user stories. One sample of each, not the whole list.
- Where the numbers came from: Bonsai Empire and UC IPM sources (ANALYSIS.md 9.1), gardener interviews with Sue and Luis (9.3), and our technical consultation with Gemini Hydrogen (9.4).
- Six plant types: four bonsai trees plus the non-tree Rose and Tomato, each with its own water need, weak spots and parasites.

**4. Architecture.** One diagram: the model (`Garden`, `Plot`, `Species`, modules, sensors) in the middle, with two drivers: the JavaFX GUI (`GardenController`, FXML) and the scripted API (`garden.api`). The model has no JavaFX, which is what lets the API run on a plain JDK. Source: UML.md class diagrams.

**5. OO concepts in the design** (Booch's elements of the object model):
- **Abstraction:** `GardenModule`, `Sensor`, `Bug`, `Pest`, `Wildlife`.
- **Encapsulation:** a `Plot` owns its moisture and health; modules change them only through methods like `setSprinkler` and `water`.
- **Hierarchy:** modules extend `GardenModule`; insects and intruders extend `Bug` (polymorphic `update` and `draw`).
- **Modularity:** model, GUI and API packages; the API compiles with only `java.base`.

**6. Design patterns.**
- **Template method:** `GardenModule.update()` is final and calls the subclass's `run()`.
- **Facade:** `GardenSimulationAPI` hides the whole simulation behind six methods.
- **Strategy-like sensors:** modules read the world only through the `Sensor` interface.
- Show the modules-and-sensors class diagram.

**7. Robustness.** Every module, plot, frame and API call is guarded with `try/catch`; caught errors are logged at ERROR level and the garden keeps going. The log rotates at 20 MB. Show the frame-loop activity diagram.

**8. Demo: the GUI** (about 2 minutes):
1. The garden at 1x: trees, roses and tomatoes, sprinklers switching on.
2. Speed up to 64x and force a drought; sprinklers keep up.
3. Untick the Watering module; plants wilt, and the log shows WARN then ALERT.
4. Trigger the Ghost Rider and put out a fire by clicking.
5. Open the Log tab, filter by ALERT.

**9. Demo: the API** (about 2 minutes):
1. Run `ApiDemo` with short days (`-Dgarden.dayMillis=5000`).
2. Show `getPlants()` output: six types, water needs, parasites.
3. Show `log.txt` filling up, then the `getState()` report.

**10. Testing.**
- 75 JUnit tests (TESTING.md section 1), including tests that switch a module off and check that plants then suffer.
- The balance check: 1,000 random 24-day runs per healing rate, all plants alive (0 of 1,000 runs with a death).
- Two continuous 24-hour real-time API runs (0 errors, 40/40 alive) and multi-year 256x GUI endurance runs (0 errors recovered).

**11. Results.** A small table: with modules on, 0 deaths in the random runs; with each module off, the plants die of the threat it handles. The point to make: survival comes from the modules, not from hard-coding.

**12. Lessons learned and future work.**
- Keeping the model free of JavaFX early would have saved the late refactor for the API.
- Two parallel versions of the API were built at once; agree on one branch before splitting work.
- Future work: integrate real hardware moisture/temperature sensors and expand automated UI testing.

## Backup slides

- The full use case diagram (UML.md section 1).
- The plot state diagram (UML.md section 9).
- The API's day sequence diagram (UML.md section 14).
- The rubric checklist, item by item.

## Before presenting

- Rehearse the demo on the presenting laptop with the Liberica "Full" JDK installed (see the install steps in the user manual).
- Have a screen recording of the demo ready in case the live one fails.
- Confirm speaker assignments in the Timing table above.