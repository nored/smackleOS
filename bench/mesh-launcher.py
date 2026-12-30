# Bench card only: does the launcher itself run Private Network? Signs in to the local
# stand-in for Nord's service, hands that sign-in to the launcher, then puts all back.
import glob, json, os, re, shutil, socket, subprocess, sys, time
sh = lambda c: subprocess.run(c, shell=True, capture_output=True, text=True).stdout
LOG = '/mnt/SDCARD/.userdata/rgrotate/logs/smackleos.log'; DATA = sys.argv[1] + '/mesh'; DIR = DATA + '/meshnet'
if os.path.exists(DATA): sys.exit('a real sign-in exists; not touching it')
press = lambda *k: subprocess.run([sys.executable, '/root/bench/press.py', *k])
session = lambda v, **e: subprocess.run(['/etc/init.d/rotate-session', v], env={**os.environ, **e}, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
mesh = lambda: [l for l in open(LOG, errors='replace') if l.startswith('mesh')]
def until(ok, secs):
    end = time.monotonic() + secs
    while time.monotonic() < end:
        if ok(): return True
        time.sleep(.3)
    return False
bad = 0
def ck(n, g):
    global bad
    bad += not g; print(('ok   ' if g else 'FAIL ') + n, flush=True)
fake = subprocess.Popen([sys.executable, '-u', '/root/bench/nord-fake.py', '0'], stdout=subprocess.PIPE, text=True)
api = 'http://127.0.0.1:%s/v1' % re.findall(r'\d+', fake.stdout.readline())[-1]
try:
    os.makedirs(DIR, mode=0o700); W = '/run/mesh-l'; srv = socket.socket(socket.AF_UNIX)
    if os.path.exists(W): os.unlink(W)
    srv.bind(W); srv.listen(1); srv.settimeout(10)
    prog = subprocess.Popen(['/usr/bin/smackle-meshnet', '--socket', W, '--state', DIR + '/state.json', '--name', 'rotate-test', '--api', api], stderr=subprocess.DEVNULL)
    c, _ = srv.accept(); f = c.makefile('r'); f.readline(); c.sendall((json.dumps(dict(do='token', token='a' * 64)) + '\n').encode())
    c.settimeout(20)
    while json.loads(f.readline())['state'] != 'up': pass
    c.sendall(b'{"do":"quit"}\n'); prog.wait(12); ck('signed in for the test', os.path.exists(DIR + '/state.json'))
    session('stop'); session('start', SMACKLEOS_MESH_API=api); time.sleep(6); press('B')
    until(mesh, 6); print('     no route out:', [l.strip() for l in mesh()][-2:]); ck('waits without a network', not sh('ip -o link show mesh0'))
    sh('ip route add default via 10.42.195.98 dev usb0')
    up = until(lambda: 'mesh0' in sh('ip -o -4 addr'), 25); ck('launcher starts it once there is a network', up)
    a = [p for p in glob.glob('/proc/[0-9]*/cmdline') if b'smackle-meshnet' in open(p, 'rb').read()]
    ck('one program', len(a) == 1); print('     ', sh('ip -o -4 addr show mesh0').strip()[:90])
    sh('ip route del default via 10.42.195.98 dev usb0'); pid = a[0].split('/')[2]
    state = lambda: re.search(r'State:\s+(\w)', open('/proc/%s/status' % pid).read())[1]
    ck('paused without a network', until(lambda: state() == 'T', 20))
    sh('ip route add default via 10.42.195.98 dev usb0'); ck('goes on with one', until(lambda: state() != 'T', 20))
    sh('ip route del default via 10.42.195.98 dev usb0')
    print('     log:', [l.strip() for l in mesh()][-8:])
finally:
    sh('ip route del default via 10.42.195.98 dev usb0'); session('stop'); shutil.rmtree(DATA, ignore_errors=True); fake.kill(); session('start')
print('LAUNCHER MESH', 'PASS' if not bad else 'FAIL %d' % bad)
