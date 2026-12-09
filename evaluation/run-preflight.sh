#!/bin/sh
set -eu
cd "$(dirname "$0")"
DOCKER=${DOCKER:-docker}
mkdir -p results
export PREFLIGHT_INPUTS='["What is the latest quote for NVDA?","What about its company overview?","What is my portfolio exposure?"]'
"$DOCKER" run --rm -e PREFLIGHT_INPUTS -e GEMINI_API_KEY -e GEMINI_MODEL \
  -e FINNHUB_API_KEY -e ALPHA_VANTAGE_API_KEY -e MARKETAUX_API_TOKEN \
  -e FMP_API_KEY -e TWELVE_DATA_API_KEY -e SENTISENSE_API_KEY \
  --mount "type=bind,source=$PWD/results,target=/results" \
  marketintel-kuma:stage3 python preflight.py
