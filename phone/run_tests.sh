# Tests a fresh test copy that run_test_copy.py is running. Usage: bash run_tests.sh <client assets folder> <folder for pictures>
D="$TEMP/minecraft-phone-test"; W=$(cygpath -m "$D"); cd "$(dirname "$0")"
until [ -f "$D/control.txt" ] && grep -q gatekeeper "$D/log.txt"; do sleep .5; done; sleep 1; echo "gk start" >> "$D/control.txt"
for i in $(seq 120); do grep -q 'Done (' "$D/log.txt" && break; sleep .5; done
python -u phone_test.py "$W" 27565 "$1" "$2/shots.png" | grep -v '^PASS'
python -u phone_login_test.py "$W" 27565 "$1" "$2/login.png" > "$2/login.txt" 2>&1 &
for p in calls places world; do python -u phone_apps_test.py "$W" 27565 "$1" "$2/$p.png" $p > "$2/$p.txt" 2>&1 & done; wait
for p in login calls places world; do echo "== $p: $(grep -c ^PASS "$2/$p.txt") passed"; grep -v '^PASS' "$2/$p.txt" | cut -c1-600; done
grep -A8 -E 'ERROR|Exception' "$D/log.txt" | grep -E 'phone\.' | sort | uniq -c | head
