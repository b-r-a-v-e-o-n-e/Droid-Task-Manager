#!/usr/bin/env python3
"""Apply the 1.4.0 changes only to matching 1.3.0 files or already updated files."""
import hashlib
import json
from pathlib import Path
import shutil
import sys
import tempfile

src, dst = (Path(p).resolve() for p in sys.argv[1:])
for name in ('settings.gradle', 'build.gradle', 'app/build.gradle'):
    if not (dst / name).is_file():
        sys.exit(f'Missing {name}: choose the actual project root.')
manifest = json.loads((src / 'scripts/update-manifest.json').read_text())

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

pending = []
for relative, old in manifest.items():
    a, b = src / relative, dst / relative
    if not a.is_file():
        sys.exit(f'Missing package file: {relative}')
    if any(p.is_symlink() for p in (b, *b.parents) if p != dst.parent):
        sys.exit(f'Refusing symbolic link: {relative}')
    if b.exists() and not b.is_file():
        sys.exit(f'Not a regular file: {relative}')
    current = digest(b) if b.exists() else None
    if current == digest(a):
        continue
    if current != old:
        sys.exit(f'Local change or different base version: {relative}. No files changed; merge manually.')
    pending.append((a,b))
if not pending:
    print('Already up to date.')
    sys.exit(0)
backup = Path(tempfile.mkdtemp(prefix='droidtask-1.4.0-backup-'))
for _, b in pending:
    if b.exists():
        saved = backup / b.relative_to(dst)
        saved.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(b,saved)
print(f'Backup directory: {backup}')
for a,b in pending:
    b.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(a,b)
    print(f'Updated {b.relative_to(dst)}')
print('Review git diff, commit and push. Start a new manual workflow run.')
