"""Compare what the two servers of run_loaders.sh loaded, and check the Fabric jar's models.

usage: python3 -I check.py <out-dir> <fabric-jar> <this-dir>

Prints the counts of both loaders, then every problem. Exits 1 on a problem line in the Fabric log that
log-allowlist.txt does not name, a census line one loader has and the other lacks that differences.txt gives
no reason for, a reason nothing needs any more, or a model, blockstate or item file that names something
missing. Writes <out-dir>/summary.md.
"""
import collections, json, os, re, sys, zipfile


def rules(path):
    """[(regex, reason)] : `<regex> :: <reason>` a line, # starts a comment line."""
    out = []
    for line in open(path):
        if line.strip() and not line.startswith('#'):
            pattern, _, reason = line.rstrip('\n').partition(' :: ')
            if not reason:
                sys.exit(f'{path}: no reason in {line!r}')
            out.append((re.compile(pattern), reason))
    return out


def census(path):
    return set(open(path, encoding='utf-8').read().splitlines()) if os.path.exists(path) else set()


def kind(line):
    """What a census line counts as in the table."""
    f = line.split('\t')
    if f[0] == 'recipe':
        return f'recipe of {f[2]}'
    if f[0] == 'tag':
        return f'tag in {f[1]}'
    return f[1] if f[0] == 'entry' else {'block': 'block states', 'feature': 'our ores in biomes', 'loot': 'loot added'}[f[0]]


def key(line):
    """What a line is about, without what it says, so that a changed one is one difference and not two."""
    f = line.split('\t')
    return '\t'.join(f[:{'recipe': 2, 'tag': 3, 'block': 2, 'entry': 3, 'feature': 4, 'loot': 3}[f[0]]])


def compare(neo, fabric, reasons):
    table = collections.defaultdict(lambda: [0, 0, 0])
    a, b = {key(l): l for l in neo}, {key(l): l for l in fabric}
    explained, unexplained, used = collections.Counter(), [], set()
    for k in sorted(set(a) | set(b)):
        line = a.get(k) or b.get(k)
        row = table[kind(line)]
        row[0] += k in a
        row[1] += k in b
        if a.get(k) == b.get(k):
            continue
        row[2] += 1
        what = ('only on NeoForge' if k not in b else 'only on Fabric' if k not in a else 'different') + ': ' + line
        hit = next((i for i, (pattern, _) in enumerate(reasons) if pattern.search(what)), None)
        if hit is None:
            unexplained.append(what if k not in a or k not in b else f'different: {a[k]}\n       Fabric: {b[k]}')
        else:
            used.add(hit)
            explained[reasons[hit][1]] += 1
    stale = [pattern.pattern for i, (pattern, _) in enumerate(reasons) if i not in used]
    return table, explained, unexplained, stale


def log_problems(path, allow):
    out = []
    for line in open(path, errors='replace'):
        if (re.search(r'/(WARN|ERROR|FATAL)\]', line) or re.match(r'\s+at dev\.gkissel\.forgeweave\.', line)) \
                and not any(pattern.search(line) for pattern, _ in allow):
            out.append(line.strip()[:400])
    return out


def assets(jar):
    """Every reference from a blockstate, item or model of ours to a model or texture of ours resolves."""
    z = zipfile.ZipFile(jar)
    names = set(z.namelist())
    problems = []

    def load(name):
        try:
            return json.loads(z.read(name))
        except ValueError as failure:
            problems.append(f'{name}: {failure}')
            return {}

    def ours(ref, folder, ext, where):
        ns, _, path = ref.rpartition(':')
        if ns == 'forgeweave' and f'assets/forgeweave/{folder}/{path}{ext}' not in names:
            problems.append(f'{where}: no {folder[:-1]} {ref}')
        if ns == 'neoforge':
            problems.append(f'{where}: names {ref}')

    def walk(o, where, at=''):
        if isinstance(o, dict):
            for k, v in o.items():
                if k in ('model', 'parent') and isinstance(v, str):
                    ours(v, 'models', '.json', where)
                elif at in ('textures', 'textures/x') and isinstance(v, str) and not v.startswith('#'):
                    ours(v, 'textures', '.png', where)
                elif at.startswith('textures') and k == 'sprite' and isinstance(v, str):
                    ours(v, 'textures', '.png', where)
                elif isinstance(v, str) and v.startswith('neoforge:') or k.startswith('neoforge:'):
                    problems.append(f'{where}: names {k} {v}')
                elif k == 'type' and '/blockstates/' in where:
                    problems.append(f'{where}: a blockstate names its model type in fabric:type on Fabric')
                else:
                    walk(v, where, 'textures' if k == 'textures' else 'textures/x' if at == 'textures' else '')
        elif isinstance(o, list):
            for v in o:
                walk(v, where, at)

    counts = collections.Counter()
    for name in sorted(names):
        m = re.match(r'assets/forgeweave/(blockstates|items|models)/.*\.json$', name)
        if m:
            counts[m.group(1)] += 1
            walk(load(name), name)
    return counts, problems


def main(out, jar, here):
    problems = []
    neo, fabric = census(f'{out}/neoforge.census'), census(f'{out}/fabric.census')
    table, explained, unexplained, stale = compare(neo, fabric, rules(f'{here}/differences.txt'))
    lines = ['| What | NeoForge | Fabric | Different |', '| --- | --- | --- | --- |']
    lines += [f'| {name} | {n} | {f} | {d} |' for name, (n, f, d) in sorted(table.items())]
    if explained:
        lines += ['', 'Explained differences:', ''] + [f'- {n}: {reason}' for reason, n in explained.most_common()]
    log = f'{out}/fabric.log'
    text = open(log, errors='replace').read() if os.path.exists(log) else ''
    standins = re.findall(r'STAND-INS (.*)', text)
    lines += ['', 'Stand-ins, which the Fabric mod still has to register itself: ' + standins[-1]] if standins else []
    counts, broken = assets(jar)
    lines += ['', 'Checked in the Fabric jar: ' + ', '.join(f'{n} {k}' for k, n in sorted(counts.items()))]
    problems += [f'log: {l}' for l in (log_problems(log, rules(f'{here}/log-allowlist.txt')) if text else ['no Fabric log'])]
    problems += unexplained + [f'differences.txt: nothing matches {p}' for p in stale] if fabric else ['the Fabric server wrote no census']
    problems += broken
    print('\n'.join(lines))
    print(f'\n{len(problems)} problems')
    for p in problems[:40]:
        print('  FAIL', p[:600])
    open(f'{out}/problems.txt', 'w').write('\n'.join(problems) + '\n')
    open(f'{out}/summary.md', 'w').write('\n'.join(lines) + f'\n\n{len(problems)} problems\n')
    sys.exit(1 if problems or not counts else 0)


if __name__ == '__main__':
    main(*sys.argv[1:4])
