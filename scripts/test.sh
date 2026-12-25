#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac --release 17 -d "$tmp" app/src/main/java/org/widelogic/droidtask/Metrics.java tests/MetricsTest.java
java -cp "$tmp" MetricsTest
javac --release 17 -d "$tmp" app/src/main/java/org/widelogic/droidtask/AppResources.java tests/AppResourcesTest.java
java -cp "$tmp" org.widelogic.droidtask.AppResourcesTest
javac --release 17 -d "$tmp" tests/SourceSyntax.java app/src/main/java/org/widelogic/droidtask/RootShell.java tests/RootShellTest.java
java -cp "$tmp" SourceSyntax app/src/main/java
mkdir -p "$tmp/mock"
cat > "$tmp/mock/su" <<'MOCK'
#!/bin/sh
[ "$1" = '-c' ] || exit 99
case "$2" in
 success) echo 0;;
 failure) echo denied >&2; exit 7;;
 slow) exec sleep 5;;
 *) exit 98;;
esac
MOCK
chmod +x "$tmp/mock/su"
PATH="$tmp/mock:$PATH" java -cp "$tmp" org.widelogic.droidtask.RootShellTest
# CPU counter, cached diagnostic, history and bounded subprocess tests.
javac --release 17 -d "$tmp" app/src/main/java/org/widelogic/droidtask/{Metrics,CpuDiagnostics,DiagnosticCommands}.java tests/CpuDiagnosticsTest.java
java -cp "$tmp" org.widelogic.droidtask.CpuDiagnosticsTest
python3 tests/check_cpu_access.py
python3 tests/check_shizuku_mock.py

python3 tests/check_icon_resources.py
# Read-only boot candidate classification and filtering.
javac --release 17 -d "$tmp" app/src/main/java/org/widelogic/droidtask/StartupPolicy.java tests/StartupPolicyTest.java
java -cp "$tmp" org.widelogic.droidtask.StartupPolicyTest
python3 tests/check_startup.py
