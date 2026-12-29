# Files to install for the named packages: closure.py <index> <status> <name...>
# Named packages are always sent. Their dependencies only when absent.
import re, sys
def read(path):
    rows = []
    with open(path) as file:
        for block in file.read().split('\n\n'):
            row = dict(re.findall(r'^([A-Za-z-]+): (.*)$', block, re.M))
            if row.get('Package'):
                rows.append(row)
    return rows
def names(text):
    return [[re.sub(r'\s*\(.*?\)', '', one).strip() for one in group.split('|')] for group in text.split(',') if group.strip()]
index, status, wanted = read(sys.argv[1]), read(sys.argv[2]), sys.argv[3:]
have = set()
for row in status:
    if ' installed' in row.get('Status', ''):
        have.add(row['Package'])
        have.update(g[0] for g in names(row.get('Provides', '')))
by = {}
for row in index:
    by.setdefault(row['Package'], row)
provided = {}
for row in index:
    for group in names(row.get('Provides', '')):
        provided.setdefault(group[0], row)
out, seen, queue = [], set(), [(name, True, '') for name in wanted]
missing = []
while queue:
    name, forced, why = queue.pop(0)
    row = by.get(name) or provided.get(name)
    if name in have and not forced:
        continue
    if not row:
        missing.append(f'{name} (for {why or "you"})')
        continue
    if row['Package'] in seen or (row['Package'] in have and not forced):
        continue
    seen.add(row['Package']); out.append(row['Filename'])
    for group in names(row.get('Depends', '') + ',' + row.get('Pre-Depends', '')):
        if any(one in have or one in seen for one in group):
            continue
        choice = next((one for one in group if one in by or one in provided), group[0])
        queue.append((choice, False, row['Package']))
if missing:
    sys.exit('not built: ' + ', '.join(sorted(set(missing))))
print('\n'.join(out))
