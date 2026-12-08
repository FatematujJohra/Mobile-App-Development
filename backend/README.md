# AI chat backend

The Android app sends chat history to `POST /api/chat`. This server keeps the
Gemini API key out of the app, limits request sizes and message lengths, and
returns `{ "reply": "..." }`.

## Run locally

1. Install Node.js 20 or newer.
2. Create a Gemini API key in Google AI Studio. In this directory, copy
   `.env.example` to `.env` and set `GEMINI_API_KEY`.
3. Run `npm install`, then `npm start`.
4. Confirm the service is running at `http://localhost:3000/health`.
5. Run the Android app in an emulator; its debug build uses
   `http://10.0.2.2:3000` by default.

Gemini API availability, free quota, and pricing depend on your account,
region, and current Google AI Studio terms. Check the quotas shown for your
project; do not assume usage is unlimited or always free.

To run the backend in Docker, build with `docker build -t ai-diet-chat ./backend`
from the project root, then run it with
`docker run --rm -p 3000:3000 --env-file backend/.env ai-diet-chat`.

For a physical phone, set `AI_CHAT_BASE_URL` in the project-level
`gradle.properties` to the computer's reachable server URL, for example
`AI_CHAT_BASE_URL=http://192.168.1.10:3000`. This is for local debug use only.
For release builds, deploy the backend over HTTPS and set that HTTPS URL as
`AI_CHAT_BASE_URL`; never put the Gemini API key in Android resources or code.
