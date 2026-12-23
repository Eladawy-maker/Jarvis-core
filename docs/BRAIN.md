# The brain behind the app, and the 500 it was returning

The app posts every turn to a Cloudflare Worker:

```
POST https://jarvis-ai-server.astrogame373.workers.dev/chat
{ "text": "<what he said> \n\n <device capabilities note>" }
-> { "success": true, "engine": "Groq + ElevenLabs", "reply": "...", "audioBase64": "..." }
```

The Worker asks a Groq model for the reply and ElevenLabs for the audio. The
Worker's source is not in any repository: it lives in the Cloudflare dashboard.

## What the 500 actually was

Every failed turn came back as:

```
HTTP 500
{"success":false,"error":"Rate limit reached for model `openai/gpt-oss-120b` in
organization `org_01m7p9...` service tier `on_demand` on tokens per minute
(TPM): Limit 8000, Used 6587, Requested 3997. Please try again in 19.38s."}
```

So it is not the model name, not the Worker's variables and not the Gemini key:
it is Groq's free on-demand **tokens-per-minute** limit for
`openai/gpt-oss-120b`, which is **8,000 TPM**.

The reason it hit the cap on every second turn is `max_tokens`. A two-word
request (`{"text":"قول تمام"}`) still asks Groq for **3,462 to 3,997 tokens**,
because the Worker sets a completion budget of roughly 3,500 tokens per call.
Two turns inside the same minute therefore exceed 8,000, and the second one is
refused before the model is even called. Measured from here:

| request | Groq tokens requested | result |
| --- | --- | --- |
| `{"text":"قول تمام"}` alone | 3,462 | 500, rate limited |
| same, 25 s later | 3,462 | 200, reply "تمام." + audio |
| immediately after | 3,462 | 500, "try again in 8s" |

The Worker also turns Groq's 429 into its own 500, which is why the app could
only say "خطأ في السيرفر http500".

## What has to change in the Worker

1. **A spoken assistant needs a short answer.** Set `max_tokens` to about
   **400** instead of ~3,500. One turn then costs ~450 tokens, so the 8,000 TPM
   window holds roughly fifteen turns a minute instead of one.
2. **Do not turn a 429 into a 500.** Pass the status through (or map it to 429)
   with a short Arabic message, so the app can say "السيرفر مزحوم" instead of
   "خطأ في السيرفر".
3. **Retry inside the Worker** when Groq answers 429: read `retry-after` (or the
   "try again in Xs" in the body), wait, and retry once. A turn that would have
   failed becomes a slightly slower turn.
4. If the volume is really more than fifteen turns a minute, the options are
   Groq's Dev tier, a different model with a higher free TPM, or a second
   provider as a fallback.

## What the app does about it now

`MainActivity` reads the response body instead of discarding it:

- A rate-limit answer is recognised from the body, the wait it names is parsed
  (3-30 s) and the request is retried **once** after that wait, so a burst of
  turns costs a few seconds instead of an error.
- If it still fails, the message is a sentence in Arabic ("السيرفر مزحوم دلوقتي.
  استنى نص دقيقة وجرب تاني.") rather than "HTTP 500".

The app cannot raise Groq's limit: that number lives in the Worker and in the
Groq account.
