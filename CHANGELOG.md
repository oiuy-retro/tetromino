# Changelog

## Unreleased

- Sound: three soundscapes to choose from in Options, or Off. Zen has go stones clacking on soft drop, a stone placed on a wooden board on hard drop, raked gravel for singles and doubles and wind through leaves for triples and Tetrises, all modelled on the real objects with several takes each. Arcade recreates the style of late-80s and early-90s FM sound boards (four-operator FM, frame-stepped arpeggios, 8-bit PCM drums). Crystal has glass chimes and marimba that step through one scale. Hard drops are quiet in every set. Every move, rotate, soft drop, lock, hard drop, hold, clear, T-spin, combo step, level-up and game over has its own sound; bigger clears and longer drops are louder, and combos climb a scale. All sounds are made by the app's own synthesiser, with no recorded samples. They play over other apps' audio without pausing it (the game never requests audio focus). Zen is on by default.
- First-slide play aid: the extra time on the row is now at least 500 milliseconds (was 250). Levels 1 to 3 keep one extra row-time, which is already longer; from level 4 up the extra time is 500 milliseconds.
- While that extra time runs, the piece no longer sits still on its row. It glides down evenly and reaches the next row exactly when gravity moves it there, then falls normally. The glide is only how the piece is drawn: collision, locking, the lock delay, the 15-move limit and scoring still use whole rows. It stops during soft drop, and the piece is drawn on its row whenever the row below is blocked.

- Game-over drop: when no piece can fall because some pieces hold each other up (for example a T hooked under a J that is hooked under the T), only those pieces are joined, flash briefly, and fall together, each keeping its own colour. Everything else still falls one piece at a time. The whole board no longer drops at once.
- Score popups: on every line clear and scoring T-spin, the clear's name (for example TETRIS or T-SPIN DOUBLE), any extras (PERFECT CLEAR, BACK-TO-BACK, combo count) and the points pop up over the playfield, drift up and fade. Bigger clears and longer combos make the popup bigger, wobble and shake harder and stay a little longer.
- Haptics: a light tick on rotate, a firm knock when a hard drop lands, and a stronger pulse on a line clear that gets longer with more lines, bigger combos and higher points. Pulses always have a short gap between them so they never blur together; very fast rotations skip a tick instead of buzzing. Adds the VIBRATE permission (no prompt).
- Every clear size now feels clearly different. Haptics count the lines: one beat for a single up to four for a Tetris, each size stronger and longer, with a Tetris ending on one long full beat (the hard-drop knock is now lighter than any clear). Popups go from a small white SINGLE to a large, wobbling, hot red TETRIS. The background turns 30 degrees for a single, 90 for a double, 180 for a triple and a full turn for a Tetris, with a thin dim rainbow for a single and a tall bright one for a Tetris. Triples and Tetrises also jolt the playfield, and doubles and up flash it.
- Combo depth: each step deeper into a combo chain feels stronger. Haptics add one quick tick per combo step after the line beats, each tick harder than the last; the combo line on the popup grows and turns from cyan to magenta; and the background spins further, pushes harder and sends more rainbow waves.
- The landing shadow keeps each style's own look, made brighter so it is easy to see in every style, the green phosphor and outline styles included.
- Popups now appear in the middle of the screen instead of where the piece lands.
- Hard drop: a ring spreads out from where the piece lands. Each block lights up as the ring passes and briefly lifts toward you. Longer drops make a stronger ring.
- Levels: every level has its own block style, a trip through the looks of arcade and handheld screens over the decades (green phosphor, terminal brackets, vector neon, teletext mosaic, cabinet bevel, raster CRT, 8-bit, toy brick, handheld LCD, isometric cube, voxel, 16-bit gloss, candy, faceted gem, marble, glass, modern), then it starts again. These are original takes on each era's look. The voxel style gives each piece its own chunky pixel material (brick, planks, gold, grass on dirt, ore in stone, ice, crystal), drawn by the game, not taken from any other game. The background shapes change with each level too, cross-fading to the new set, and from level 2 up the background moves faster, wider and keeps turning, more each level.
- Block styles are shuffled at the start of each game: every level gets a style from a new random order, and that order stays the same for the whole game. Options has a new Block style setting to pick one style for every level instead, with a preview; the background goes with the style.
- The playfield is see-through, so the background shows under the stack, and it casts a soft shadow on the background.
- Background: shapes are spread evenly over the whole screen. The rainbow sweep and the spin get longer, taller and stronger with bigger clears and combos, and a Tetris or a long combo sends up to three extra rainbow waves. For depth, the far plane is darker toward the edges, zooms in a little on each clear (near shapes more than far ones) and slides slightly against the piece as it moves across the board.

## 0.4.1 (Unreleased)

- Combines 0.4.0 with the 0.3.1 fix: the game-over collapse plays during normal play again. 0.4.0-pre.1 was built without that fix.

## 0.4.0 (Unreleased)

- The board (next queue, hold and playfield) is drawn at 88% of the largest size that fits. It stays centered left to right and sits centered in the space the full-size board used, so the background shows around it. The line-clear, game-over and hard-drop animations follow the new size.
- Far background: 9 to 13 dim, low-contrast shapes (circles, triangles, squares, diamonds, pentagons, hexagons and stars) behind the board. Each one slowly grows and shrinks (10 to 26 percent, every 3 to 8 seconds, at its own rate) and drifts a little; nearer shapes are slightly larger, brighter and drift more. The playfield, previews and score bar stay opaque so the game is as readable as before.
- On a line clear, every background shape gets a spin in a random direction (clockwise or counter-clockwise) that eases out: about 50 degrees for a single, 85 for a double, 125 for a triple and 180 for a Tetris, give or take 20 percent per shape. A bright rainbow band sweeps from the bottom of the screen to the top in 0.93 seconds (single) to 1.17 seconds (Tetris). It only lights up the background shapes, not the gaps between them, and anything on top (playfield, previews, score bar) covers it.
- The background stops while the game is paused (including the automatic pause when you leave the app) and continues on resume.
- The game now reports events (for now, lines cleared and how many) to the background, so more reactions can be added later.

## 0.3.1 (Unreleased)

- The game-over collapse plays again during normal play. In 0.3.0 the Game Over menu could appear at once, with no falling sections, because a lifecycle observer replayed ON_RESUME (or a resume without a prior leave) and that skipped the collapse. The collapse is now skipped only if the app actually went to the background while it was running, or when you return after that.

## 0.3.0 (2026-11-29)

- Game-over animation: when the game ends, the floor of the playfield drops out and the stack falls away in same-colour connected sections, one at a time from left to right (a blocked section waits until the path under it is clear). Each section falls with gravity-like acceleration. A typical game over lasts a couple of seconds, and a full board finishes in at most about 2.8 seconds by shortening the stagger between sections. If no remaining section can fall, the rest drop together after a short timeout. A tap skips the animation. The Game Over screen fades in at the end (or at once if you skip) and is then usable as before. Scoring is unchanged.
- Leaving the app during the game-over collapse skips it and shows the Game Over screen (Restart and Menu) at once. Auto-pause does not apply after the game has ended, so you cannot get stuck without the pause button and without an exit. A line-clear interrupted by leaving the app still goes to the Pause screen as before.
- Game-over collapse is clipped to the top and sides of the playfield, with the bottom left open so blocks can fall off the screen. Cells in the hidden buffer above the visible field appear from the top edge instead of drawing over the next queue, hold, score row, or pause button.
- Hard drop: the piece slides smoothly (not row by row) from where it was to its landing in 40 to 70 milliseconds, a little longer for a longer fall, with an accelerating ease-in. The lock, score, and any line clear are decided at once, as before; the line-clear animation or the next piece waits until the slide finishes. A coloured smear follows it down (about 0.35 alpha) and fades over 320 milliseconds as the next piece appears. A rotate or hold typed during the slide is applied to the next piece. Pause and leaving the app freeze the slide (the Pause screen still has Resume, Restart, and Quit). A lock-out skips the slide and goes to the Game Over screen at once.
- Game Over menu is shown from game state (the game is over and the collapse has finished or been skipped), not from a one-shot animation event. Leaving or returning to the app during the collapse finishes it so Restart and Menu are visible even if the frame loop does not resume. The same applies if every block has already fallen off the playfield but the overlay had not yet faded in.


## 0.2.0 (2026-11-29)

- Soft drop: a slow drag down makes the piece fall at 20 times gravity while the finger stays down, 1 point per row, with the normal lock delay. A fast flick down still hard drops on lift. Thresholds scale with screen density and the size of a cell. After soft drop has started, a small upward move of about a quarter of a cell ends it; a slow move up never holds. A deliberate fast flick up still holds, including from inside a soft-drop gesture. After a soft-dropped piece lands, a sideways move of about half a cell with the same finger switches to sliding, so the piece can still be moved and rotated during the lock delay.
- Line-clear animation: the blocks in each cleared row fly toward the player (they grow to about 1.8 times, fade, tumble a little, and drift outward) one column at a time, left to right. Every cleared row starts together. The remaining stack eases down into place during the last 0.16 seconds, overlapping the end of the fall, so there is no snap. The whole animation (and the wait before the next piece appears) is 0.35 seconds for a single, up to 0.50 seconds for a Tetris. A rotate or hold typed during that wait is applied when the next piece appears. Pause freezes the animation.
- Pause button in the top-right corner, with a Pause screen (Resume, Restart, Quit to menu). The game still pauses automatically when the app goes to the background.
- Play aid with no setting: the first time each piece moves sideways, it stays on its current row for twice the normal time for the current level, and the extra time is never less than 250 milliseconds. It applies once per piece, resets on spawn and on hold, is skipped while the piece is resting on something or soft dropping, and never changes the lock delay or the 15-move limit.
- A tap rotates as soon as the finger lifts, with no tap timeout. Rotate is not applied on touch-down, so a slide cannot leave a half-undone rotation. A second finger can tap to rotate while the first is sliding or soft dropping, without disturbing the first gesture.
- A rotate entered in the 120 milliseconds before the next piece appears is applied when that piece spawns (initial-rotation style).
- Investigated reports that some pieces (the I piece in particular) fall faster at high levels. In the game code every piece spawns on the same row and falls at exactly the same rate, which new tests check for all seven pieces at levels 1 to 20. Two small inconsistencies were fixed: lock-delay resets now follow the lowest block of the piece rather than the top of its bounding box, and a single-row soft drop no longer discards leftover gravity time.
- Start screen hint text updated for the new controls.

## 0.1.0

First release of Tetromino, an unofficial Android falling-block game that follows modern Tetris Guideline rules.

- 7-bag randomizer, SRS with full wall-kick tables, hold, ghost piece, next queue, lock delay, gravity, Guideline scoring, and block-out / lock-out.
- Start, options, game, pause, and game-over screens.
- Touch controls: tap to rotate, drag left or right to move, swipe down to hard drop, swipe up to hold.
- Responsive layout: next previews and hold in a top row of circles, playfield sized from the available space.

This is a fan project. It is not affiliated with, endorsed by, or associated with The Tetris Company.
