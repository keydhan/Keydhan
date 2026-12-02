# KeyDhan AI Calling backend

Cloudflare Worker service name: `keydhan-ai-calling`

## Current deployment state
This Worker exposes health and provider-status endpoints. It intentionally refuses outbound calls until a provider-specific call-control adapter and real-time audio bridge are installed and tested. Do not enable outbound calling by bypassing these checks.

## Required bindings
- KV namespace binding: `AI_CALLS` → `KEYDHAN_AI_CALLING_DATA`
- Secrets: `APP_API_TOKEN`, `TELEPHONY_API_KEY`, `VOICE_AGENT_TOKEN`, `WEBHOOK_SECRET`
- Variables: `TELEPHONY_PROVIDER`, `VOICE_AGENT_URL`

## API
- `GET /health` — public health and configuration booleans only.
- `GET /v1/provider/status` — authenticated provider readiness.
- `POST /v1/ai-calls` — authenticated; requires a valid mobile and `consent: true` plus `consentReference`; currently returns 503 until provider and voice adapter are configured.
- `GET /v1/ai-calls/{callId}` — authenticated call lookup.
- `GET /v1/ai-calls/daily-summary?date=YYYY-MM-DD` — authenticated daily summary.
- `POST /v1/provider/webhook` — reserved for provider-signed callbacks; currently disabled pending provider signature adapter.

## Security
Never put provider credentials in the Android app or Git history. Store them as Cloudflare Worker secrets. Verify provider webhook signatures, enforce opt-out/DND and calling-hour rules, and only dial documented-consent enquiries. Keep calls disabled until those checks and the voice media bridge are complete.
