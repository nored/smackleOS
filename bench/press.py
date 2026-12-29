# Bench card only: press.py <button[:hold seconds]|.seconds>...  Buttons go into the
# gamepad's own input device, so the launcher sees them as real ones.
import glob, os, struct, sys, time
K = dict(A=304, B=305, X=307, Y=308, L1=310, R1=311, L2=312, R2=313, SELECT=314, START=315, MENU=316, UP=544, DOWN=545, LEFT=546, RIGHT=547)
name = lambda e: open(e + '/device/name').read().strip()
pad = os.open(['/dev/input/' + os.path.basename(e) for e in glob.glob('/sys/class/input/event*') if name(e) == 'gpio-keys-gamepad'][0], os.O_WRONLY)
def ev(t, c, v): os.write(pad, struct.pack('<qqHHi', 0, 0, t, c, v))
for a in sys.argv[1:]:
    if a[0] == '.': time.sleep(float(a[1:])); continue
    k, _, hold = a.partition(':')
    ev(1, K[k], 1); ev(0, 0, 0); time.sleep(float(hold or .08)); ev(1, K[k], 0); ev(0, 0, 0); time.sleep(.35)
