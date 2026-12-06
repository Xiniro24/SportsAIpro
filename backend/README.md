# SportsAIPro secure bet-analysis API

This Cloudflare Worker provides the server-side AI endpoint for the Android bet builder. It keeps the OpenAI API key out of the APK.

## Required Worker secrets / variables

- `OPENAI_API_KEY`: secret containing the OpenAI API key.
- `APP_ACCESS_TOKEN`: a long random secret shared by the app and Worker.
- `OPENAI_MODEL` (optional): model name; defaults to `gpt-4.1-mini`.

Set the first two as Worker secrets in the Cloudflare dashboard. Never commit either value to GitHub or put the OpenAI key in Android resources.

## Endpoint

Deploy this folder's `worker.js` as a Cloudflare Worker, then send:

- Method: `POST`
- Header: `Content-Type: application/json`
- Header: `X-App-Token: <APP_ACCESS_TOKEN>`
- Body: `{"selections":[{"match":"Team A - Team B","market":"Total goles","selection":"Más de 1,5","odds":1.45}]}`

The response contains a `report` object with the combined odds, market-implied probability, risk notes, same-match correlation groups, missing evidence, and an estimated success probability only when the available evidence supports one.

## Important limitations

The endpoint deliberately refuses to invent match statistics or a real success probability from odds alone. To estimate outcomes rigorously, the app/backend must also receive trustworthy match data (recent results, goals, shots, corners, cards, lineups, etc.). The market-implied probability is not an AI prediction and does not remove bookmaker margin.

This worker is source code only. It is not deployed or live until a Worker is created, the secrets are configured, and the Android app is pointed at its deployed URL.
