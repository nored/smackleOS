# Bench card only: the installed smackle-meshnet against tools/nord-fake.py, no account used.
import json, os, select, socket, subprocess, sys, tempfile, time
W = tempfile.mkdtemp(dir='/run'); os.chmod(W, 0o700)
fake = subprocess.Popen([sys.executable, '-u', '/root/bench/nord-fake.py', '0'], stdout=subprocess.PIPE, text=True)
port = [w for w in fake.stdout.readline().replace('/', ' ').replace(':', ' ').split() if w.isdigit()][-1]
srv = socket.socket(socket.AF_UNIX); srv.bind(W + '/s'); srv.listen(1)
sh = lambda c: subprocess.run(c, shell=True, capture_output=True, text=True).stdout
before = sh('ip route show default'), open('/etc/resolv.conf').read()
prog = subprocess.Popen(['/usr/bin/smackle-meshnet', '--socket', W + '/s', '--state', W + '/state.json', '--name', 'rotate-test',
                         '--api', 'http://127.0.0.1:' + port + '/v1'], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, text=True)
srv.settimeout(10); c, _ = srv.accept(); c.setblocking(False); buf = b''; last = {}
def until(ok, secs=20):
    global buf, last
    end = time.monotonic() + secs
    while time.monotonic() < end:
        if select.select([c], [], [], .2)[0]:
            buf += c.recv(65536)
            while b'\n' in buf:
                line, buf = buf.split(b'\n', 1); last = json.loads(line)
        if last and ok(last): return True
    return False
def say(**k): c.sendall((json.dumps(k) + '\n').encode())
bad = 0
def ck(name, good):
    global bad
    bad += not good; print(('ok   ' if good else 'FAIL ') + name, flush=True)
ck('asks for a token', until(lambda s: s['state'] == 'need_token'))
say(do='token', token='b' * 64); ck('refused token', until(lambda s: s['why'] == 'token'))
say(do='token', token='a' * 64); ck('joined', until(lambda s: s['state'] == 'up'))
print('    ', last)
a = sh('ip -o addr show mesh0'); r = sh('ip route show dev mesh0')
ck('tunnel address', last['self']['addr'] in a and '/32' in a)
ck('routes for devices only', '100.64.0.4' in r and 'default' not in r)
ck('two devices', len(last['devices']) == 2)
ck('default route and name server unchanged', before == (sh('ip route show default'), open('/etc/resolv.conf').read()))
ck('key file private', oct(os.stat(W + '/state.json').st_mode & 0o777) == '0o600')
t = open('/proc/%d/status' % prog.pid).read(); print('     memory', [l for l in t.splitlines() if 'VmRSS' in l])
a0 = sum(map(int, open('/proc/%d/stat' % prog.pid).read().split()[13:15])); time.sleep(8)
print('     cpu %.1f %%' % ((sum(map(int, open('/proc/%d/stat' % prog.pid).read().split()[13:15])) - a0) / 8))
say(do='signout'); ck('signed out', until(lambda s: s['state'] == 'need_token', 35))
ck('tunnel gone', 'mesh0' not in sh('ip -o link'))
try: say(do='quit')
except OSError: pass
try: ck('ended', prog.wait(10) == 0)
except subprocess.TimeoutExpired: prog.kill(); ck('ended', False)
print(prog.stderr.read()[-800:]); fake.kill(); subprocess.run(['rm', '-rf', W]); print('MESH', 'PASS' if not bad else 'FAIL %d' % bad)
