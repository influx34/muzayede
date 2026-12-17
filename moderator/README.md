# Optional custom item generator

The game runs offline by default. Leave the server address empty to use the built-in catalogs and the [on-device scoring model](../training/README.md). For an offline custom round, enter enough distinct items to fill both rosters. Custom lists use local word-based rules.

Version 1.2 uses this service only to fill an empty custom list. It calls a model provider over HTTPS and keeps the provider key on the server. The Android client never sends bids, lineups or player details to the server. Judging always runs locally.

## Run the service

Use Node.js 22 or later. No third-party packages are required.

1. Run `node server.test.mjs` from this directory. The tests use mock responses and make no external model calls.
2. Set the three environment variables below in the server environment. Load the key from a secret manager. Keep it out of the APK, repository and logs.
3. Run `node server.mjs`. The process listens on `127.0.0.1:8787`.
4. Forward `/plan` to that port through an access-controlled HTTPS gateway with a valid TLS certificate. A private network is one option.
5. Enter the gateway's base address in the game's settings, for example `https://game.example.org`. The client appends the route names.

| Variable | Value |
| --- | --- |
| `MODEL_URL` | Full HTTPS URL of the provider's chat completion endpoint |
| `MODEL_NAME` | Model identifier supplied by the provider |
| `MODEL_KEY` | Private bearer token used only by this server |

The example has no user authentication. Restrict network access before connecting a paid provider. The server allows eight model calls per minute and 200 per UTC day across all players. The counters reset when the process restarts. Configure spending limits with the provider as well.

The bundled `chatModel` adapter sends `model`, `messages`, `temperature`, `response_format` and `max_tokens`. It reads a JSON string from `choices[0].message.content`. Replace this adapter to support a different protocol while keeping the mobile API unchanged.

## Mobile API

Both routes accept UTF-8 JSON via POST and return `application/json`. Set `language` to `en` or `tr` for the current round. Older clients that omit the field receive the original `tr` behavior. The server rejects unsupported values and unrecognized fields before contacting the model.

### Generate candidates

`POST /plan` accepts a title, a candidate count from 4 to 28 and the round language.

```json
{"title":"Breakfast menu","count":4,"language":"en"}
```

The four internal groups hold crowd favorites, everyday choices, unexpected picks and playful surprises. Every item must fit the category. For example, a spicy kebab is an unconventional but edible breakfast. Players see only the current item's name.

```json
{
  "groups":[["Pancakes"],["Scrambled eggs"],["Rice porridge"],["Spicy kebab"]],
  "criteria":[
    {"name":"Breakfast fit","weight":30},
    {"name":"Flavor","weight":30},
    {"name":"Variety","weight":20},
    {"name":"Menu balance","weight":20}
  ]
}
```

Groups may differ in size by at most one item. The four positive integer weights must total 100. Preset categories keep their own criteria. The app can request extra candidates to reduce repeats without sharing previous pools. It chooses the exact number of items and fixes their order before the first bid. A manually entered list skips pool generation.

### Legacy roster reviews

The following route is retained for clients through version 1.1. Current Android builds do not call it.

`POST /judge` receives the category title, four criteria, language and two anonymous rosters. The client sorts the items and rosters into a consistent order. Player names, prices, budgets and prior results stay on the device. Online judging includes custom category names and items, so avoid entering sensitive information.

```json
{
  "title":"Breakfast menu",
  "language":"en",
  "criteria":[
    {"name":"Breakfast fit","weight":30},
    {"name":"Flavor","weight":30},
    {"name":"Variety","weight":20},
    {"name":"Menu balance","weight":20}
  ],
  "rosters":[["Pancakes","Scrambled eggs"],["Rice porridge","Spicy kebab"]]
}
```

Return one review per roster in the same order. Each integer score must be between zero and the corresponding criterion weight. The app maps the reviews to the players and computes the totals.

```json
{
  "reviews":[
    {
      "scores":[29,27,16,17],
      "strength":"Sweet pancakes pair well with savory eggs.",
      "weakness":"Fresh fruit would add a lighter note.",
      "comment":"The jury voted for another stack."
    },
    {
      "scores":[22,25,18,14],
      "strength":"The mild porridge balances the heat of the kebab.",
      "weakness":"Both dishes are heavy for an early start.",
      "comment":"That kebab woke us up before the alarm."
    }
  ]
}
```

### Errors and offline fallback

A valid response returns HTTP 200. Invalid input, unknown routes, oversized bodies and unsupported content types return 400, 404, 413 and 415 respectively. The server returns 429 at the call limit and 502 for invalid model output or provider failures. Error responses contain an empty JSON object.

If the service is unavailable or returns an invalid response, the app falls back to its local catalog and scoring rules. For a custom title without a local pool, the app asks for a manual list. The results screen identifies the source of the review.
