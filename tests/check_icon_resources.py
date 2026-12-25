#!/usr/bin/env python3
from pathlib import Path
import sys

root = Path(__file__).resolve().parents[1]
manifest = (root / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
assert '@mipmap/ic_launcher' in manifest, 'Manifest must reference @mipmap/ic_launcher'
assert 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest, 'Manifest must define roundIcon'
required = [
    root / 'app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml',
    root / 'app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml',
    root / 'app/src/main/res/drawable/ic_launcher_background.xml',
    root / 'app/src/main/res/drawable/ic_launcher_foreground.xml',
    root / 'app/src/main/res/drawable/ic_launcher_monochrome.xml',
]
for path in required:
    assert path.is_file(), f'Missing required adaptive icon resource: {path}'
    text = path.read_text(encoding='utf-8')
    assert text.strip().startswith('<?xml') or '<adaptive-icon' in text or '<vector' in text or '<shape' in text, f'Unexpected resource format: {path}'
print('PASS: adaptive icon resources and manifest references are present')
