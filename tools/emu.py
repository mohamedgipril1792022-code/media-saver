"""Walks through the app on an emulator the way a person would, taking pictures on the way."""
import json, os, re, subprocess, time
PK = 'com.gipril.mediasaver'
os.makedirs('out', exist_ok=True)
log = open('out/log.txt', 'w')
def say(*a): print(*a, flush=True); print(*a, file=log, flush=True)
def adb(*a, t=60):
    try: return subprocess.run(['adb', *a], capture_output=True, timeout=t).stdout.decode('utf8', 'replace')
    except subprocess.TimeoutExpired: return ''
def shot(n):
    open(f'out/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
def key(k, wait=1): adb('shell', 'input', 'keyevent', str(k)); time.sleep(wait)
def nodes():
    for _ in range(4):
        adb('shell', 'uiautomator', 'dump', '/sdcard/u.xml')
        x = adb('shell', 'cat', '/sdcard/u.xml')
        if '<node' in x:
            r = []
            for m in re.finditer(r'<node[^>]*>', x):
                s = m.group(0)
                def g(k):
                    q = re.search(' ' + k + r'="([^"]*)"', s); return q.group(1) if q else ''
                r.append((g('text') or g('content-desc'), list(map(int, re.findall(r'\d+', g('bounds'))))))
            return r
        time.sleep(1)
    return []
def press(b): adb('shell', 'input', 'tap', str((b[0]+b[2])//2), str((b[1]+b[3])//2))
def tap(t, last=False, wait=1.2):
    hit = [(n, b) for n, b in nodes() if t in n and b[3] > b[1]]
    if not hit: say('NOT FOUND', t); return False
    n, b = hit[-1 if last else 0]; press(b); say('tap', n[:50]); time.sleep(wait); return True
def until(t, sec):
    t0 = time.time()
    while time.time() - t0 < sec:
        for n, b in nodes():
            for w in t:
                if w in n: say('saw', w, round(time.time() - t0), 's'); return w
        time.sleep(1)
    say('TIMEOUT', t); return None
def share(u): adb('shell', 'am', 'start', '-n', PK + '/.MainActivity', '-a', 'android.intent.action.SEND', '-t', 'text/plain', '--es', 'android.intent.extra.TEXT', "'" + u + "'")
def jobs():
    try: return json.loads(adb('shell', 'run-as', PK, 'cat', 'files/jobs.json'))
    except Exception: return []
def finish(n, sec=240):
    end = time.time() + sec; j = []
    while time.time() < end:
        j = jobs()
        if sum(x['state'] in (3, 4) for x in j) >= n: break
        time.sleep(3)
    for x in j: say('JOB', x['state'], x['q'], x['title'][:40], x['size'], [f['name'] for f in x['files']], x['cut'], x['note'], x['err'][-300:])

def walk():
    say('old', adb('install', 'old.apk', t=300)); adb('shell', 'am', 'start', '-n', PK + '/.MainActivity'); time.sleep(15)
    say('update', adb('install', '-r', 'app.apk', t=300))
    adb('shell', 'pm', 'grant', PK, 'android.permission.POST_NOTIFICATIONS')
    adb('shell', 'settings', 'put', 'secure', 'immersive_mode_confirmations', 'confirmed')
    adb('logcat', '-c')
    adb('shell', 'am', 'start', '-n', PK + '/.MainActivity'); time.sleep(12); shot('01-home')
    tap('الإعدادات'); shot('02-settings'); key(4, 25)
    hls = 'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8'
    share(hls); time.sleep(1.5); shot('03-reading')
    until(['حمّل ', 'ما اتقراش'], 120); shot('04-choice')
    tap('قص جزء'); shot('05-cut')
    tap('720p')
    tap('حمّل ', last=True); time.sleep(6)
    if not any(x['state'] == 1 for x in jobs()): adb('shell', 'input', 'swipe', '500', '1600', '500', '500'); time.sleep(1); tap('حمّل ', last=True); time.sleep(6)
    for i in range(3): shot(f'06-running{i}'); time.sleep(3)
    if tap('وقّف مؤقتًا'):
        time.sleep(3); shot('07-paused'); say('paused', [(x['state']) for x in jobs()])
        tap('كمّل', last=True); time.sleep(6); shot('07-resumed')
    finish(1); shot('08-done')
    share('https://commons.wikimedia.org/wiki/File:Big_Buck_Bunny_4K.webm'); until(['حمّل ', 'ما اتقراش', 'احفظ'], 90); shot('09-wiki')
    share(hls); time.sleep(2); until(['حمّل '], 60); tap('صوت بس'); shot('10-audio'); tap('حمّل ', last=True); time.sleep(3)
    share(hls); time.sleep(2); until(['حمّل '], 60); tap('فيديو'); tap('قص جزء')
    if tap('من البداية', wait=.7):
        adb('shell', 'input', 'text', '1:00'); tap('لحد الآخر', wait=.7); adb('shell', 'input', 'text', '1:10'); key(4); shot('11-cut'); tap('حمّل ', last=True)
    time.sleep(2); shot('12-two')
    finish(3, 420); shot('13-list')
    share('https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4 https://upload.wikimedia.org/wikipedia/commons/c/c5/Big_buck_bunny_poster_big.jpg'); time.sleep(3); shot('14-batch')
    tap('حمّلهم'); finish(5, 120); shot('15-batchdone')
    share('https://www.youtube.com/watch?v=aqz-KE-bpKQ'); time.sleep(2); until(['حمّل ', 'ما اتقراش'], 90); shot('16-youtube')
    share('https://upload.wikimedia.org/wikipedia/commons/c/c5/Big_buck_bunny_poster_big.jpg'); time.sleep(2); until(['احفظ الصورة', 'ما اتقراش'], 60); shot('17-image')
    key(4, 2); shot('18-home2')
    tap('التحميلات', last=True); shot('19-downloads'); tap('اختيارات'); shot('20-menu')
    if tap('افتح', wait=0): time.sleep(2.2); shot('21-player'); key(4)
    b = [b for n, b in nodes() if n.startswith('x36xhzz (')]
    if b: press(b[0]); time.sleep(2.2); shot('21-video'); key(4)
    adb('shell', 'cmd', 'uimode', 'night', 'yes'); time.sleep(5); shot('22-dark')
    tap('الرئيسية'); time.sleep(1); shot('23-darkhome')
    tap('المتصفح'); time.sleep(8); shot('24-browser')
    tap('الحالات'); time.sleep(2); shot('25-status')

try: walk()
except Exception as e: say('WALK', repr(e))
say(adb('shell', 'ls', '-lR', '/sdcard/Download'))
say(subprocess.run('unzip -l app.apk | grep lib/', shell=True, capture_output=True).stdout.decode())
say(adb('logcat', '-d', '-s', 'msdl:I', 'AndroidRuntime:E')[-16000:])
