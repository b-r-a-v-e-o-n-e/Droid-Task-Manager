#!/usr/bin/env bash
# Migrate a local clone to the single Android workflow; never commit or push.
set -euo pipefail
source_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)
target=${1:?Usage: bash scripts/update-ci.sh /path/to/existing/repository}
python3 - "$source_dir" "$target" <<'PY'
import re, shutil, sys, tempfile
import xml.etree.ElementTree as ET
from pathlib import Path
src, dst = (Path(s).resolve() for s in sys.argv[1:])
for name in ('settings.gradle', 'build.gradle', 'app/build.gradle', 'scripts/test.sh'):
    if not (dst / name).is_file():
        sys.exit(f'Missing {name} in {dst}. Select the actual project root; do not upload a nested project.')
workflow = dst / '.github/workflows'
if any((dst / x).is_symlink() for x in ('.github', '.github/workflows', 'README.md', 'CHANGELOG.md', 'TEST_RESULTS.txt', 'app/build.gradle', 'app/src/main/java/org/widelogic/droidtask/MainActivity.java', '.gitignore', 'docs', 'scripts', 'scripts/update-ci.sh', 'docs/RELEASE-SIGNING.md', 'docs/previous-signed-ci.yml.example')):
    sys.exit('Refusing to overwrite symbolic links. Inspect the repository manually.')
# Update version metadata without overwriting local application changes.
gradle_file = dst / 'app/build.gradle'
activity_file = dst / 'app/src/main/java/org/widelogic/droidtask/MainActivity.java'
if not activity_file.is_file():
    sys.exit('Missing MainActivity.java; select the actual application root.')
gradle_text = gradle_file.read_text()
activity_text = activity_file.read_text()
version_match = re.search(r"(?m)^([ \t]*versionName[ \t]+')([0-9]+\.[0-9]+\.[0-9]+)(')[ \t]*$", gradle_text)
code_match = re.search(r'(?m)^([ \t]*versionCode[ \t]+)([0-9]+)[ \t]*$', gradle_text)
if not version_match or not code_match:
    sys.exit('Unrecognized version metadata; update manually.')
if tuple(map(int, version_match[2].split('.'))) > (1, 0, 4) or int(code_match[2]) > 5:
    sys.exit('Refusing to downgrade a newer application version.')
new_gradle = re.sub(r"(?m)^([ \t]*versionName[ \t]+')([0-9]+\.[0-9]+\.[0-9]+)(')[ \t]*$", r'\g<1>1.0.4\g<3>', gradle_text)
new_gradle = re.sub(r'(?m)^([ \t]*versionCode[ \t]+)([0-9]+)[ \t]*$', r'\g<1>5', new_gradle)
new_activity = re.sub(r'(?<=Droid Task Manager )1\.0\.[0-4](?=")', '1.0.4', activity_text)
# Add the missing TV metadata without replacing custom manifest entries.
manifest_file = dst / 'app/src/main/AndroidManifest.xml'
manifest_text = manifest_file.read_text()
manifest = ET.fromstring(manifest_text)
ns = '{http://schemas.android.com/apk/res/android}'
application = manifest.find('application')
if application is None:
    sys.exit('Missing manifest application element.')
new_manifest = manifest_text
feature = next((x for x in manifest.findall('uses-feature') if x.get(ns+'name') == 'android.software.leanback'), None)
if feature is None:
    new_manifest = re.sub(r'<application(?=\s|>)', '<uses-feature android:name="android.software.leanback" android:required="false" />\n    <application', new_manifest, count=1)
elif feature.get(ns+'required') != 'false':
    sys.exit('Existing Leanback feature is mandatory; review manually to preserve custom settings.')
if not application.get(ns+'banner'):
    new_manifest = re.sub(r'<application(?=\s|>)', '<application android:banner="@drawable/tv_banner"', new_manifest, count=1)
elif application.get(ns+'banner') != '@drawable/tv_banner':
    sys.exit('Custom TV banner already configured; review manually before upgrading.')
ET.fromstring(new_manifest)
for relative in ('app/src/main/AndroidManifest.xml', 'app/src/main/res/drawable-xhdpi/tv_banner.png', 'tests/check_tv_manifest.py'):
    path = dst / relative
    if any(x.is_symlink() for x in (path, *path.parents) if x != dst.parent):
        sys.exit(f'Refusing to overwrite symbolic link: {relative}')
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
    p.parent.mkdir(parents=True, exist_ok=True)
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
for relative in ('.github/workflows/android.yml', 'README.md', 'CHANGELOG.md', 'TEST_RESULTS.txt', 'docs/RELEASE-SIGNING.md', 'docs/previous-signed-ci.yml.example', 'scripts/update-ci.sh', 'app/src/main/res/drawable-xhdpi/tv_banner.png', 'tests/check_tv_manifest.py'):
    install(relative)
for p, old, new in ((gradle_file, gradle_text, new_gradle), (activity_file, activity_text, new_activity), (manifest_file, manifest_text, new_manifest)):
    if old != new:
        save(p)
        p.write_text(new)
        print(f'Updated application metadata: {p.relative_to(dst)}')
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
