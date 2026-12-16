#!/usr/bin/env bash
# Shared progress timing for multi-run experiment scripts.
#
# Usage:
#   TOTAL_RUNS=12
#   RUN=0
#   experiment_timing_init
#   start_run() { experiment_timing_start "$*"; }
#
# Each call prints the existing "Run X of Y starting" progress line. Beginning
# with Run 2, it also reports the previous measured run duration, the average
# measured duration so far, an estimate for all remaining run slots, and the
# local clock time at which the experiment should finish.
#
# Calls whose description starts with "SKIP " are excluded from the duration
# average so resume-mode bookkeeping does not make later ETAs artificially low.

format_experiment_duration() {
  local total_seconds="${1:-0}"
  (( total_seconds < 0 )) && total_seconds=0

  local hours=$((total_seconds / 3600))
  local minutes=$(((total_seconds % 3600) / 60))
  local seconds=$((total_seconds % 60))

  if (( hours > 0 )); then
    printf '%dh %02dm %02ds' "$hours" "$minutes" "$seconds"
  elif (( minutes > 0 )); then
    printf '%dm %02ds' "$minutes" "$seconds"
  else
    printf '%ds' "$seconds"
  fi
}

format_experiment_eta() {
  local epoch="$1"
  date -d "@$epoch" '+%a %b %d %I:%M %p'
}

experiment_timing_init() {
  : "${TOTAL_RUNS:?TOTAL_RUNS must be set before experiment_timing_init}"
  : "${RUN:=0}"

  EXPERIMENT_TIMING_LAST_START=0
  EXPERIMENT_TIMING_LAST_WAS_SKIP=0
  EXPERIMENT_TIMING_MEASURED_SECONDS=0
  EXPERIMENT_TIMING_MEASURED_RUNS=0
}

experiment_timing_start() {
  local description="$*"
  local now
  now="$(date +%s)"

  if (( EXPERIMENT_TIMING_LAST_START > 0 )); then
    local previous_seconds=$((now - EXPERIMENT_TIMING_LAST_START))

    if (( EXPERIMENT_TIMING_LAST_WAS_SKIP == 0 )); then
      EXPERIMENT_TIMING_MEASURED_SECONDS=$((EXPERIMENT_TIMING_MEASURED_SECONDS + previous_seconds))
      EXPERIMENT_TIMING_MEASURED_RUNS=$((EXPERIMENT_TIMING_MEASURED_RUNS + 1))

      local average_seconds=$((EXPERIMENT_TIMING_MEASURED_SECONDS / EXPERIMENT_TIMING_MEASURED_RUNS))
      # RUN is still the number of the run that just completed. Therefore this
      # includes the run about to start plus every later run slot.
      local remaining_runs=$((TOTAL_RUNS - RUN))
      local remaining_seconds=$((average_seconds * remaining_runs))
      local eta_epoch=$((now + remaining_seconds))

      echo
      printf 'Previous run took %s; average %s/run; estimated remaining %s; ETA %s\n' \
        "$(format_experiment_duration "$previous_seconds")" \
        "$(format_experiment_duration "$average_seconds")" \
        "$(format_experiment_duration "$remaining_seconds")" \
        "$(format_experiment_eta "$eta_epoch")"
    fi
  fi

  RUN=$((RUN + 1))
  EXPERIMENT_TIMING_LAST_START="$now"
  if [[ "$description" == SKIP\ * ]]; then
    EXPERIMENT_TIMING_LAST_WAS_SKIP=1
  else
    EXPERIMENT_TIMING_LAST_WAS_SKIP=0
  fi

  echo
  echo "================================================================"
  echo "Run $RUN of $TOTAL_RUNS starting: $description"
  echo "================================================================"
}

experiment_timing_finish() {
  local description="${*:-Experiment phase complete}"
  local now
  now="$(date +%s)"

  if (( EXPERIMENT_TIMING_LAST_START > 0 )) && (( EXPERIMENT_TIMING_LAST_WAS_SKIP == 0 )); then
    local final_seconds=$((now - EXPERIMENT_TIMING_LAST_START))
    EXPERIMENT_TIMING_MEASURED_SECONDS=$((EXPERIMENT_TIMING_MEASURED_SECONDS + final_seconds))
    EXPERIMENT_TIMING_MEASURED_RUNS=$((EXPERIMENT_TIMING_MEASURED_RUNS + 1))

    local average_seconds=$((EXPERIMENT_TIMING_MEASURED_SECONDS / EXPERIMENT_TIMING_MEASURED_RUNS))
    echo
    printf 'Final run took %s; average %s/run; measured phase total %s\n' \
      "$(format_experiment_duration "$final_seconds")" \
      "$(format_experiment_duration "$average_seconds")" \
      "$(format_experiment_duration "$EXPERIMENT_TIMING_MEASURED_SECONDS")"
  fi

  echo
  echo "================================================================"
  echo "$description"
  echo "================================================================"
}
