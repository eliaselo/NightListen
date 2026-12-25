# NightListen web app (iPhone)
Songs-only player, plain HTML/CSS/JS, no build step. `public/` is what gets hosted.
- `node icons.cjs` redraws the icons from `icon.svg`; `node test.cjs` runs the browser check (needs sample files in /tmp/s, see its list).
- On every release replace `__VERSION__` in `public/sw.js` with a new value in the uploaded copy, or phones keep the old app.
- The web address must not change: each phone's songs are tied to it.
- `player.js` explains the iPhone locked-screen rules. No equalizer, volume fade or YouTube is possible there.
- Fonts: DM Sans, SIL Open Font License. 
