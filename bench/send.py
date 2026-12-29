# Runs on the Mac. Sends a file to receive.py and resends what is missing.
#   send.py <address> <file>      Prints the final state from the handheld.
import hashlib, socket, sys, time
SIZE = 400
address, name = sys.argv[1], sys.argv[2]
with open(name, 'rb') as file:
    data = file.read()
count = (len(data) + SIZE - 1) // SIZE
tag = hashlib.sha256(data).digest()[:8]
line = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); line.settimeout(.25)
def send(number):
    line.sendto(tag + b'D' + number.to_bytes(4, 'big') + data[number * SIZE:(number + 1) * SIZE], (address, 5599))
def ask(kind=b'?'):
    for _ in range(240):
        line.sendto(tag + kind + bytes(4), (address, 5599))
        try:
            reply = line.recv(2048)
        except socket.timeout:
            continue
        if reply[:9] == tag + b'M':
            body = reply[69:]
            return reply[9:69].strip().decode(errors='replace'), [int.from_bytes(body[i:i + 4], 'big') for i in range(0, len(body), 4)]
    sys.exit('no answer from the handheld')
ask()
began = time.monotonic()
for number in range(count):
    send(number)
    # About 1500 packets a second.
    ahead = number / 1500 - (time.monotonic() - began)
    if ahead > .002:
        time.sleep(ahead)
resent, stop = 0, time.monotonic() + 240
while time.monotonic() < stop:
    state, missing = ask()
    if state != 'receiving':
        break
    for number in missing:
        send(number); resent += 1; time.sleep(.001)
print(f'{state} ({count} packets, {resent} resent, {time.monotonic() - began:.0f} s)')
sys.exit(state.startswith(('failed', 'checksum', 'receiving')))
