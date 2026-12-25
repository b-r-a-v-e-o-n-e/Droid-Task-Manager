"""Check shared Android phone/TV launcher metadata and the PNG header."""
from pathlib import Path
import struct
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
main = root / 'app/src/main'
ns = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse(main / 'AndroidManifest.xml').getroot()
features = {x.get(ns + 'name'): x.get(ns + 'required') for x in manifest.findall('uses-feature')}
assert features['android.software.leanback'] == 'false', 'Leanback must be optional'
assert features['android.hardware.touchscreen'] == 'false', 'Touchscreen must be optional'
app = manifest.find('application')
assert app is not None and app.get(ns + 'banner') == '@drawable/tv_banner'
for category in ('android.intent.category.LAUNCHER', 'android.intent.category.LEANBACK_LAUNCHER'):
    assert any(a.get(ns+'exported') == 'true' and any(
        any(x.get(ns+'name') == 'android.intent.action.MAIN' for x in i.findall('action'))
        and any(x.get(ns+'name') == category for x in i.findall('category'))
        for i in a.findall('intent-filter')) for a in app.findall('activity')), category
png = (main / 'res/drawable-xhdpi/tv_banner.png').read_bytes()
assert png[:8] == b'\x89PNG\r\n\x1a\n' and png[12:16] == b'IHDR'
assert struct.unpack('>II', png[16:24]) == (320, 180), 'TV banner must be 320 x 180 pixels'
print('PASS: TV manifest, launcher filters, and 320 x 180 xhdpi banner header')
