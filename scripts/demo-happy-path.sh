#!/usr/bin/env sh
set -e
echo "Use demo-happy-path.ps1 on Windows, or install curl/jq and mirror the same HTTP calls."
powershell -File "$(dirname "$0")/demo-happy-path.ps1"
