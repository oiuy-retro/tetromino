# Tetromino

Tetromino is an unofficial Android falling-block game that follows modern Tetris Guideline rules. The priority is correct gameplay; the blocks change style from level to level.

This is a fan project. It is not affiliated with, endorsed by, or associated with The Tetris Company. Tetris is a trademark of The Tetris Company.

## Guideline rules implemented

- 10 x 20 visible playfield with a 20-row hidden buffer above it.
- The seven tetrominoes use Guideline colours, spawn orientations, and spawn columns. I and O spawn centred; the other pieces spawn one column left of centre. A new piece appears just above the visible field and drops one row at once.
- 7-bag random generator: every group of seven pieces contains each piece once.
- Super Rotation System (SRS) with the full wall-kick tables, including the separate I-piece table. The O piece does not kick.
- Hold (once per piece; swaps with the held piece if one is already held), a ghost piece, and a five-piece next queue.
- Lock delay of 0.5 seconds. Moving or rotating resets the delay, up to 15 times. The reset count starts over when the piece reaches a new lowest row.
- Gravity per level uses the Guideline formula `(0.8 - (level - 1) * 0.007)^(level - 1)` seconds per row, capped at level 20. Level goes up every 10 lines. The Options screen also lets you choose a starting level from 1 to 15.
- Scoring (using the level before the clear): single 100, double 300, triple 500, Tetris 800, each multiplied by level. T-spins and mini T-spins use the 3-corner rule; a T-spin that needed the last wall-kick test counts as a full T-spin. Back-to-back difficult clears award 1.5 times the action score. Combos add 50 x combo count x level. Perfect clears add the usual Guideline bonus (including 3200 for a back-to-back Tetris perfect clear). Soft drop awards 1 point per row; hard drop awards 2.
- Game over on block out (a new piece overlaps the stack at spawn) and lock out (a piece locks entirely above the visible field). When that happens, the floor of the playfield drops out and the stack falls away in same-colour connected sections, one at a time from left to right. A tap skips the animation; the Game Over screen fades in when it finishes.
- The game pauses when the app goes to the background. If a game-over collapse is still playing, leaving the app (or coming back after that) finishes it and shows the Game Over screen. A resume that was not preceded by a leave does not skip the collapse, so the falling sections still play during normal play.
- When lines clear, those blocks fly toward the player (they grow, fade, and drift outward) from left to right. The remaining stack eases down into place during the last part of the animation. A single takes 0.35 seconds and a Tetris takes 0.50 seconds; the next piece appears when the animation finishes. A rotate or hold typed during that wait is applied to the new piece.

## Controls and gestures

- Tap: rotate. Options > Controls chooses clockwise or counterclockwise. That setting is saved on the device.
- Drag left or right: move the piece one column for about every 0.9 cell-widths of finger travel. The piece follows the finger back and forth.
- Slow drag down: soft drop. The piece falls at 20 times gravity while the finger stays down, for 1 point per row. It does not lock the moment it lands; the normal lock delay still applies. Lifting the finger stops it. Once it has started, a small upward movement of about a quarter of a cell also stops it. After the piece has landed, a sideways move of about half a cell with the same finger switches to sliding so you can still tuck or rotate it during the lock delay. You can also lift and swipe or tap as usual.
- Fast flick down: hard drop, decided when the finger lifts. It needs a flick faster than about 1000 dp per second that travels at least three quarters of a cell. A long but slow drag is a soft drop, never a hard drop. The piece slides to the ground in 40 to 70 milliseconds, leaving a trail that fades as the next piece appears.
- Swipe up: hold (store the current piece, or swap it with the held piece). A swipe that never soft-dropped still holds if it travels at least two cells, or is a fast flick (at least about 1000 dp per second) of at least one cell. After a soft drop, only a deliberate fast flick up holds; a slow move up never does.
- Pause button: top-right corner. The Pause screen offers Resume, Restart, and Quit to menu.
- A second finger can tap to rotate while the first is sliding or soft dropping. That second touch does not move or drop the piece.

## Home screen and menus

The home screen shows the level 20 Grandmaster CPU playing a game of its own behind the menu, dimmed so the menu stays readable. It plays a show, over and over: it piles up a messy stack of garbage, holes and all, about 14 rows high, digs it back down, then goes for an all clear (an empty board) before piling up again. Surge stays off there, since packed lines would spoil the all clear. A new game starts if it tops out. The menu has one Play group (Marathon, Classic, Versus CPU) and Options. Options is a list of six sections, each on its own page with the current settings shown under its name: Controls (tap rotation and the gesture guide), Gameplay (starting level and Surge), Assists (one-hand rotation assist, hype mode and the assistance style), Look (block style), Sound and Crash reports. Every setting keeps its saved value.

Text uses two bundled fonts under the SIL Open Font License 1.1: Bungee for titles and clear popups, and Chakra Petch for everything else. Their licences are in `app/src/main/assets/licenses`.

## Surge

Options > Gameplay > Surge (off by default) adds a mechanic where cleared lines stack at the bottom into one big clear. Clearing lines fills a tall meter at the bottom left, in the gap beside the floor of the field; 12 lines fill it. It shows its percentage on top, a notch marks a quarter, it turns gold once a surge can start and ripples with the rainbow when full. Tap it once it is at least a quarter full to start a surge, which lasts 20 seconds at a full meter and less with less charge. While it runs:

- Lines you complete do not clear. They sink to the very bottom of the well, under any lines already packed, and everything that sat below them rises to make room, so the stack above keeps its place. Packed lines are covered in the background's rainbow, nearly solid whatever the block style, climbing up through the pile with a white sheen sweeping across it and a thick shimmering edge along its top, so they never look like ordinary rows. The meter drains in cyan and shows the seconds left.
- Gravity is four times slower, and no points, combos, back-to-back or garbage are counted. In Versus, garbage sent to you waits until the surge ends.
- If the stack reaches 18 rows, or a piece would push out of the top, the surge ends at once and the pile clears right there as one surge clear, so the stack drops back down instead of the game ending. With nothing packed yet, topping out still ends the game.

When time runs out, the next piece that locks clears the whole pile as one surge clear: 50 points times the number of lines squared, times the level (so 10 lines are worth 5,000 at level 1), counted as one combo step, and four lines or more count as a difficult clear for back-to-back. In a battle a pile of four or more sends one garbage row per line, up to 20. Surge works in Marathon, Classic and Versus CPU, where both sides have it and the CPU starts its own surges: when its meter is full, in a panic when its stack is 14 rows high or more (counting garbage on its way), and then it plays that surge for as many lines as it can pack over anything else, or early when a lot of garbage is waiting. In Versus CPU the CPU's own surge meter shows too: the same gauge, smaller, down by the CPU board's floor just right of its garbage meter, with its percentage (GO when full, seconds left while it surges) under its lines. Surge is an original mechanic for this game.

## Sound

Options > Sound picks one of four soundscapes, or Off. The choice is saved on the device.

- **Zen:** stones and wood. Soft drop is two stones clacking, a hard drop is a stone struck down on a thick wooden game board, line clears are gravel being raked (single and double) or water being moved (triple and Tetris), singing bowls mark combos, level-ups and the end of the game, and a bamboo knocker marks T-spins.
- **Arcade:** late-90s Japanese arcade puzzle cabinet style, when sound boards played rich sampled percussion, wood hits, brass stabs and pads through a big reverb. Moves and rotations are soft wood and plastic block taps, locks a wooden thock, hard drops a padded drum and timpani hit, clears warm mallet runs over a pad that grow with the clear, a Tetris an orchestra-style stab with a brass chord, level-ups a brass fanfare. One output stage gives the set its character: mild saturation, a dip in the harsh 2-5 kHz region, a roll-off above about 8 kHz and a warm plate-style reverb. All sounds and phrases are original.
- **Crystal:** glass chimes and a soft marimba in a bright hall, all in one pentatonic scale so overlapping sounds stay in tune. Moves, rotations, drops and locks step to a neighbouring note each time, so play makes a little tune.
- **Handheld:** mid-2000s pocket console puzzle game style: tiny chip blips stepped on a 60 Hz sequencer, quick pitch glides and trills, a buzzy rising hard drop, blip runs for clears that grow with the clear, a low rumble for level-up and a gritty crumble for game over, most with a quieter sequencer echo. Voices are clean band-limited square, pulse and triangle waves with a per-sound roll-off (no hiss or grain). All sounds and phrases are original.

Every sound is synthesised by the app's own code (`app/src/main/java/com/oiuy/tetromino/sound`), so there are no recorded samples. The first time a soundscape is chosen it takes a moment to make, then it loads from the cache. Hard drops are kept quiet, since they happen all game. To protect small speakers, every sound peaks at -12 dBFS or lower, sounds are matched by loudness, everything below about 130 Hz is filtered out, and at most six sounds play at once, ducked or thinned when they pile up so the total never clips. Sounds play as game sound effects at media volume. The game never asks for audio focus, so music, podcasts and calls in other apps keep playing underneath; choose Off for silence.

## Crash reports

If the game crashes, the reason is saved on the phone and shown once at the next start, before the home screen or a game runs, so a crash at start-up can be read too. Options > Crash reports keeps the last ten. A report has the error and its stack trace, the version, the Android version and phone model, memory use and what was being played (mode, level, block style, surge). On Android 11 and later, crashes the app can't see itself (native crashes, freezes, being closed for lack of memory while on screen) are looked up from Android's own record at the next start. Reports are plain text files in the app's private storage, left out of backups. Nothing is sent anywhere and no permission is needed; they leave the phone only with the Copy or Share button. The code is in `app/src/main/java/com/oiuy/tetromino/crash`.

## Block styles

Every level has its own block style and background, from a set of 35. By default the order is shuffled at the start of each game and stays the same for that game; Options > Block style can pick one style for every level instead. All styles are drawn by the app's own code as original takes on a look, with no art or names taken from other games. Each piece keeps its own colour or pattern in every style, and the landing shadow uses each style's own outline.

- Screens and eras: Phosphor, Terminal (1984-style "[]" character blocks), Vector neon, Teletext, Arcade bevel, Raster CRT, 8-bit, Console 1989 (three 8 by 8 tile patterns with a palette that changes every level), Pocket green (the four greens of a 1989 handheld, a different pattern per piece), Toy brick, Handheld LCD, Isometric cube, Block world, 16-bit gloss, Arcade shine (late-90s arcade blocks with a hard rim and a glint) and Dual-screen gloss (rounded jelly blocks).
- Block world gives each piece a crisp 16 by 16 pixel block from a blocky sandbox world: TNT (Z), oak planks (L), gold block (O), grass block (S), diamond ore (I), lapis block (J) and obsidian (T), with cobblestone for the greyed-out held piece. The pixels keep hard edges at every size.
- Materials and crafts: Candy, Faceted gem, Marble, Glass, Wood grain, Circuit board, Stained glass, Knitted, Paper cutout and Holo foil.
- Every piece has its own shape as well as its own colour in Jewel cuts (a different gem cut per piece), Jelly blobs (round jelly that joins up with touching blocks of the same piece), Lucky dice (a different number of pips per piece), and 16-bit world (chunky 16 by 16 pixel-art platformer blocks with a distinct motif per piece). Four more arcade-inspired styles follow: LED marquee (glowing LED bulb clusters in a dark housing), Pinball chrome (chrome bumper bezel around a backlit dome), Arcade steel (bolted gunmetal frame with a glowing recessed core) and Coin-op '88 (16 by 16 pixel-art arcade tiles with dithered cores and a diagonal gleam). Garbage and the greyed-out held piece get a plain grey version. Last comes Modern (the flat look).

The pixel textures and these three styles are made once and reused, so they cost nothing extra per frame. To render a preview image of every style for checking by eye, run `TILE_PREVIEW_DIR=/tmp/tile-previews ./gradlew testDebugUnitTest --tests '*TilePreviewRender*'`; it writes one PNG per style and a contact sheet, all.png, to that folder.

## Versus CPU

Start > Versus CPU plays against a computer opponent. Pick the rules and the CPU's level (both are remembered), then a 3-second countdown starts the match. Your board takes the left of the screen; the CPU's smaller board, score and lines are on the right. Both sides get the same piece order and start at the starting level from Options. Versus games don't change the high score.

- **Classic battle:** clearing lines sends grey garbage rows to the other side: single 0, double 1, triple 2, Tetris 4, T-spin 2 per line (mini T-spin double 1), plus 1 for back-to-back and a combo bonus (0, 0, 1, 1, 1, 2, 2, 3, 3, 4, 4, 4, 5 by combo count). A perfect clear sends 10. Incoming rows wait in a red meter beside the field; your own clears cancel them first and only the rest is sent. Waiting rows rise after your next piece that locks without clearing, at most 8 per lock, each batch with one gap in a random column. First to top out loses.
- **Score attack:** a 2-minute race. Higher score when time runs out wins, and topping out loses at once.

The CPU has twenty levels. It plays by the same rules as you and only presses the inputs you have (move, rotate, soft drop, hard drop, hold), under the same gravity and lock delay. Higher levels think less before each piece, press faster and settle for a worse spot less often; from level 14 up they also use hold and tuck pieces under overhangs, and from level 17 up they plan one piece ahead. In tests, level 1 places about 12 pieces a minute, level 10 about 36, level 15 about 70 and level 20 well over 200.

| Level | Plays like |
|---|---|
| 1. Dozy | very slow, often puts pieces in odd places |
| 2. Sleepy | very slow, makes lots of mistakes |
| 3. Easy | slow, makes lots of mistakes (the first choice) |
| 4. Relaxed | slow and careless |
| 5. Steady | unhurried, slips up often |
| 6. Keen | a little quicker, still slips up often |
| 7. Sharp | quicker, fewer slips |
| 8. Quick | quick, still makes mistakes |
| 9. Tough | quick and fairly steady |
| 10. Fierce | quick, still slips up now and then |
| 11. Bold | faster, fewer slips |
| 12. Bright | faster again, clears lines as they come |
| 13. Fast | steady and fast |
| 14. Clever | starts using hold and tucks |
| 15. Skilled | builds for four-line clears now and then |
| 16. Expert | builds for four-line clears |
| 17. Cunning | plans a piece ahead |
| 18. Ace | very quick, takes T-spins it finds |
| 19. Master | very fast, never settles for a worse spot |
| 20. Grandmaster | the fastest there is |

The CPU's code (`app/src/main/java/com/oiuy/tetromino/ai`) is the app's own: it searches every landing spot it can reach for the piece in play (and the held piece from level 14 up, tucks and T-spins included) and scores the resulting board for holes, height and bumpiness.

## Gestures in detail

A gesture is locked to the first direction the finger clearly moves in (past Android's touch slop). A sideways drag never soft-drops, hard-drops, or holds, and a vertical drag never shifts the piece. A short, slow vertical wiggle does nothing. After a piece locks, a held soft drop ends; start a new drag for the next piece.

A tap rotates as soon as the finger lifts, as long as it never moved past the touch slop. There is no tap timeout. A rotate entered in the 120 milliseconds before the next piece appears is applied when that piece spawns.

Touches work anywhere in the play area, including over the next and hold circles.

The game screen is laid out from the space left after system bars and the score row. Cell size is the minimum of available width divided by the field columns (plus padding) and available height divided by the field rows plus the top preview strip, so the same layout works on small and large phones, tall and wide aspect ratios, tablets, foldables, split-screen, and landscape. The next piece and a preview queue sit in circles along the top, with hold in a matching circle at the far right of that row, visually separated by a gap and a divider. An empty hold circle is shown when nothing is held; the held piece is dimmed after hold has been used for the current piece. On a very short play area the preview queue shrinks to three pieces so the circles stay readable. The field, previews, and hold are centered as a group and do not overlap.

## Install and run

A signed release APK can be installed on Android 8.0 (API 26) or later. The intended device is a Samsung Galaxy S24+ (arm64). Sideload the APK, then open Tetromino, choose Options if you want to change rotation direction or starting level, and tap Start.

On-device play on the Galaxy S24+ has not been verified yet.

## Build and test

You need JDK 21 and the Android SDK (platform 37, build-tools 36.0.0). In the project root, create `local.properties` (this file is gitignored) containing:

    sdk.dir=/path/to/android/sdk

Then:

    ./gradlew :app:testDebugUnitTest
    ./gradlew :app:assembleDebug

The unit tests cover the bag randomizer, SRS kicks, line clears, scoring (including T-spin detection), and the game-over collapse. A debug APK is written under `app/build/outputs/apk/debug/` (that directory is gitignored).

### Signed release builds

Do not commit a keystore, a keystore password, or `keystore.properties`. Those paths are gitignored. Copy `keystore.properties.example` to `keystore.properties` and fill in your own `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. Then:

    ./gradlew :app:assembleRelease

The release APK is written under `app/build/outputs/apk/release/`. Keep the keystore and the properties file outside the repository, and never put password values in the project files that are committed.

### Release builds on GitHub

`.github/workflows/release.yml` builds the signed APK on GitHub from four repository secrets: `ANDROID_KEYSTORE_BASE64` (the keystore, base64-encoded), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. Pushing a tag such as `v0.4.0` or `v0.4.0-pre.2` runs the unit tests, builds the APK and attaches it with `SHA256SUMS` to a draft release for that tag; the tag must start with `v` and the `versionName`. Running the workflow by hand builds the same APK as a workflow artifact only.

## Limitations

- The screen is portrait only.
- There is no music, only sound effects.
- A game in progress is not saved if the system kills the app.
- Graphics are plain coloured blocks with a simple ghost outline.

## License

The project's own source and documentation are under the MIT License. See LICENSE. Android, Gradle, Kotlin, and Jetpack libraries keep their own licenses. The bundled fonts Bungee and Chakra Petch are under the SIL Open Font License 1.1; their licence texts are in `app/src/main/assets/licenses`.
