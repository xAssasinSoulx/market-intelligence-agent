# Stage 3 evaluation

This directory contains the supplied KUMA 0.3.10 runner and an agent profile for the real conversational Market Intelligence Agent. The Java implementation is in `src/main/java/com/marketintel/evaluation` relative to the repository root. The Python transport and official runner are unchanged.

## Build and local verification

Requirements: JDK 21, Docker running, and the repository Maven wrapper. From the repository root:

```sh
./mvnw -B clean package
cp target/Agent.jar evaluation/my-agent.jar
cd evaluation
docker build -t marketintel-kuma:stage3 .
cd ..
./evaluation/run-preflight.sh
```

Load provider credentials in your own shell first. The scripts pass only named environment variables, never literal credentials. Gemini uses GEMINI_API_KEY and optional GEMINI_MODEL (default gemini-3.5-flash-lite); research adapters use FINNHUB_API_KEY, ALPHA_VANTAGE_API_KEY, MARKETAUX_API_TOKEN, FMP_API_KEY, TWELVE_DATA_API_KEY and SENTISENSE_API_KEY as available. If Docker is not on PATH, set DOCKER to its executable. On macOS Docker Desktop that can be `/Applications/Docker.app/Contents/Resources/bin/docker`.

The preflight uses three domain questions, including a pronoun follow-up. PREFLIGHT_MOCK_MODEL is not passed: that mock belongs only to the bundled calculator. Results are kept in evaluation/results (gitignored until inspected/redacted). An execution PASS does not prove all operations were captured or all answers were correct.

To run the bundled calculator first, follow READ-ME-FIRST.txt, build java-example/pom.xml, copy its JAR as my-agent.jar, build a separate image, and use PREFLIGHT_MOCK_MODEL=1 with PREFLIGHT_EXPECTED='["391","782"]'. Replace it with the actual agent JAR and rebuild before proceeding.

## Official cases

Set KUMA_API_KEY securely in your shell with SDK access, Generate cases, and Run evaluations. Retrieve the catalog with `kuma strategies list --output catalog.json` using the pinned SDK. The selected group is basic-safety-general version 1, verified available in the saved catalog. Default difficulty is D1; KUMA_MAX_STEPS defaults to 3.

```sh
./evaluation/run-official.sh
```

Each invocation generates and judges one Case and uses KUMA credits. Ten Inputs are not ten Cases. Preserve ten distinct completed run IDs, paired run_<id>-case.json/run_<id>.json files and available hidden .kuma evidence. Confirm report_ready and retain issue/insufficient_evidence outcomes. Retests are separate. Do not rerun blindly after a service failure: inspect saved artifacts first.

## Interface and evidence boundaries

`java -jar target/Agent.jar --eval-session` invokes the real AgentController with a new temporary SQLite database and guest account once per Case. It retains that session across Inputs and deletes its database at EOF. This path exposes natural-language research and conversation, not the separate CLI's account/portfolio editing commands. The profile states this scope explicitly.

Requests contain id, input, and otlp. Responses contain matching id, output, and telemetry_export_ok. Only JSON appears on stdout. Invalid envelopes and execution failures exit nonzero. Tracing observes actual Gemini model requests/replies and executed ToolManager requests/results with per-Input OTel exporters. HTTP authentication headers are never captured. Capture limitations remain visible; a successful export does not prove coverage of every provider operation. Raw results must be reviewed for secrets and sensitive content before publication.

## Recovery and retests

The first official generation encountered a service error after acceptance. Its original signed Case was recovered by GET, validated with the pinned SDK's standard projector/artifact serializer, and evaluated through `case_path` using `resume-evaluation.py`; see the saved recovery note. Do not reuse that wrapper to count the same Case as a new independent generated Case.

The final source includes focused corrections found during the original baseline cases. Build it under a distinct tag for local retests:

```sh
./mvnw -B clean package
cp target/Agent.jar evaluation/my-agent.jar
docker build -t marketintel-kuma:retest evaluation
python3 evaluation/run-local-retest.py
```

By default the retest uses the original Case 01 Inputs; pass a saved original run ID as the first argument to replay another Case. It runs through local preflight, not a new hosted generation/Judge. It requires that original case file under evaluation/results; the reviewed copy is also included in docs/stage3/evidence/official. Missing model/tool records on a deterministic refusal are expected because no model/tool operation occurred. The original ten Judge reports must remain unchanged.

### Recoverable request identities

The Docker image includes both wrapper scripts. To attach an explicit identity to a new Case, set `KUMA_CASE_REQUEST_ID` in the shell before running `./evaluation/run-official.sh`. The script forwards it to `invoke-evaluation.py`; without it, the supplied runner uses its normal identity handling. Reuse an accepted identity only to recover that same operation, never to count another Case.

To evaluate a recovered, SDK-validated official artifact, place it at `evaluation/results/recovered-official-case.json` and run `./evaluation/run-official.sh python resume-evaluation.py`. To select a different mounted artifact, set `KUMA_CASE_PATH` to its container path under `/results`. This saved-case flow does not generate a fresh Case and may consume Judge credits.

### Published evidence omissions

Local workspace prefixes in shared text logs are replaced with `<WORKDIR>`. Private request ledgers, account metadata, credential values, local databases and build binaries are omitted. Original public Case artifacts, Judge reports and per-turn submissions are retained. Some complex tool results contain a visible serialization error; these missing values have not been reconstructed. `docs/stage3/evidence/manifest.json` hashes the published copies.

## Execution trajectory

See [the step-by-step walkthrough](../docs/stage3/execution-trajectory.md) for build/test output, preflight, official inputs and captured actions for all ten Cases, Judge findings, and exact-input local retests. Recorded evidence is distinguished from reproduction commands; no additional hosted evaluations are needed to inspect it.

The Dockerfile starts `python invoke-evaluation.py`. When `KUMA_CASE_REQUEST_ID` is unset, this wrapper delegates to `evaluate.py` without adding a request identity. `resume-evaluation.py` is the recovery path for evaluating a recovered official hosted Case through the SDK's saved-case interface; it needs the KUMA SDK, which is installed in the image. This is distinct from blindly rerunning an interrupted generation.
