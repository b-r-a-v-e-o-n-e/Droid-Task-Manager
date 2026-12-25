from pathlib import Path
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
main=root/'app/src/main'
java=main/'java/org/widelogic/droidtask'
audit=(java/'StartupAudit.java').read_text()
ui=(java/'MainActivity.java').read_text()
assert 'Intent.ACTION_BOOT_COMPLETED' in audit and 'Intent.ACTION_LOCKED_BOOT_COMPLETED' in audit
assert 'MATCH_DISABLED_COMPONENTS' in audit and 'MATCH_DIRECT_BOOT_AWARE' in audit
assert 'checkPermission(Manifest.permission.RECEIVE_BOOT_COMPLETED,pkg)' in audit
assert 'isIgnoringBatteryOptimizations(pkg)' in audit
assert 'setComponentEnabledSetting(' not in audit and 'setApplicationEnabledSetting(' not in audit
assert 'sendBroadcast(' not in audit and 'RootShell' not in audit and 'Shizuku' not in audit
assert 'worker.execute(()->{StartupAudit.Result result=startupAudit.scan()' in ui
assert '"Startup"' in ui and 'else startup();' in ui
assert 'Settings.ACTION_APPLICATION_DETAILS_SETTINGS' in ui and 'Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS' in ui
assert 'if(tab==3)refreshStartup();' in ui and 'if(err==null&&tab!=3)render(false)' in ui
ns='{http://schemas.android.com/apk/res/android}'
m=ET.parse(main/'AndroidManifest.xml').getroot()
assert 'android.permission.RECEIVE_BOOT_COMPLETED' not in {p.get(ns+'name') for p in m.findall('uses-permission')}
assert not m.find('application').findall('receiver')
print('PASS: startup read-only API contract, background scan and settings navigation checks')
