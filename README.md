# Bowling (Forge 1.20.1)

Realistic ten-pin bowling for Minecraft:
- **Balls:** reactive balls hook with real skid/hook/roll physics.
- **Oil:** real oil patterns, laid down by a lane conditioning machine.
- **Pins:** rigid-body pins.
- **Pinsetter:** a working pinsetter cycle with full ten-pin scoring.
- **Furniture:** ball returns, score monitors and a pro shop.

## Run it
In IntelliJ, open the project and run the Gradle task **runClient**. If Gradle complains about Java, set *Settings → Build → Gradle → Gradle JVM* to JDK 17.
From a terminal, use the command below. It needs Gradle to run on JDK 17, so set `JAVA_HOME` to a JDK 17 first:

```bash
./gradlew runClient
```

The release jar is built to `build/libs/bowling-1.0.0.jar` with `./gradlew build`.
Everything is in the **Bowling** creative tab, and every block has a survival recipe.

## Build a lane (real scale: 1 block = 1 m)
A lane is **one block wide**. A regulation lane is 60 ft (about 19 blocks) from the foul line to the head pin. You can build it **shorter**, for example in a house: the pinsetter looks back toward the bowler for a **Foul Line** marking or the first **Approach** block and treats that as the foul line. Oil patterns and hook scale to fit the shorter lane. If it finds neither, the lane is 60 ft. Right-click the pinsetter to see the length it measured.
The directions below assume a regulation lane and that you bowl toward the **north**.

1. **Floor.** Lay a 1-wide row of 25 blocks. Use Maple/Pine/Synthetic Lane or *any* wood, including other mods' planks.
   - The far (north) block is the **Pin Deck**.
   - Counting toward you, the 20th block (19 blocks south of the deck) holds the **foul line**.
   - The last 5 blocks are the approach.
2. **Gutters.** Put a **Gutter (Lane Edge)** column on both sides of the lane (it turns to face the lane by itself).
   For side-by-side lanes, put one **Gutter (Between Lanes)** column between them, so the lanes are 2 blocks apart.
   A 36-lane centre is 73 blocks wide.
3. **Pit.** Dig out the 3 blocks just beyond the pin deck (north of it) 2 deep. Pins and balls fall in there.
4. **Pinsetter.** Stand on the approach, look down the lane, and place the **Pinsetter** on top of the pin deck.
5. **Masking unit.** Place it one block toward you and one block up from the pinsetter. Right-click it to change the artwork.
6. **Markings.** Place these on top of the floor, facing the pins:
   - **Foul Line** on the foul-line block.
   - **Lane Dots** 2 blocks past it.
   - **Lane Arrows** 4–5 blocks past it.
   - **Range Finders** about 10–12 blocks past it.
   - **Approach Dots** 4 blocks behind it.
7. **Extras.**
   - **Ball Return** beside the approach (within 7 blocks of the foul line, hood toward the pins).
   - **Scoring Monitor** above or beside the approach. Place it under a ceiling and it hangs with the screen tilted down. Place it on the floor and it stands on a pole like a console. Either way it turns to face the bowlers of the nearest lane, and right-clicking rotates it.
   - A **Ball Rack** and a **Pro Shop Ball Station**.

## Bowling
- **Throwing.** Hold right-click with a ball to swing back. The power bar shows your release speed. Let go to bowl toward where you're looking.
  - **Sneak** while throwing for a straight spare shot.
  - Your **Main Hand** setting (Options → Skin Customization) makes you a right- or left-handed bowler.
- **Hook.** Throw toward the right side (lower boards) and let the ball hook back into the 1-3 pocket (boards 17–18).
  Strong balls (Jackal) skid through the oil and snap on the dry backend. Plastic spare balls (Storm Ice) go straight.
- **After each ball:**
  - The pinsetter cycles: the guard drops, the table picks up standing pins, the sweep clears the deadwood, then it respots the pins or sets a new rack.
  - The result shows above your hotbar ("STRIKE!", "SPARE!", splits, fouls, release speed).
  - A scoresheet appears at the top of the screen while you're on the approach.
- **Ball return.** Your ball comes back on the ball return. Right-click the return to grab it.
- **Fouls.** Stepping past the foul line when you release is a foul.

## Machines
- **Lane Conditioning Machine.** Put it on the lane near the foul line, facing the pins. Right-click it, pick a pattern, and press **Condition Lane**: it strips the old oil and lays the new pattern as it walks to the pins.
  - Patterns: House Shot; PBA Cheetah, Wolf, Bear, Scorpion and Shark; 2025 U.S. Open #1–#4.
  - Using an *Oil Pattern Card* on the machine loads that pattern.
  - Balls break the oil down as you bowl, carrying some of it further down the lane.
- **Pinsetter console** (right-click the pinsetter): standing pins, scores, **New Game**, **Reset Pins**.
- **Pro Shop Ball Station.** Put a ball in the vise and choose its cover, then press **Drill**. The covers are Motiv Jackal / Ghost / Onyx / Apex, Storm Ice ×3, Storm Pitch Black and 8 house colours. You can also set:
  - **Weight:** 6–16 lb. Heavier balls carry more pins.
  - **Hook:** 1–10. Coverstock friction on dry boards.
  - **Length:** 1–10. 1 reads the lane early and arcs smoothly; 10 skids long and snaps hard.

## Development
- `tools/assetgen/`: Python generator for every model, texture, the lang file, loot tables, recipes and the test arena. Run `python tools/assetgen/main.py`. See `ASSETS.md`.
- `./gradlew physicsTest`: headless ball/pin physics check (hook shapes per pattern, pocket strike window, pin leaves).
- `./gradlew runGameTestServer`: in-world tests that build a lane, bowl a pocket shot and a gutter ball, run the oil machine and check the recipes.
