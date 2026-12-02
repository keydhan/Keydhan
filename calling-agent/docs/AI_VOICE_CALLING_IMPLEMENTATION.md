# KeyDhan AI Voice Calling — Integration Plan

## Product decision
Build option 2: an AI voice assistant opens in Hindi, then listens and responds naturally during the same customer call. Initial operating target: 20–30 consented enquiry calls per day.

## Current Android work
- The app has an **AI Calling** workspace reachable from the navigation drawer.
- It shows eligible CRM leads, a configurable daily target (20–30), editable opening script, conversation guidance, language selection and customer-safety disclosure.
- Live calling is deliberately disabled until a telephony provider and secure backend are connected.
- No provider credentials or API secrets belong in the Android APK.

## Required production architecture
1. Android app selects eligible leads and submits a call job to KeyDhan backend.
2. Backend validates consent/opt-out state, calling limits and allowed calling hours.
3. Backend asks the selected Indian cloud telephony provider to place the call.
4. Provider streams call audio to a real-time voice service using a supported media-streaming/SIP interface.
5. Voice agent plays the approved Hindi opening, performs speech recognition, generates a short response and synthesizes Hindi speech.
6. Provider webhooks report ringing, answered, completed, failed and duration events.
7. Backend stores call status, transcript/summary, customer answers, callback request and opt-out state.
8. Android app syncs the call result into Room CRM and Excel export.

## Backend API contract (provider-neutral)
- `POST /v1/ai-calls`: create a call job with lead ID, destination, approved script ID and consent reference.
- `GET /v1/ai-calls/{callId}`: fetch current status and outcome.
- `POST /v1/provider/webhook/{provider}`: receive signed provider event callbacks.
- `POST /v1/ai-calls/{callId}/stop`: stop an active call where provider supports it.
- `GET /v1/ai-calls/daily-summary?date=YYYY-MM-DD`: daily attempts, answered, failed, callbacks and opt-outs.

## Voice agent behaviour
- Opening: identify itself as an AI voice assistant calling on behalf of KeyDhan, then ask whether the person is willing to continue.
- Ask one question at a time: loan requirement, business type, business vintage, approximate requirement and convenient callback time.
- Never promise loan approval, eligibility, interest rate, sanction or disbursement.
- If customer declines, apologize, end politely and mark do-not-call/opt-out as required.
- If customer asks for a human, schedule a callback and end or transfer only where supported.
- Handle silence, interruptions, low confidence and language preference; never fabricate customer answers.
- Keep the call short and offer a human callback.

## Compliance and security gates
- Use only valid enquiry leads with documented consent or another legally valid basis confirmed by the business/provider.
- Honour DND/UCC, opt-out, calling-hour, number-series, registration and provider rules applicable to the campaign.
- Provide AI identity and recording/processing notice as required; retain only necessary data.
- Verify webhook signatures and use idempotency keys.
- Store provider API keys only as backend secrets. Never hardcode them in Android, GitHub source or logs.
- Apply daily caps and per-number retry limits; do not repeatedly call unanswered or opted-out numbers.

## Provider onboarding (later)
Select a provider only after checking that it supports outbound business calls, permitted number types, Hindi/Indian-language media streaming or SIP integration, event webhooks, recording/consent controls, DND/consent handling, pricing and required registrations. A basic click-to-call API alone is not sufficient for a two-way AI conversation.

## Not implemented yet
- Live provider connection, real outbound calls, real-time audio streaming, speech-to-text, LLM turn-taking, text-to-speech, webhook server, transcript storage and automatic call outcome sync.
- These require a backend deployment and provider account. The Android screen is a preparation/configuration surface, not a functioning AI caller yet.
