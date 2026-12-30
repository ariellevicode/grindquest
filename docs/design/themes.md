# grindquest themes: build guide

All three looks ship as themes in the app. This guide is what the code has to match.

- Drawings: `index.html` (all screens), `screens/*.png` (2x), drawn by `source/a.js` (Scoreboard), `b.js` (Day line), `c.js` (Trail).
- Assets: `assets/fonts`, `assets/trail` (pixel art at 1x, plus `palette.json`).
- **Decided:** three switchable themes. **Proposed:** Trail is the default, the choice syncs to every device, and everything else below. Change it here first when a decision changes.
- Where this guide and a drawing differ, this guide wins. The differences are listed in "Corrections to the drawings".

Phone drawings are 360 x 800, the S21's size in dp, so 1 drawing unit = 1 dp (sp for text). The PC window is 1000 x 592 dp. The watch is drawn at 260 units: multiply by screen width / 260.

## 1. How theming works

A theme is not a colour swap. The three have different layouts, so each theme supplies its own version of every screen, on top of one shared state.

| Shared by all themes | Owned by each theme |
|---|---|
| Data, goals, sync, reminder timing | Colours, type, shapes, icons |
| Screen state (one state object per screen) and actions (`log water 300 ml`, `finish set`, `skip rest`) | Layout of each screen |
| Navigation graph: Today, Workout, Food, Sleep, Settings | How the nav bar looks, and the name of the first tab (Today, Day, Trail) |
| Wording of goals, units, errors and reminders, unless section 7 names a variant | Celebration and motion |
| Number and time formatting, accessibility labels | Pictures |

Rules for the code:

1. Screens never read the database. Shared code builds the state, the theme draws it.
2. A theme never holds a goal, a calculation or a rule. If two themes would compute the same thing, it belongs in the shared core.
3. No colour, size or font is written in a screen file. They come from the theme's tokens.
4. Every action exists in all three themes. A theme may hide decoration, never a function or a number that needs action.
5. Only the active theme's fonts and pictures are loaded.
6. Tests: the same state fixture (the sample day in section 9) is rendered in every theme, on every screen, and compared with saved screenshots.

Day progress ("72% climbed") is a shared number: the plain average of today's goals, each capped at 100%. Average only the goals the app already tracks, so before food is built it uses water, steps, sleep and creatine. **To settle in the food step:** protein is probably the better measure, so the climb never rewards eating more.

## 2. Tokens every theme defines

`ground`, `surface`, `ink`, `inkMuted`, `accent`, `onAccent`, `done`, `onDone`, `track` (unfilled bar), `line`, `controlOutline`, plus text styles `hero`, `number`, `title`, `body`, `label`, plus `gutter`, `gap`, `corner`, `minTarget`.

One accent per theme. It means "progress" or "the main thing to press", nothing else. Errors use words and an outline in `ink`, not a second accent.

## 3. Scoreboard

White and vermilion. Every goal is a full-width strip that fills left to right and turns black when it's done. On PC the strips stand up and fill from the bottom.

**Colours**

| Token | Hex | Use |
|---|---|---|
| ground, surface | #ffffff | everything |
| ink, line, done | #111111 | text, 2 dp rules, buttons, finished strips |
| onDone | #ffffff | text on black |
| accent | #ff5a36 | fills, current set, watch fill, reminder |
| onAccent | #111111 | always black on vermilion (6.1:1) |
| inkMuted | #5c5c5c | on white only |
| track | #ececec | macro bars |
| controlOutline | #767676 | unticked box of a later set |
| line, light | #d0d0d0 | divider under a later set |

**Type:** Sofia Sans Extra Condensed, variable, weights 600 and 800, SIL Open Font License 1.1.

| Style | Size / weight | Used for |
|---|---|---|
| hero | 200 / 800, letter spacing -4 | water on the phone (PC 210) |
| timer | 140 / 800, -2 | rest timer |
| number | 84 / 800 | steps, sleep; 72 for calories; 98 to 106 on PC |
| title | 36 / 800 | exercise name; 30 for the screen title |
| set value | 30 / 800, current set 48 | kg and reps |
| body | 22 / 800 | labels, buttons (main button 27 to 28) |
| label | 19 / 600, never under 18 | secondary text |

**Spacing and shapes:** gutter 16. No gaps between strips, only 2 dp black rules. Corner radius 0 everywhere. No shadows inside the app. Buttons are solid black blocks: 60 high for the main one, 48 minimum.

**Icons:** none, except a drawn tick (3 dp stroke, square ends). The nav is text; the active tab is a black block.

**Layouts**
- **Home:** title 82 high including the status bar, water 226, steps 112, sleep 112, creatine 56, food 152, nav 60. The fill passes behind the text, and text stays black.
- **Workout:** rest strip 166 high that empties as time runs, then the set table. Row heights 52, current set 84. Done rows are black, the current one vermilion with white value boxes. The whole row is the tap target. Main button at the bottom: "Finish set 3".
- **Watch:** black screen filled from the bottom to today's percentage. The number changes from white to black where the fill crosses it. Tapping anywhere logs 300 ml.
- **PC:** water 300, steps 214, sleep 214, food 272 wide, 392 high; a 98 high strip below for creatine and the next workout.
- **Reminder:** vermilion, 380 x 180, 3 dp black border, "300 ml" at 118.

**Motion:** fills slide in 220 ms, ease-out. When a goal completes, black wipes across the strip in 300 ms. Numbers change at once, with no counting up. The rest fill moves continuously.

## 4. Day line

Dark petrol. The day is one line with now on it: what's done above, what's next below. On PC the line runs left to right.

**Colours**

| Token | Hex | Use |
|---|---|---|
| ground | #0f2d35 | main background |
| morning | #17404a | top band, header |
| night | #0a2027 | evening band, title bar |
| nav | #071a20 | nav bar |
| surface ("now") | #f3f7f4 | the light panel for now or the current set, reminder |
| ink on dark | #eef6f3 | text |
| inkMuted on dark | #a3c0c2 | secondary text, controlOutline |
| ink on light | #0b242b | text and bars in the now panel |
| inkMuted on light | #4b666b | secondary text in the now panel |
| accent | #ffb27a | done part of the line, now marker, main button |
| onAccent | #0b242b | 9.1:1 |
| track | #cfdcd9 | unfilled bars in the now panel |
| line | #3b6670 | the part of the line still ahead; decoration only |
| chip | #1f4d58 | small buttons and meal blocks on dark |
| stepper | #dfe9e6 | +/- controls, "In 15 min" |
| nav, not selected | #86a5a9 | |
| step bars (PC) | #8fc3c6 | |
| row and hour lines (PC) | #1f4853, #1b434d | decoration only |
| ring still ahead (watch) | #27474f | decoration only |

Apricot is never text or a thin mark on the light panel (1.6:1). There, bars use ink on light.

**Type:** Schibsted Grotesk, variable, weights 400, 600 and 700, SIL Open Font License 1.1.

| Style | Size / weight | Used for |
|---|---|---|
| timer | 84 / 700, letter spacing -3 | rest timer |
| hero | 66 / 700, -2 | water; watch 56 |
| number | 36 / 700, -1 | steps, calories; 28 on PC |
| title | 28 / 700 | screen title; 24 for the exercise |
| set value | 21 / 700 | done sets; 31 in steppers |
| body | 17 / 600 | rows, main button 17 / 700 |
| label | 14 / 400, never under 13 | secondary text |

**Spacing and shapes:** gutter 16. The line sits at x = 74 and row text starts at x = 96. Rows are 38 apart, 52 to 56 with a second line. Main buttons are full pills (radius 26 at 52 high). Steppers radius 14, blocks 8, reminder 18. Bands are flat colours with straight edges: no gradients, no glow.

**Icons:** line icons, 2.2 to 2.4 dp stroke, round ends, 24 dp: day, dumbbell, bowl, moon, drop. Draw new ones the same way.

**Layouts**
- **Home:** past events, the "now" panel (278 high), then the next four things. Show at most four past and four next events; the rest are one scroll away. On PC the night band starts at 18:00; on the phone the bands follow the sections.
- **Workout:** sets are stops on the line. Rest is the thick segment between two stops and drains downward. The current set is the light panel, with steppers and "Done, start rest".
- **Watch:** the ring is the day, wake to bed over 300 degrees, starting lower left. Water times are dots, filled when drunk, and the white drop is now. The pill in the middle logs 300 ml. Ring times come from the wake and bed times in Settings.
- **PC:** time axis from 07:00 to 22:00 with rows for water, steps, plan and food, and a 3 dp apricot line for now.
- **Reminder:** light panel, 368 x 168, drop in an apricot circle.

**Motion:** the now marker moves once a minute, without animation. Logging fills the dot and extends the line in 250 ms, ease-in-out. The rest segment drains continuously. Panels never bounce.

## 5. Trail (default)

Daylight pixel art. Everything logged moves the hiker up today's mountain.

**Colours**

| Token | Hex | Use |
|---|---|---|
| ink | #1c2333 | text, all borders, nav bar |
| surface | #ffffff | panels |
| inkMuted | #566077 | secondary text |
| accent | #e23a34 | bars, main button, finished trail |
| accent light / dark | #ff8178 / #a81f22 | top edge of bars / bottom edge of buttons |
| onAccent | #ffffff | 24 sp and up only (4.3:1) |
| accentText | #b3221f | red text on white or pink |
| current set | #ffe9e2 | background of the current set |
| track | #dfe5ea | unfilled bars |
| line | #cdd4dc | dividers |
| done | #2a6a47 | tick, dark grass |
| ground | #3b8c55 | grass behind the panels |
| second button's bottom edge | #c3cbd6 | on white buttons like Skip |
| nav, not selected | #c5ccd9 | on ink |
| text on grass | #ffffff | on #2f7548 or darker |

Pictures use only the colours in `assets/trail/palette.json`. Blue water, green trees and the yellow moon are illustration, so they don't break the one-accent rule.

**Type:** Jersey 15, one weight (400), SIL Open Font License 1.1. Never ask for bold: the system would fake it and blur the pixels.

| Style | Size | Used for |
|---|---|---|
| timer | 88, with an 8 dp #1c2d44 outline | rest timer |
| hero | 44 | water; watch 72 |
| number | 38 | steps, sleep, calories; 40 in steppers |
| title | 32 | screen and exercise title |
| body | 24, main button 28 | rows |
| label | 21, never under 20 | secondary text |

**Spacing and shapes:** one art pixel = 4 dp. Every border, panel corner and offset is a multiple of 4. Panels are white with a 4 dp ink border and one 4 dp step cut from each corner. Buttons are the same shape with a 5 dp darker bottom edge that disappears when pressed, so the label drops 4 dp. Screen margin 8, panel padding 16. No rounded corners, gradients or transparency.

**Drawing pixel art:** scale with nearest-neighbour filtering (`FilterQuality.None` in Compose) and only by whole numbers of physical pixels. The S21 draws 3 pixels per dp, so 4 dp = 12 pixels. On Windows at 125% or 150% scaling, 4 dp = 5 or 6 pixels, which is fine; at 175% round the art pixel to a whole number and centre the scene. Phones wider than 360 dp show more scenery at the sides, never stretched art.

**Layouts**
- **Home:** scene 300 high with the hiker at today's progress, then one panel with a row per goal: icon at the left, number, bar.
- **Workout:** a camp scene, where the hiker sits by the fire during rest and stands when it ends. The barbell shows the plates to load on each side of a 20 kg bar. "Beat 57.5 x 7" shows last time's set as the target.
- **Watch:** black screen, a flask that fills in ten steps, a red button that logs 300 ml.
- **PC:** the week as one trail, a flag per day, raised red when the day is finished, with today's hiker. Panels below: habits 476 wide, food 238, workout 238.
- **Reminder:** 372 x 184, the hiker's portrait at the left.

**Levels and XP** are build step 4, so Trail must look finished without them. Until then: "Thursday" replaces "Level 4", today's progress replaces the XP bar, and the reminder button says "Drank it". Log every action with its time from day one, so XP can be worked out later for days already logged, whichever theme was on.

**Motion:** movement goes in whole art pixels, never smoothly. The hiker walks to the new spot in at most 1.2 s, using the walk frames. Water pips fill one by one, 60 ms each. The fire loops at 4 frames a second and only while the rest timer is visible. At the summit the flag waves twice, once a day.

**Art**

| Asset (1x size) | State |
|---|---|
| hiker 14x18, hiker-sitting 14x16 | drawn |
| icons: water, steps, sleep, creatine, food (12x11 each) | drawn |
| pine 9x12, flags 6x8, tent 19x11, campfire 11x10 | drawn |
| backdrop-day 90x80, backdrop-camp 90x62 | drawn, without the hiker |
| hiker walking (4 frames), flag waving (2), campfire (4) | to draw, step 1 (campfire and flag can wait for step 2) |
| water icon at 11 fill levels | make in code from the flask |
| icons: workout, reminder, settings, sync, supplement | to draw, step 1 |
| night backdrop for wind-down and the sleep screen | to draw, step 1 |
| evening backdrop, weather or season variants | optional, step 4 |

All art is original and has to stay that way: no sprites, characters or logos from existing games.

## 6. Screens not drawn yet

| Screen | Scoreboard | Day line | Trail |
|---|---|---|---|
| Sleep | time asleep as the hero, then deep, REM, light and awake as strips | the night as its own line from bed to wake, coloured by stage in petrol tints | night backdrop, tent, stages as pips |
| Settings | plain list, 56 high rows, black rules | plain list on ground, current group in the light panel | one white panel per group |
| Empty or missing data | number replaced by a dash and one sentence, such as "No sleep data yet" | same, at that point on the line | same, inside the row |

Draw each one before building it, in all three themes, and add it to the drawings.

**Food, as built.** One tab, between Workout and Sleep. The day comes first, and Back always leads there.

| | Scoreboard | Day line | Trail |
|---|---|---|---|
| Phone, the day | calories as the hero, protein, carbs and fat as full strips, meals as a plain table | meals as stops on the line at the hour they were eaten, what's left in the now panel | meadow behind one panel with calories and three bars, meals as rows |
| PC, the day | the hero and strips left, the four meals right | the now panel left, the line with its stops right | panel left, meals right, a picnic in the meadow |
| Home | a strip | a stop and a line in the now panel | a row with the food icon |
| Watch | calories eaten as the hero, protein under it, then saved meals and recent foods, one tap each | the same with calories left | the same with the food icon and a bar |

Adding, choosing an amount, typing in a label and saving a meal are the same steps in every look, drawn with that look's own parts (`Kit`). Over a goal the bar stays full and the number keeps counting, in the same colour as before. The camera page is a full picture with a frame, and the look's own panel under it.

## 7. Choosing a theme

**Phone:** Settings > Look. Three large previews stacked, each the real home screen of that theme at a small size, with its name and one line:
- **Trail:** "Your day as a climb."
- **Scoreboard:** "Huge numbers, fast to read."
- **Day line:** "Dark, calm, and always shows what's next."

The current one is marked "In use". A tap switches at once, with no confirm and no restart, and stays on this screen. Under the list: "Changes on your PC and watch too."

**PC:** Settings > Look, with the same three previews side by side. The tray menu also has Look with the three names. An open reminder keeps the theme it opened with.

**Watch:** no picker. It follows the phone.

**Sync**
- The setting is one value, `trail`, `scoreboard` or `dayline`, stored with the time it was changed. The newest change wins. An unknown value means Trail, so an older app never breaks.
- Each device saves and applies it locally first, then syncs: phone to PC through Supabase, phone to watch through the Wear OS Data Layer, marked urgent (otherwise it may take up to 30 minutes). If the watch is out of reach, the change arrives when it reconnects.
- Switching never touches data, reminders or a running workout. The rest timer keeps its end time.
- The system light/dark setting changes nothing: Scoreboard and Trail are light, Day line is dark. The status bar icon colour follows the theme.
- One theme for all devices in version 1. A separate look per device can be added later as an override.

**Reminder wording:** Scoreboard "300 ml", Day line "Drink 300 ml", Trail "Time for 300 ml". Everything else is the same, including the two actions: log it, or "In 15 min".

## 8. Platform limits

- **Watch tile:** a tile can't look like the full watch screens. Google's tile guidance wants a black background, no full-screen picture and the watch's system font. So the one-tap water tile has one layout for all themes: amount, progress and a "+300 ml" button, with the theme's accent and its water icon as an image. The themed screens are the watch app itself.
- **Phone notifications** use the system layout too: only the accent colour and small icon change.
- **PC reminder** is our own small window (no frame, transparent, always on top), so it can be fully themed. It must not take keyboard focus while someone is typing or gaming. Check that in the first PC build.
- **Hebrew:** none of the three fonts has Hebrew letters. Exercise or food names typed in Hebrew fall back to the system font. Check early that they don't get cut off, mostly in Trail and in Scoreboard's tight rows.
- **Fonts:** bundle the files in `assets/fonts` with each OFL.txt, and list them in Settings > About. Two are variable fonts, which Compose Multiplatform supports on all platforms since 1.8.2. Turn on tabular figures (`tnum`) for timers and set tables; all three fonts have them, and without it the timer jitters.

## 9. Rules for every screen

- **Touch:** at least 48 x 48 dp for every target, even when the drawn shape is smaller. Main buttons sit in the lower half where the layout allows.
- **Contrast:** 4.5:1 for text, 3:1 for text from 24 sp and for control outlines. `source/contrast.js` measures the pairs.
- **Large text:** layouts hold up to 130% system font size. Hero numbers and timers are fixed in dp; everything else scales and the screen scrolls.
- **Colour is never the only sign:** done also has a tick or the word, progress also has the number.
- **Reduced motion:** when animations are off in the system, all motion above becomes an instant change.
- **Speed:** logging shows on screen in the next frame, from local data. No spinners on Home or Workout. A timer redraws only itself, not the screen.
- **Tone:** behind on a goal is a fact, not a scolding: "next at 14:45", never "you missed 2 glasses". Never suggest catching up on water at once.
- **Over the goal:** the bar stays full and the number keeps counting ("2.5 of 2 L").
- **Never:** purple gradients, glow, blur, emoji as icons, filler text.

**Sample day for screenshots:** Thu 24 Dec, 14:32. Water half done. Steps 6,240. Sleep 7:42 (deep 1:08, REM 1:41). Creatine taken. These are made up. Also test: an empty first day, everything done, water over the goal, and a 25-character exercise name.

## 10. Adding a new screen

1. **Shared:** its state, its actions, the empty and missing-data cases, accessibility labels, and a test fixture.
2. **Drawing** in all three themes at 360 wide, plus PC, plus watch if it's there.
3. **For Scoreboard:** what is the one hero number, and what does each strip fill toward?
4. **For Day line:** where does it sit on the day, and what is "now"? If it has no time in it, use a plain list on ground with the key part in the light panel.
5. **For Trail:** which backdrop, which icon (12x11), and does the action move the hiker?
6. **For all:** which element is the single accent, what moves when the main action is pressed, and the reduced-motion version.
7. Screenshot tests for the fixture in all three themes. The screen isn't done until all three exist.

## 11. Corrections to the drawings

| Drawing | Build it as | Why |
|---|---|---|
| Scoreboard: rest buttons 40 high | 48 high, 6 apart | touch size |
| Scoreboard: later set's box #9a9a9a | #767676 | contrast 2.8 to 4.5 |
| Day line: "+15 s" and "Skip" 34 high | same look, 48 touch area | touch size |
| Trail: "Set done" 38 high | 48, with a 10 shorter camp scene | touch size |
| Trail: "beat 57.5 x 7" in #e23a34 on pink | #b3221f | contrast 3.7 to 5.7 |
| All: time in the workout as 18:42 | "18 min in" | the rest is the only clock that runs |
| All: one workout screen | Workout tab with routines, week and history first, the set screen once one is started | routines have to be made somewhere |
| Trail PC: day names and percentages on #3b8c55 | grass band #2f7548 behind them | contrast 3.6 to 4.8 |

## 12. Build order

1. Shared state, tokens and the theme switch, with a bare Home in all three themes. This proves the split before there is much to redo.
2. Home, watch screen, tile and PC reminder in all three.
3. Then each later step (workouts, food, extras) ships a screen in all three themes together.

Three themes means every screen is drawn and tested three times. If that slows things down, build Trail first and hold the other two for that screen until it has been tried, but never release a screen missing in one theme.

## Not checked yet

Every build runs the phone and watch apps in emulators, with whole workouts and a day of food. The barcode it scans there hangs in the emulator's made-up room. Nothing here has run on a real device. The watch model is unknown, so watch sizes are proportions. That tiles can only use the system font comes from Google's guidance, not a test. Always-on-top without taking focus, pixel scaling at 175% and Hebrew fallback need a first build.
