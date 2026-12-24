# SimTalk AI agent

Spring registers one `SimulationParser` bean. Call `parse(new SimulationRequest(prompt))`
to get extracted SI values, missing fields, validation errors and a support decision.
The default `MockSimulationParser` runs locally and recognizes explicit metric measurements.

## Enabling Spring AI

Set the following environment variables **before starting the backend**. Only enable
the provider when you have permission to send prompts and incur any charges.

| Variable | Purpose |
| --- | --- |
| `SIMTALK_LLM_ENABLED` | Set to `true` to opt in. The default is off. |
| `SIMTALK_LLM_MODEL` | Exact model ID offered by your provider. |
| `GROQ_API_KEY` | Groq key used only for `api.groq.com`. |
| `OPENAI_API_KEY` | Key for other OpenAI-compatible providers. Groq never uses this key. |
| `SIMTALK_LLM_BASE_URL` | Optional API base, default `https://api.openai.com/v1`. Spring AI appends `/chat/completions`. |

The selected provider receives the key and prompt. Use only a trusted HTTPS
endpoint. HTTP is allowed for local testing on the loopback interface.
Startup and the health check do not make model calls.

If the key or model is missing, or a model call fails, the local parser takes over.
Malformed model replies produce a validation error. Incomplete or unsupported
results stay unsupported. Java calculates the Reynolds number and checks for
water, positive finite measurements and a Reynolds number below 2000.

Run `./mvnw clean verify` from the repository root. The tests use simulated replies
and a local HTTP server. They need no provider credentials.

## Manual Groq Free Plan check

Groq lists `openai/gpt-oss-20b` in its [Free Plan limits](https://console.groq.com/docs/rate-limits).
First confirm your Groq organization is on the Free Plan. The same model can be
billed on other plans. The test cannot verify your billing tier.

Set `GROQ_API_KEY` privately in your shell or IDE environment. Keep it out of
files and command arguments. From the repository root, set the
[Groq endpoint](https://console.groq.com/docs/openai) and model in the same shell.

```bash
export SIMTALK_LLM_ENABLED=true
export SIMTALK_LLM_BASE_URL=https://api.groq.com/openai/v1
export SIMTALK_LLM_MODEL=openai/gpt-oss-20b
```

Run the following command only when ready to send one request to Groq.

```bash
./mvnw -pl ai-agent -Dtest=GroqLiveIT -Dsimtalk.groq.live=true test
```

> Simulate water flowing through a 2 metre pipe with a diameter of 10 mm at 5 cm/s.

The test requires `source() == LLM`, length 2 m, diameter 0.01 m, inlet velocity
0.05 m/s and a Java-calculated Reynolds number of 500. A local or fallback
response has `source() == MOCK` and fails the live check even if the numbers match.
The standard build does not run this test. A skipped test provides no live result.
