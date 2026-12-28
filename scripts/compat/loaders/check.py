"""Compare what the two servers of run_loaders.sh loaded, and check the Fabric jar's models.

usage: python3 -I check.py <out-dir> <fabric-jar> <this-dir> <pass>...

Prints the counts of both loaders, then every problem. Exits 1 on a problem line in the Fabric log that
log-allowlist.txt does not name, a census line one loader has and the other lacks that differences.txt gives
no reason for, a reason nothing needs any more, or a model, blockstate or item file that names something
missing. Writes <out-dir>/summary.md.
"""
import collections, json, os, re, sys, zipfile

# What StandIns.java leaves out, because no data file names it.
NO_STAND_IN = re.compile(r'entry\tminecraft:(block_entity_type|creative_mode_tab|loot_function_type|menu|particle_type'
                         r'|worldgen/structure_piece)\t')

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
    if f[0] == 'entry' and f[1].endswith(':biome_modifier'):
        return 'biome modifiers'
    return f[1] if f[0] == 'entry' else {'block': 'block states', 'advancement': 'advancement parents and criteria', 'feature': 'our ores in biomes', 'loot': 'loot added'}[f[0]]


def key(line):
    """What a line is about, without what it says, so that a changed one is one difference and not two."""
    f = line.replace('neoforge:biome_modifier', 'fabric:biome_modifier').split('\t')
    return '\t'.join(f[:{'recipe': 2, 'tag': 3, 'block': 2, 'advancement': 2, 'entry': 3, 'feature': 4, 'loot': 3}[f[0]]])


def compare(neo, fabric, reasons):
    table = collections.defaultdict(lambda: [0, 0, 0])
    a, b = {key(l): l for l in neo}, {key(l): l for l in fabric}
    explained, unexplained, used = collections.Counter(), [], set()
    for k in sorted(set(a) | set(b)):
        line = a.get(k) or b.get(k)
        row = table[kind(line)]
        row[0] += k in a
        row[1] += k in b
        if a.get(k) == b.get(k) or k.startswith('entry\t') and k in a and k in b:
            continue
        row[2] += 1
        what = ('only on NeoForge' if k not in b else 'only on Fabric' if k not in a else 'different') + ': ' + line
        hit = next((i for i, (pattern, _) in enumerate(reasons) if pattern.search(what)), None)
        if hit is None:
            unexplained.append(what if k not in a or k not in b else f'different: {a[k]}\n       Fabric: {b[k]}')
        else:
            used.add(hit)
            explained[reasons[hit][1]] += 1
    return table, explained, unexplained, used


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


def main(out, jar, here, *passes):
    reasons, allow = rules(f'{here}/differences.txt'), rules(f'{here}/log-allowlist.txt')
    problems, lines, used = [], [], set()
    for name in passes:
        neo, fabric = census(f'{out}/{name}/neoforge.census'), census(f'{out}/{name}/fabric.census')
        log = f'{out}/{name}/fabric.log'
        text = open(log, errors='replace').read() if os.path.exists(log) else ''
        problems += [f'{name} log: {l}' for l in log_problems(log, allow)] if text else [f'{name}: no Fabric log']
        lines += [f'## {name}', '']
        if not neo or not fabric:
            problems.append(f'{name}: no census from ' + ('NeoForge' if not neo else 'Fabric'))
            continue
        standins = re.findall(r'STAND-INS (.*)', text)
        if standins:
            lines += ['Stand-ins, for what the Fabric mod does not register yet: ' + standins[-1], '']
            missing = collections.Counter(l.split('\t')[1] for l in neo - fabric if NO_STAND_IN.match(l))
            neo = {l for l in neo if l in fabric or not NO_STAND_IN.match(l)}
            lines += ['Not registered yet, and no data needs it: ' + ', '.join(f'{n} {k}' for k, n in sorted(missing.items())), '']
        table, explained, unexplained, matched = compare(neo, fabric, reasons)
        used |= matched
        problems += [f'{name}: {l}' for l in unexplained]
        lines += ['| What | NeoForge | Fabric | Different |', '| --- | --- | --- | --- |']
        lines += [f'| {what} | {n} | {f} | {d} |' for what, (n, f, d) in sorted(table.items())]
        lines += ['', 'Explained differences:', ''] + [f'- {n}: {reason}' for reason, n in explained.most_common()] + ['']
        if name == passes[-1]:
            problems += [f'differences.txt: nothing matches {p.pattern}' for i, (p, _) in enumerate(reasons) if i not in used]
    counts, broken = assets(jar)
    lines += ['Checked in the Fabric jar: ' + (', '.join(f'{n} {k}' for k, n in sorted(counts.items())) or 'no models at all')]
    problems += broken
    lines += ['', f'{len(problems)} problems']
    print('\n'.join(lines))
    for p in problems[:40]:
        print('  FAIL', p[:600])
    open(f'{out}/problems.txt', 'w').write(''.join(p + '\n' for p in problems))
    open(f'{out}/summary.md', 'w').write('\n'.join(lines) + '\n')
    sys.exit(1 if problems or not counts else 0)


if __name__ == '__main__':
    main(*sys.argv[1:])
