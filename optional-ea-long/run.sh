#!/usr/bin/env bash
# Runs the same jar on JDK 25, then on JDK 28 with preview off and on (value classes).
#
# Needs `mvn package` first. Takes about 16 minutes, or 5 without JDK 28.
# Usage: ./run.sh [results directory]
#   JAVA_25=...  java command for JDK 25; default: the one in JAVA_HOME or on the PATH
#   JAVA_28=...  java command for JDK 28 early access; those two runs are skipped if it isn't set
#   CPUS=0-3     CPUs to pin to; set it to an empty string to turn pinning off
set -euo pipefail

cd "$(dirname "$0")"

java_25="${JAVA_25:-${JAVA_HOME:+$JAVA_HOME/bin/}java}"
java_28="${JAVA_28:-}"
results="${1:-target/results}"
cpus="${CPUS-0-3}"

pin=()
if [[ -n "$cpus" ]]; then
  pin=(taskset -c "$cpus")
fi

mkdir -p "$results"

run() {
  local name="$1" java="$2"
  shift 2
  "${pin[@]}" "$java" "$@" -jar target/benchmarks.jar -prof gc -rf json -rff "$results/$name.json"
}

run jdk25 "$java_25"
if [[ -n "$java_28" ]]; then
  run jdk28-no-preview "$java_28"
  run jdk28-preview "$java_28" --enable-preview
else
  echo "JAVA_28 isn't set: skipped the JDK 28 runs."
fi
