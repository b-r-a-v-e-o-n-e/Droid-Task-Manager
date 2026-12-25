#!/usr/bin/env bash
# Migrate a local clone to the single Android workflow; never commit or push.
set -euo pipefail
source_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
target=${1:?Usage: bash scripts/update-ci.sh /path/to/existing/repository}
python3 - "$source_dir" "$target" <<'PY'
import re, shutil, sys, tempfile
from pathlib import Path
src, dst = (Path(s).resolve() for s in sys.argv[1:])
for name in ('settings.gradle', 'build.gradle', 'app/build.gradle', 'scripts/test.sh'):
    if not (dst / name).is_file():
        sys.exit(f'Missing {name} in {dst}. Select the actual project root; do not upload a nested project.')
workflow = dst / '.github/workflows'
if any((dst / x).is_symlink() for x in ('.github', '.github/workflows', 'README.md', 'CI-FIX.md', '.gitignore')):
    sys.exit('Refusing to overwrite symbolic links. Inspect the repository manually.')
workflow.mkdir(parents=True, exist_ok=True)
backup = Path(tempfile.mkdtemp(prefix='droidtask-ci-backup-'))
print(f'Backup directory: {backup}')
def save(p):
    if p.exists():
        b = backup / p.relative_to(dst)
        b.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(p, b)

def install(relative):
    p, replacement = dst / relative, src / relative
    if p.is_file() and p.read_bytes() == replacement.read_bytes():
        return
    save(p)
    shutil.copy2(replacement, p)
    print(f'Updated {relative}')

for p in sorted(workflow.iterdir()):
    if p.suffix.lower() not in ('.yml', '.yaml') or not p.is_file():
        continue
    if p.is_symlink():
        print(f'WARNING: symbolic link skipped: {p.name}')
        continue
    if p.name == 'android.yml':
        continue
    text = p.read_text(encoding='utf-8', errors='replace')
    # Detect the exact obsolete Android template and previous release workflow.
    legacy = p.name in ('release-signing.yml', 'release-signing.yaml') or (
        'gradlew' in text and re.search(r'(?i)assemble(?:Debug|Release)?|name:\s*Android CI|chmod\s+\+x\s+(?:\./)?gradlew', text)
        and re.search(r'(?i)android|assemble(?:Debug|Release)', text))
    if legacy:
        save(p)
        p.unlink()
        print(f'Removed legacy workflow: {p.name}')
    elif re.search(r'(?i)gradlew|assembleDebug|assembleRelease|setup-gradle', text):
        print(f'WARNING: inspect additional Gradle workflow manually: {p.name}')

if (workflow / 'android.yml').is_symlink():
    sys.exit('Refusing to replace symbolic-link android.yml')
for relative in ('.github/workflows/android.yml', 'README.md', 'CI-FIX.md'):
    install(relative)
ignore = dst / '.gitignore'
existing = ignore.read_text() if ignore.exists() else ''
required = [line for line in (src / '.gitignore').read_text().splitlines() if line and not line.startswith('#')]
missing = [line for line in required if line not in existing.splitlines()]
if missing:
    save(ignore)
    ignore.write_text(existing.rstrip('\n') + '\n' + '\n'.join(missing) + '\n')
    print('Updated .gitignore without removing existing rules')
print('Done. Review git status and git diff, commit, push, and start a NEW workflow run.')
PY
