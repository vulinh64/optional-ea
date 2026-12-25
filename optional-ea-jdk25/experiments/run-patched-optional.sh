#!/usr/bin/env bash
# Does the merge in Optional.filter keep Optionals alive? Runs nullChecks and optionalChain against
# the JDK's own Optional and three patched versions (see PatchOptional.java).
#
# Needs `mvn package` first, and a JDK 25 with lib/src.zip. Takes about 13 minutes.
# Usage: experiments/run-patched-optional.sh [results directory]
#   CPUS=0-3  CPUs to pin to; set it to an empty string to turn pinning off.
set -euo pipefail

cd "$(dirname "$0")/.."

java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
results="${1:-target/patched-optional/results}"
patches="target/patched-optional" # relative, so the raw results don't contain local paths
cpus="${CPUS-0-3}"

pin=()
if [[ -n "$cpus" ]]; then
  pin=(taskset -c "$cpus")
fi

mkdir -p "$results"
"$java" experiments/PatchOptional.java "$patches"

run() {
  local version="$1"
  shift
  "${pin[@]}" "$java" -jar target/benchmarks.jar \
    'OptionalVsNullCheckBenchmark\.(nullChecks|optionalChain)$' \
    -p scenario=BAD_POSTAL,COMBINATIONS,EACH_CASE,MOSTLY_VALID \
    -prof gc -rf json -rff "$results/$version.json" "$@"
}

run stock
for version in control filter of-nullable; do
  run "$version" -jvmArgsAppend "--patch-module=java.base=$patches/$version/classes"
done
