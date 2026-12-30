#!/usr/bin/env bash
# Runs the Python and Java test suites and prints a pass/fail report.

# Work from the project root (the folder this script lives in).
cd "$(dirname "$0")" || exit 1
[ -f venv/bin/activate ] && source venv/bin/activate

GREEN='\033[0;32m'; RED='\033[0;31m'; NC='\033[0m'
PY_LOG=$(mktemp); JAVA_LOG=$(mktemp)

echo "Running Python tests..."
python3 -m pytest tests -q > "$PY_LOG" 2>&1
PY_CODE=$?

echo "Running Java tests (the first run can take a minute)..."
(cd backend && ./mvnw test) > "$JAVA_LOG" 2>&1
JAVA_CODE=$?

# Pull the one-line summary out of each log.
PY_SUMMARY=$(tail -n 1 "$PY_LOG")
JAVA_SUMMARY=$(grep "Tests run:" "$JAVA_LOG" | grep -v "Time elapsed" | tail -n 1 | sed 's/^\[[A-Z]*\] //')
[ -z "$JAVA_SUMMARY" ] && JAVA_SUMMARY="no test results (build failed before tests ran)"

status() {
  if [ "$1" -eq 0 ]; then printf "${GREEN}PASSED${NC}"; else printf "${RED}FAILED${NC}"; fi
}

echo
echo "================ TEST REPORT ================"
printf "Python (pytest): "; status $PY_CODE; echo "  - $PY_SUMMARY"
printf "Java (JUnit):    "; status $JAVA_CODE; echo "  - $JAVA_SUMMARY"
echo "---------------------------------------------"

# Show details only for the suite that failed.
if [ $PY_CODE -ne 0 ]; then
  echo; echo "Python failure details:"; cat "$PY_LOG"
fi
if [ $JAVA_CODE -ne 0 ]; then
  echo; echo "Java failure details:"; grep -E "^\[ERROR\]" "$JAVA_LOG" | head -30
fi

# Exit code 0 means everything passed, which CI can use later.
if [ $PY_CODE -eq 0 ] && [ $JAVA_CODE -eq 0 ]; then
  printf "${GREEN}RESULT: ALL TESTS PASSED${NC}\n"
  exit 0
else
  printf "${RED}RESULT: SOME TESTS FAILED${NC}\n"
  exit 1
fi