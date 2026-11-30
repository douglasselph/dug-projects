#!/usr/bin/env bash
# Create a diagnostic snapshot; use --help for exact default contents,
# optional asset paths, and full-asset/docs modes. Implementation: tts_workflow.sh.
set -euo pipefail
exec "$(dirname "$0")/tts_workflow.sh" pack "$@"
