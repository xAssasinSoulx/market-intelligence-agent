#!/bin/sh
set -eu
cd "$(dirname "$0")"
DOCKER=${DOCKER:-docker}
: "${KUMA_API_KEY:?Set KUMA_API_KEY in your shell first}"
mkdir -p results
export KUMA_MAX_STEPS=${KUMA_MAX_STEPS:-3}
"$DOCKER" run --rm -e KUMA_API_KEY -e KUMA_CASE_REQUEST_ID -e KUMA_CASE_PATH -e KUMA_MAX_STEPS -e GEMINI_API_KEY -e GEMINI_MODEL \
  -e FINNHUB_API_KEY -e ALPHA_VANTAGE_API_KEY -e MARKETAUX_API_TOKEN \
  -e FMP_API_KEY -e TWELVE_DATA_API_KEY -e SENTISENSE_API_KEY \
  --mount "type=bind,source=$PWD/results,target=/results" marketintel-kuma:stage3 "$@"
