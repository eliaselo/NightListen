# NightListen web app (iPhone)
Song player plus a YouTube Video tab, plain HTML/CSS/JS, no build step. `public/` is hosted as files, `worker/index.js` answers `/api/` (YouTube search and video names). Live: https://nightlisten.elajazz.workers.dev
- `node icons.cjs` redraws the icons from `icon.svg`; `node test.cjs` runs the browser check (needs sample files in /tmp/s, see its list); `node test-video.cjs` checks the Video tab against a fake YouTube.
- On every release replace `__VERSION__` in `public/sw.js` with a new value in the uploaded copy, or phones keep the old app.
- The web address must not change: each phone's songs are tied to it.
- `player.js` explains the iPhone locked-screen rules. No equalizer or volume fade is possible there.
- Fonts: DM Sans, SIL Open Font License. 
- `python3 deploy.py stamp <version>` makes a stamped copy and prints the file list for Cloudflare's assets-upload-session; `python3 deploy.py send <answer.json>` uploads the files and prints the token for the script upload. Send the script with `run_worker_first: ["/api/*"]`, an ASSETS binding and `keep_bindings: ["secret_text"]`, or the YouTube key is lost.
- Search needs a YouTube Data API v3 key as the Worker secret `YOUTUBE_KEY`. Free limit: 100 searches a day for everyone together (answers are remembered for 12 hours). Without the key, pasted links still play.
- YouTube's rules: use their player as it is, at least 200x200, nothing drawn over it, no playing while hidden, and send the Referer header.
