# ASHA Saathi

A voice-first **fieldwork copilot** for India's ASHA workers. She speaks a visit the way she'd describe it out loud; the app extracts the fields, checks them against configured clinical rules, remembers the household, tells her who needs attention next, and turns a referral into a handover sheet the ANM can read.

Covers maternal care, newborn and young-child visits, child immunization, TB symptom screening, family planning, and adult NCD/CBAC screening.

Built for the Build for Bharat hackathon, theme: Healthcare access.

## Run it

```bash
git clone <this-repo>
cd asha-saathi
docker compose up --build
```

Frontend: **http://localhost:3000** · Backend health: **http://localhost:8080/api/health**

**No keys needed.** The app seeds a synthetic village and every core feature works offline of any AI service: parsing, danger-sign rules, schedules, household history, follow-up prioritisation, the query engine, the ANM handover sheet and the claim sheet.

### Without Docker

```bash
cd backend && mvn spring-boot:run
cd frontend && npm install && npm run dev
```

## The experience

**SPEAK → UNDERSTAND → VERIFY → ACT → REMEMBER → FOLLOW UP**

| Screen | What it does |
|---|---|
| **Ghar (Dashboard)** | Greeting, one big "record a visit" action, counts for overdue / high-priority / pending referrals / completed today, household search, recent activity |
| **Bolkar (Voice copilot)** | Mic with recording timer and listening indicator, language chips (Hindi/Marathi/English), text fallback, example utterances, spoken read-back, spoken yes/no confirmation, **spoken correction** |
| **Aaj (Follow-ups)** | Due visits sorted high-risk first then most overdue; immunization and NCD screening appear here too; ask-your-data box |
| **Risk** | High-risk list for the ANM, plus the full append-only audit trail |
| **Hisaab** | Monthly activity counts and CSV export, with unverified rates never totalled |
| **History** (drill-down) | Household memory: profile, last-known vitals **with the date each was taken**, full visit timeline |
| **Handover** (drill-down) | Printable ANM referral summary citing the exact rule and rules-version that fired |
| **Demo** (header button) | Scripted walkthrough through the real backend, plus a reset to a clean village |

## Clinical safety: strict separation

Non-negotiable, and enforced in code rather than trusted to a prompt:

- **AI extracts. Deterministic Java rules decide.** `RulesEngine` is the only code path that produces a RED/AMBER flag, reading thresholds from `clinical-rules.json`. No model output reaches a clinical decision.
- **Grok can only fill a field that is still blank.** It can never overwrite a rule-extracted value, has no severity concept in its output schema, and every symptom/action code it returns is filtered against the parser's fixed vocabulary before storage.
- **Never guesses a blank.** No BP heard means no BP stored, and a question appears instead.
- **Unknown is never normal.** A visit with no measurement is flagged for ANM review, not passed quietly.
- **Current vs historical is separated.** "Pichhli baar wajan 2.4 kilo tha" is pulled out, shown as context, and never written into today's weight or fed to the rules engine.
- **Mother vs newborn is separated.** During a newborn visit, "maa ko bukhar hai" is kept as a note against the mother rather than folded into the baby's record and rule evaluation.
- **Negation is handled carefully.** "Bukhar nahi hai" is not a fever — but "doodh nahi pi raha" (not feeding) is correctly kept as the danger sign it names, because the negation check excludes the cue phrase itself.
- **Every field is badged** on the confirm screen: `extracted` / `AI` / `corrected` / `manual`.
- **Every alert cites its source** and rules version.
- **Append-only audit** of every save, edit, auto-flag and follow-up completion.
- **Duplicate guard**: the same sentence for the same person and kind within 15 seconds returns the existing record instead of creating a second visit.

## Conversational correction

With a draft open, tap **"Bolkar thik karein"** and say the fix. It is applied to the *same* draft, never creating a second visit, and rules re-run immediately:

```
"Nahi, naam Sunita nahi, Suman hai."      -> name replaced
"Bachcha 7 din ka nahi, 9 din ka hai."    -> age replaced
"BP 150 by 100 tha."                      -> BP replaced
```

A correction is the one place a later value is allowed to overwrite an earlier one — she just said the earlier one was wrong. Each change is logged in notes and badged `corrected`.

## Ask your field data

Answers come from real repository queries, with the supporting records returned alongside:

```
"Kitni visits pending hain?"      "Kaunse referrals pending hain?"
"Sunita ki last visit kab hui?"   "Sunita ka BP kitna tha?"
"Kaunse bachchon ka teeka due hai?"  "Is mahine kitne HBNC visits hue?"
```

If nothing is recorded, it says so rather than inventing a number.

## Optional AI (both off by default)

| Variable | Purpose | Without it |
|---|---|---|
| `GROQ_API_KEY` | Fills fields the rules left blank on unusual sentences | App runs rules-only, banner says so |
| `LLM_MODEL` | Default `openai/gpt-oss-20b` | — |
| `GROQ_API_KEY` | Groq Whisper cloud transcription | Browser Web Speech API is used (the default path) |
| `GROQ_STT_MODEL` | Default `whisper-large-v3-turbo` | — |
| `ASHA_STATE` | Picks incentive rate config, default `MH` | — |

No keys appear in frontend code; all AI calls are server-side.

## Architecture

```
frontend (React 18 + Vite, port 3000)
   |  Web Speech API in, speechSynthesis out, /api proxied to backend
   v
backend (Java 21, Spring Boot 3.3.4, port 8080)
   |- VoiceParser        multi-sentence Hindi/Marathi/Hinglish/English -> fields
   |                     + historical split, mother/baby subject, corrections
   |- GrokAssist         optional gap-filler, fields only, no key = no-op
   |- ExtractionService  merges Grok output, never overwrites a rule-found value
   |- RulesEngine        clinical-rules.json -> RED / AMBER / INFO flags
   |- ScheduleService    ANC/HBNC/HBYC/immunization/NCD due list
   |- HistoryService     household memory + last-known vitals with dates
   |- HandoverService    ANM referral summary with rule + source citation
   |- QueryService       deterministic answers over saved records
   |- VisitService       confirm -> save -> audit -> claim codes, duplicate guard
   |- ClaimService       monthly tally + CSV export
   `- SpeechToTextService optional Groq Whisper (browser STT is the default)
   H2 in-memory, seeded with a synthetic village
```

### Configuration lives in files, not code

- `clinical-rules.json` — thresholds, severity, wording, **source**, which intents each rule applies to
- `schedule.json` — ANC months, HBNC/HBYC days, UIP immunization schedule, NCD interval
- `incentives.json` — state, rates, and which rates are confirmed
- `demo-script.json` — the judge walkthrough

## API

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/health` · `/api/status` · `/api/config` | Liveness, connectivity strip, rules/AI status |
| POST | `/api/parse` | Sentence → draft with flags, questions, provenance |
| POST | `/api/parse/correct` | Spoken correction applied to an open draft |
| POST | `/api/preview` | Re-run rules after an edit |
| POST | `/api/visits` | Save a confirmed draft (duplicate-guarded) |
| GET | `/api/beneficiaries/{id}/history` | Household memory + timeline |
| GET | `/api/due` · POST `/api/due/complete` | Follow-up list; mark done with audit entry |
| GET | `/api/handover/{visitId}` | ANM referral summary |
| POST | `/api/ask` | Query engine over saved records |
| GET | `/api/high-risk` · `/api/audit` · `/api/claims` · `/api/claims/export.csv` | Lists, trail, claim sheet |
| POST | `/api/transcribe` | Optional cloud STT (clear status when disabled) |
| GET | `/api/demo/script` · POST `/api/demo/reset` | Judge walkthrough and reset |

## Three-minute demo script

1. **(0:00)** Dashboard — "She opens the app: 4 overdue, 2 high-risk, today's work at a glance." Point out the **DEMO DATA** badge and the status strip showing Grok is off.
2. **(0:20)** Tap the mic, say: *"Aaj Rekha ke ghar gayi, aath mahine ka garbh, BP 160 by 100, sir mein dard aur sujan hai."*
3. **(0:45)** Confirm card appears: fields badged `extracted`, a **RED** flag citing the MCP card and rules version. The phone reads it back.
4. **(1:05)** Say *"BP 150 by 100 tha"* via **Bolkar thik karein** — the same draft updates, badge flips to `corrected`, rules re-run.
5. **(1:25)** Say *"haan sahi hai"* — saved hands-free. Rekha moves onto the high-risk list.
6. **(1:45)** Open her **History** — timeline and last-known vitals with dates.
7. **(2:05)** Open **ANM Handover** from that visit — printable summary with the rule, its source, and what's missing.
8. **(2:25)** Multi-sentence test: *"Pooja ke bachche ki visit, 7 din ka hai, doodh pee raha hai, lekin maa ko bukhar hai. Pichhli baar wajan 2.4 kilo tha."* Show that the mother's fever and the past weight are **both held separately** from the baby's current record.
9. **(2:50)** Ask: *"Kaunse referrals pending hain?"* — answered from saved records, with the records shown.

## What works without any key

Everything above. All nine demo steps.

## What needs a key

- Groq GPT OSS gap-filling on uncertain sentences (`GROQ_API_KEY`) — the "AI se madad lijiye" button
- Cloud Whisper transcription (`GROQ_API_KEY`) — not required; browser STT is the default

## Known limitations (stated plainly)

- **Not offline.** Browser speech recognition sends audio to the browser vendor's cloud service. Neither speech path runs on the phone. The app does not claim offline capability; H2 is in-memory and resets on restart.
- **The waveform is a listening indicator**, a CSS animation tied to recording state — not real microphone amplitude.
- **The Groq Whisper and GPT OSS paths require a live API-key test after deployment.** It was written without network access to test against the live API; verify before relying on it.
- **Subject attribution is a heuristic**, catching explicit markers like "maa ko" / "bachche ko". It is not a full semantic parser and subtler phrasing can still be misattributed.
- **Build not executed here.** This was developed without a JVM, npm registry or network, so `mvn package` and `npm run build` have not been run. Logic was verified by hand-review plus Python replicas of the parsing and rules code. **Run the first build yourself.**
- **No automated test suite yet.** Unit/integration tests are the next priority.
- **Incentive rates are not universal.** Only rates marked verified are totalled; the rest show counts and say to confirm with the state order.
- **Clinical rules require review.** Thresholds are drawn from the sources listed below and each carries a `source` field, but this prototype has not been clinically validated.

## Data and privacy

Seeded names, villages and readings are invented. No real patient data. Field deployment would require consent, encryption at rest, per-ASHA accounts and offline sync — on the roadmap, not in this prototype. The app has no supervisor dashboard or location tracking by deliberate design: reporting shows those are what made existing apps a burden rather than a help.

## Sources

- Mother and Child Protection Card, MoHFW, 2018
- ASHA job aid for home visits (newborn and young child), MoHFW
- Universal Immunization Programme schedule, MoHFW
- NTEP presumptive TB case definition
- CBAC / NPCDCS screening thresholds
- NHM ASHA incentive list

## Deploying to a free host

The repo ships two ways to run:

| File | Purpose |
|---|---|
| `docker-compose.yml` | Local / judging: two containers, UI on **3000**, API on **8080** |
| `Dockerfile` (repo root) | Hosting: **one** container, React built into Spring Boot's static folder, everything on one port |

Most free hosts run a single container, which is what the root `Dockerfile` is for. In production the UI and `/api` share an origin, so no proxy or CORS setup is needed.

### Render (free, no card)

1. Push this repo to GitHub (public).
2. On render.com: **New → Blueprint**, select the repo. It reads `render.yaml`.
3. Click apply. First build takes roughly 10 minutes (Maven downloads dependencies).
4. You get a URL like `https://asha-saathi.onrender.com`.

Free instances sleep after inactivity, so the first visit after a pause takes ~50 seconds to wake. Open the link once before anyone reviews it.

No environment variables are required. `GROQ_API_KEY` is optional and can be left blank.

### Test the hosted build locally first

```bash
docker build -t asha-saathi .
docker run -p 8080:8080 asha-saathi
# open http://localhost:8080
```

If that works, the host will work.
