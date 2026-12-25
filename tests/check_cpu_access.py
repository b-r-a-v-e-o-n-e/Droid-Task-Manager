"""Validate the static permission, provider, version and read-only service contract."""
from pathlib import Path
import xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[1]
main = root / 'app/src/main'
ns = '{http://schemas.android.com/apk/res/android}'
m = ET.parse(main / 'AndroidManifest.xml').getroot()
permissions = {p.get(ns+'name') for p in m.findall('uses-permission')}
assert 'android.permission.DUMP' in permissions
assert 'android.permission.INTERNET' not in permissions
p = next(p for p in m.find('application').findall('provider') if p.get(ns+'name') == 'rikka.shizuku.ShizukuProvider')
assert p.get(ns+'authorities') == '${applicationId}.shizuku'
assert p.get(ns+'exported') == 'true' and p.get(ns+'permission') == 'android.permission.INTERACT_ACROSS_USERS_FULL'
assert p.get(ns+'multiprocess') == 'false'
gradle = (root/'app/build.gradle').read_text()
assert 'versionCode 10' in gradle and "versionName '1.4.0'" in gradle
assert 'aidl true' in gradle and 'dev.rikka.shizuku:api:13.1.5' in gradle and 'dev.rikka.shizuku:provider:13.1.5' in gradle
assert 'android.useAndroidX=true' in (root/'gradle.properties').read_text()
aidl=(main/'aidl/org/widelogic/droidtask/ICpuService.aidl').read_text()
assert 'String snapshot() = 0;' in aidl and 'String diagnostic() = 1;' in aidl and 'void destroy() = 16777114;' in aidl
service=(main/'java/org/widelogic/droidtask/CpuUserService.java').read_text()
assert service.count('myUid()==2000') == 2 and 'DiagnosticCommands.SNAPSHOT' in service
activity=(main/'java/org/widelogic/droidtask/MainActivity.java').read_text()
assert 'private AlertDialog.Builder dialog(String title)' in activity and 'Droid Task Manager 1.4.0' in activity
assert 'CPU activity estimate' in activity and 'current / observed peak frequency' in activity and 'private int pastel(int index)' in activity
workflow=(root/'.github/workflows/android.yml').read_text()
assert 'workflow_dispatch:' in workflow and '\n  push:' not in workflow and '\n  pull_request:' not in workflow
print('PASS: CPU permission, protected provider, read-only Binder interface, dialog helper, version and manual CI static checks')
