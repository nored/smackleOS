# Bench card only. Writes button edges, screen light, USB state and suspends to the
# card at once, so a hard reset cannot lose them. Keeps the last five starts.
import glob, os, select, struct, time
D = '/root/bench/keys'
os.makedirs(D, exist_ok=True)
for old in sorted(glob.glob(D + '/*.txt'))[:-4]:
    os.unlink(old)
out = os.open(f'{D}/{time.strftime("%Y%m%d-%H%M%S")}.txt', os.O_CREAT | os.O_WRONLY | os.O_APPEND, 0o600)
def say(text):
    os.write(out, f'{time.clock_gettime(time.CLOCK_BOOTTIME):.2f} {text}\n'.encode()); os.fdatasync(out)
def first(pattern):
    try:
        with open(glob.glob(pattern)[0]) as f: return f.read().strip()
    except (OSError, IndexError): return '?'
def state():
    return (f"light={first('/sys/class/backlight/*/brightness')} usb={first('/sys/class/udc/*/state')} "
            f"role={first('/sys/class/usb_role/*/role')} slept={first('/sys/power/suspend_stats/success')} "
            f"refused={first('/sys/power/suspend_stats/fail')}")
fds = {}
for e in glob.glob('/sys/class/input/event*'):
    name = open(e + '/device/name').read().strip()
    if name.startswith('gpio-keys'):
        fds[os.open('/dev/input/' + os.path.basename(e), os.O_RDONLY | os.O_NONBLOCK)] = name
last = state(); say('start ' + last)
while True:
    for fd in select.select(list(fds), [], [], 1)[0]:
        data = os.read(fd, 24 * 64)
        for i in range(0, len(data) - 23, 24):
            _, _, kind, code, value = struct.unpack_from('<qqHHi', data, i)
            if kind in (1, 5) and value != 2: say(f'{fds[fd]} type={kind} code={code} value={value}')
    now = state()
    if now != last: say(now); last = now
