import json, re, subprocess, sys, time, os
import xml.etree.ElementTree as ET
PK = 'com.gin.dongho'
OLD = sys.argv[1] == 'old'
OUT = 'out/' + sys.argv[1]
os.makedirs(OUT, exist_ok=True)
def adb(*a):
    r = subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace')
    return r.stdout + r.stderr
def sh(c): return adb('shell', c)
bad = 0
def ck(name, ok):
    global bad
    print(('ok    ' if ok else 'FAIL  ') + name, flush=True)
    if not ok: bad += 1
def shot(n):
    with open(f'{OUT}/{n}.png', 'wb') as f: f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
    if n.startswith(('shade', 'after')):
        from PIL import Image; import io, base64
        m = Image.open(f'{OUT}/{n}.png').convert('RGB'); m.thumbnail((300, 640)); f = io.BytesIO(); m.save(f, 'JPEG', quality=45)
        print('IMG', OUT[4:] + '-' + n, base64.b64encode(f.getvalue()).decode(), flush=True)
def nodes():
    for _ in range(6):
        x = subprocess.run(['adb', 'exec-out', 'uiautomator dump /dev/tty'], capture_output=True).stdout.decode('utf8', 'replace')
        if '<?xml' in x:
            return [(n.get('text', ''), list(map(int, re.findall(r'\d+', n.get('bounds'))))) for n in ET.fromstring(x[x.index('<?xml'):x.rindex('>') + 1]).iter('node')]
        time.sleep(1)
    return []
def find(t): return next((b for a, b in nodes() if t.lower() in a.lower()), None)
def tap(t):
    b = find(t)
    if not b: ck('find ' + t, False); return
    sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1.5)
def service(): return 'ServiceRecord' in sh(f'dumpsys activity services {PK}/.AlarmService')
def sound(): return any('state:started' in l and 'USAGE_ALARM' in l for l in sh('dumpsys audio').splitlines())
def ringing(): return service() and sound()
def top(): return next((l for l in sh('dumpsys activity activities').splitlines() if 'ResumedActivity' in l), '')
def ring(i):
    sh(f'am start-foreground-service -n {PK}/.AlarmService -a {PK}.ACTION_RING --ei id {i}'); time.sleep(4)
    sh('input keyevent HOME'); time.sleep(7)
def swipe(t):
    sh('cmd statusbar expand-notifications'); time.sleep(2)
    b = find(t); shot('shade-' + t)
    if not b: ck('notification ' + t, False); return
    y = (b[1] + b[3]) // 2
    print('box', t, b, [l.strip()[:150] for l in sh('dumpsys notification --noredact').splitlines() if 'NotificationRecord' in l and PK in l][:3])
    for x0, x1, ms in ((300, 1070, 300), (150, 1070, 700), (900, 10, 300)):
        sh(f'input swipe {x0} {y} {x1} {y} {ms}'); time.sleep(2)
        if not find(t): print('swiped away', x0, x1, ms); break
    else: print('NOT swiped away')
    time.sleep(1); shot('after-' + t)
def stop(): sh(f'am startservice -n {PK}/.AlarmService -a {PK}.ACTION_STOP'); time.sleep(2)
adb('root'); time.sleep(4); adb('wait-for-device')
sh(f'pm grant {PK} android.permission.POST_NOTIFICATIONS'); sh(f'am force-stop {PK}')
al = [dict(id=1, hour=6, minute=0, label='SwipeMe', enabled=False), dict(id=2, hour=7, minute=0, label='TypeMe', enabled=False, typeToStop=True)]
x = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><boolean name=\"guide\" value=\"true\" /><string name=\"alarms\">" + json.dumps(al).replace('"', '&quot;') + '</string></map>'
open('/tmp/dongho.xml', 'w').write(x)
sh(f'mkdir -p /data/data/{PK}/shared_prefs'); adb('push', '/tmp/dongho.xml', f'/data/data/{PK}/shared_prefs/dongho.xml')
u = sh(f'stat -c %u /data/data/{PK}').strip(); sh(f'chown -R {u}:{u} /data/data/{PK}/shared_prefs; restorecon -R /data/data/{PK}/shared_prefs')
ring(1); ck('alarm rings', ringing())
swipe('SwipeMe')
if OLD:
    ck('OLD: still ringing after swipe (the reported bug)', ringing())
    ck('OLD: notification is gone', find('SwipeMe') is None)
    sh('cmd statusbar collapse'); sh(f'am start -n {PK}/.MainActivity'); time.sleep(3); shot('main')
    ck('OLD: app shows no dismiss screen', 'RingActivity' not in top())
    sys.exit(bad)
ck('swipe stops the service', not service()); ck('swipe stops the sound', not sound())
sh('cmd statusbar collapse'); time.sleep(1)
ring(1); sh(f'am start -n {PK}/.MainActivity'); time.sleep(4); shot('open-app')
ck('opening the app shows the dismiss screen', 'RingActivity' in top())
tap('Dismiss'); time.sleep(2); shot('after-dismiss')
ck('Dismiss stops it', not service() and not sound()); ck('back to the app', 'RingActivity' not in top())
sh('input keyevent HOME'); ring(2); swipe('TypeMe')
ck('type-to-stop alarm keeps ringing after swipe', ringing())
sh('cmd statusbar expand-notifications'); time.sleep(2); ck('its notification comes back', find('TypeMe') is not None); sh('cmd statusbar collapse')
stop(); ck('stopped', not service())
ring(1)
sh('locksettings set-pin 1234'); sh('input keyevent SLEEP'); time.sleep(2); sh('input keyevent WAKEUP'); time.sleep(3)
sh(f'am startservice -n {PK}/.AlarmService -a {PK}.ACTION_SWIPED'); time.sleep(3); shot('locked')
ck('locked phone still needs unlocking', ringing())
stop(); ck('stopped again', not service() and not sound()); sh('locksettings clear --old 1234')
ck('no crash', PK not in adb('logcat', '-d', '-b', 'crash'))
print('RING: ' + ('ALL OK' if not bad else f'{bad} FAILED')); sys.exit(bad)
