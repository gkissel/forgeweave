"""Pour metal between Forgeweave and the mods that price an ingot at 90 mB, and fail if any comes back
as more metal than went in (issue #1314).

usage: python3 -I round_trip.py <running server dir>

The server must run the pack with a `round-trip` directive. The script takes the metals from the jars in
its mods folder: every c:molten_<metal> tag Forgeweave fills that another mod's data reads. A metal either
side adds later is covered without a change here. It builds one rig per metal and receiver, all at once
through a datapack function, sprints the server, and reads the rigs back:

  melt     two ingots in a formed smeltery, drained into Productive Metalworks' casting table
  pour     our fluid from a seared tank through a faucet into their casting table, basin or Create basin
  control  their own fluid into their own block, which shows the rig casts at all
  back     their fluid into our casting table and basin
  mould    our fluid, then theirs, in a Create Big Cannons autocannon barrel mould: 270 mB, three ingots to them

A hopper collects what each rig casts. One line per rig goes to stdout, PASS or FAIL, and the last line is
the totals. Exit 1 on any FAIL.
"""
import io, json, os, re, sys, time, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import snbt

OURS, THEIRS = 144, 90  # mB per ingot
# What one cast item is worth in ingots, by what its path contains. The first hit wins.
WORTH = [('nugget', 1 / 9), ('scrap', 1 / 9), ('block', 9), ('gear', 4), ('rod', 1 / 2), ('', 1)]
PM, MF = 'productivemetalworks', 'modernfoundry'
VANILLA = ('iron', 'gold', 'copper', 'netherite')
CBC = 'createbigcannons'
BARREL = f'{CBC}:autocannon_barrel'
MOULD = f'{{Size:"{BARREL}",Structure:["{BARREL}"],Height:1,UpdateRecipes:1b,FluidContent:{{}}}}'
FULL_TANK = 3888  # three blocks' worth at our price


def jars(mods):
    """(name, ZipFile) of every jar, with the jars nested in it."""
    for f in sorted(os.listdir(mods)):
        z = zipfile.ZipFile(os.path.join(mods, f))
        yield f, z
        for n in z.namelist():
            if n.endswith('.jar'):
                yield f, zipfile.ZipFile(io.BytesIO(z.read(n)))


def survey(mods):
    """Forgeweave's molten tag names, the ones other mods' recipes read that have an ingot, the fluids
    those mods tag, and every ingot item AllTheOres has."""
    ours, read, theirs, ingots, items = set(), set(), {}, set(), set()
    for f, z in jars(mods):
        toml = z.read('META-INF/neoforge.mods.toml').decode() if 'META-INF/neoforge.mods.toml' in z.namelist() else ''
        forgeweave = re.search(r'^\s*modId\s*=\s*"forgeweave"', toml, re.M) is not None
        for n in z.namelist():
            if not (n.startswith(('data/', 'assets/alltheores/models/item/')) and n.endswith('.json')):
                continue
            named = re.fullmatch(r'data/c/tags/item/ingots/(\w+)\.json', n)
            ingots.update(['molten_' + named[1]] if named else [])
            items.update(re.findall(r'^assets/alltheores/models/item/(\w+_ingot)\.json', n))
            tag = re.fullmatch(r'data/c/tags/fluid/(molten_\w+)\.json', n)
            if forgeweave:
                ours.update([tag[1]] if tag else [])
            elif tag:
                theirs.setdefault(tag[1], []).extend(
                    v.lstrip('#') for v in json.loads(z.read(n))['values'] if isinstance(v, str) and 'flowing' not in v)
            elif '/tags/' not in n and '/advancement' not in n:
                read.update(re.findall(r'"c:(molten_\w+)"', z.read(n).decode('utf8', 'replace')))
    return ours, ours & read & ingots, theirs, items


class Rigs:
    """Rigs on a grid of 4 by 5 columns, each one block of commands."""
    def __init__(self):
        self.cmds, self.rigs = [], []

    def spot(self):
        i = len(self.rigs)
        return 64 + 4 * (i % 40), 64 + 6 * (i // 40)

    def pour(self, kind, label, fluid, price, target, nbt, press=False, amount=FULL_TANK):
        x, z = self.spot()
        self.cmds += [
            f'setblock {x} -60 {z} minecraft:hopper[facing=down]',
            f'setblock {x} -59 {z} {target}{nbt}',
            f'setblock {x} -58 {z - 1} forgeweave:seared_tank{{tank:{{Fluid:{{amount:{amount},id:"{fluid}"}}}}}}',
        ]
        if press:  # a Create basin works under a mechanical press, so the faucet hangs one block lower
            self.cmds += [
                f'setblock {x} -57 {z} create:mechanical_press[facing=east]',
                f'setblock {x + 1} -57 {z} create:creative_motor[facing=west]',
            ]
        self.faucet(x, z)
        self.rigs.append((kind, label, price, amount, (x, z)))

    def faucet(self, x, z):
        self.cmds += [f'setblock {x} -58 {z} forgeweave:faucet[facing=north]',
                      f'setblock {x} -58 {z + 1} minecraft:redstone_block']

    def melt(self, label, item, target, nbt):
        """A 3x3x3 smeltery holding two ingots and molten brimspar, its drain over `target`."""
        x, z = self.spot()
        core = z - 1
        self.cmds += [
            f'fill {x - 1} -60 {core - 2} {x + 1} -58 {core} forgeweave:seared_bricks',
            f'fill {x} -59 {core - 1} {x} -58 {core - 1} minecraft:air',
            f'setblock {x - 1} -59 {core - 1} forgeweave:seared_tank{{tank:{{Fluid:{{amount:4000,id:"forgeweave:molten_brimspar"}}}}}}',
            f'setblock {x} -58 {core} forgeweave:seared_drain[facing=south]',
            f'setblock {x} -59 {core} forgeweave:standard_core[facing=south,active=false]',
            f'data merge block {x} -59 {core} {{melting:{{Items:[{{Slot:0b,count:1,id:"{item}"}},{{Slot:1b,count:1,id:"{item}"}}]}}}}',
            f'setblock {x} -60 {z} minecraft:hopper[facing=down]',
            f'setblock {x} -59 {z} {target}{nbt}',
        ]
        self.faucet(x, z)
        self.rigs.append(('melt', label, OURS, 2 * OURS, (x, z)))


def ingot(metal, items):
    """An ingot item the pack has for `metal`, or None."""
    if metal in VANILLA:
        return f'minecraft:{metal}_ingot'
    return f'alltheores:{metal}_ingot' if f'{metal}_ingot' in items else None


def pm_cast(form):
    return f'{{cast:{{Size:1,Items:[{{Slot:0,count:1,id:"{PM}:{form}_cast"}}]}}}}'


def mf_cast(form):
    return f'{{Items:[{{Slot:0b,count:1,id:"{MF}:{form}_cast"}}]}}'


def build(metals, theirs, items):
    rigs = Rigs()
    for tag in sorted(metals):
        metal, fluid = tag[len('molten_'):], f'forgeweave:{tag}'
        if ingot(metal, items):
            rigs.melt(f'{metal} into {PM} ingot', ingot(metal, items), f'{PM}:casting_table', pm_cast('ingot'))
            rigs.melt(f'{metal} into forgeweave ingot', ingot(metal, items), 'forgeweave:casting_table',
                      '{input:{count:1,id:"forgeweave:cast_ingot"}}')
        for form in ('ingot', 'nugget', 'plate', 'gear', 'rod'):
            rigs.pour('pour', f'{metal} into {PM} {form}', fluid, OURS, f'{PM}:casting_table', pm_cast(form))
        for form in ('ingot', 'nugget', 'plate'):
            rigs.pour('pour', f'{metal} into {MF} {form}', fluid, OURS, f'{MF}:seared_table', mf_cast(form))
        rigs.pour('pour', f'{metal} into {PM} block', fluid, OURS, f'{PM}:casting_basin', '')
        rigs.pour('pour', f'{metal} into {MF} block', fluid, OURS, f'{MF}:seared_basin', '')
        rigs.pour('pour', f'{metal} into create basin', fluid, OURS, 'create:basin', '', press=True)
        for source in theirs.get(tag, []):
            mod = source.split(':')[0]
            own = {PM: (f'{PM}:casting_table', pm_cast('ingot')), MF: (f'{MF}:seared_table', mf_cast('ingot'))}
            if mod in own:
                rigs.pour('control', f'{source} into its own ingot', source, THEIRS, *own[mod])
            elif mod in (CBC, 'createmetalwork'):
                rigs.pour('control', f'{source} into create basin', source, THEIRS, 'create:basin', '', press=True)
            if mod == CBC:
                rigs.pour('mould', f'{metal} into a cannon mould', fluid, OURS, f'{CBC}:cannon_cast', MOULD)
                rigs.pour('mould control', f'{source} into a cannon mould', source, THEIRS, f'{CBC}:cannon_cast', MOULD)
            rigs.pour('back', f'{source} into forgeweave ingot', source, THEIRS, 'forgeweave:casting_table',
                      '{input:{count:1,id:"forgeweave:cast_ingot"}}')
            rigs.pour('back', f'{source} into forgeweave block', source, THEIRS, 'forgeweave:casting_basin', '')
    return rigs


def numbers(value, fluid):
    """The millibuckets of `fluid` anywhere in a block's data."""
    if isinstance(value, dict):
        if value.get('id') == fluid and 'amount' in value:
            return value['amount'][2]
        return sum(numbers(v, fluid) for v in value.values())
    return sum(numbers(v, fluid) for v in value) if isinstance(value, list) else 0


class Console:
    def __init__(self, server):
        self.log, self.fifo = os.path.join(server, 'logs/latest.log'), os.path.join(server, 'console.in')
        self.sent = 0

    def run(self, lines, timeout=300):
        """Send the lines and return what the server logged until it had run them all."""
        self.sent += 1
        done, start = f'round-trip step {self.sent} done', os.path.getsize(self.log)
        with open(self.fifo, 'w') as f:
            f.write('\n'.join([*lines, f'say {done}']) + '\n')
        for _ in range(timeout * 5):
            time.sleep(0.2)
            with open(self.log, errors='replace') as f:
                f.seek(start)
                text = f.read()
            if done in text:
                return text
        sys.exit(f'FAIL the server did not answer within {timeout} s')

    def wait_for(self, start, pattern, timeout=300):
        for _ in range(timeout * 5):
            with open(self.log, errors='replace') as f:
                f.seek(start)
                if re.search(pattern, f.read()):
                    return
            time.sleep(0.2)
        sys.exit(f'FAIL no {pattern!r} within {timeout} s')


def write_pack(server, place, shared):
    root = os.path.join(server, 'world/datapacks/round_trip')
    os.makedirs(os.path.join(root, 'data/round_trip/function'), exist_ok=True)
    with open(os.path.join(root, 'pack.mcmeta'), 'w') as f:
        json.dump({'pack': {'pack_format': 48, 'description': 'round trip rigs'}}, f)
    for name, lines in (('place', place), ('shared', shared)):
        with open(os.path.join(root, f'data/round_trip/function/{name}.mcfunction'), 'w') as f:
            f.write('\n'.join(lines) + '\n')


def blocks(text):
    """{(x, y, z): data} from the log of many `data get block` commands."""
    found = re.findall(r'(-?\d+), (-?\d+), (-?\d+) has the following block data: (.*)', text)
    return {(int(x), int(y), int(z)): snbt.parse(data) for x, y, z, data in found}


def judge(rig, data):
    """(ok, line) for one rig. No rig may gain; the controls and `melt` into our own table must also cast."""
    kind, label, price, amount, (x, z) = rig
    tank = data.get((x, -58, z - 1), {})
    fluid = tank.get('tank', {}).get('Fluid', {}).get('id') if kind != 'melt' else None
    cast = [(i['id'], int(i['count'][2])) for i in data.get((x, -60, z), {}).get('Items', [])]
    worth = sum(n * next(w for part, w in WORTH if part in name.split(':')[1]) for name, n in cast)
    if kind.startswith('mould'):  # it shows the barrel while casting, then turns into one
        mould = data.get((x, -59, z), {})
        made = mould.get('id') != f'{CBC}:cannon_cast' or 'Preview' in mould
        cast, worth, spent = [('autocannon barrel', 1)] if made else [], 3 if made else 0, 3 * THEIRS
    elif kind == 'melt':
        spent = amount  # both ingots went in; what is still molten only makes the trip look worse
    else:
        spent = amount - sum(numbers(data.get(at, {}), fluid) for at in
                             ((x, -58, z - 1), (x, -58, z), (x, -59, z))) if fluid else amount
    ok = worth * price <= spent + 0.01
    if kind.endswith('control') or label.endswith('into forgeweave ingot') and kind == 'melt':
        ok = ok and worth > 0
    got = ', '.join(f'{n} {name}' for name, n in cast) or 'nothing'
    return ok, f'{"PASS" if ok else "FAIL"} {kind} {label}: {spent / price:.2f} ingots in, {worth:.2f} out ({got})'


def main(server):
    ours, metals, theirs, items = survey(os.path.join(server, 'mods'))
    rigs, console = build(metals, theirs, items), Console(server)
    # Each fluid sits in a one-block pit, where a location predicate can ask which tags it is in.
    pits = {tag: 64 + 2 * i for i, tag in enumerate(sorted(ours))}
    place = [f'setblock {x} -61 48 forgeweave:{tag}' for tag, x in pits.items()] + rigs.cmds
    shared = [f'execute positioned {x} -61 48 if predicate {{condition:"minecraft:location_check",'
              f'predicate:{{fluid:{{fluids:"#c:{tag}"}}}}}} run say shared {tag}' for tag, x in pits.items()]
    write_pack(server, place, shared)
    last_x, last_z = 64 + 2 * len(pits), 64 + 6 * (len(rigs.rigs) // 40 + 1)
    start = os.path.getsize(console.log)
    console.run([f'forceload add 56 {z} {min(last_x, 56 + 16 * 15)} {z + 15}' for z in range(40, last_z, 16)]
                + [f'forceload add {56 + 16 * 15} 48 {last_x} 48', 'gamerule maxCommandChainLength 1000000', 'reload'])
    console.wait_for(start, r'Loaded \d+ advancements')
    console.run(['function round_trip:place'])
    still = set(re.findall(r'shared (molten_\w+)', console.run(['function round_trip:shared'])))
    start = os.path.getsize(console.log)
    console.run(['tick sprint 3000'])
    console.wait_for(start, r'Sprint completed')
    data = blocks(console.run([f'data get block {x} {y} {z + dz}' for *_, (x, z) in rigs.rigs
                               for y, dz in ((-58, -1), (-58, 0), (-59, 0), (-60, 0))]))
    results = [judge(rig, data) for rig in rigs.rigs]
    results.append((not still, f'{"FAIL" if still else "PASS"} tags: {len(still)} of {len(ours)} of our fluids are in '
                    f'the shared tags these mods read' + (f' ({" ".join(sorted(still)[:8])} ...)' if still else '')))
    for _, line in results:
        print(line)
    if not metals:
        results.append((False, 'FAIL no metal is shared with these mods, so nothing was poured'))
    bad = sum(not ok for ok, _ in results)
    print(f'{len(results) - bad} of {len(results)} checks passed for {len(metals)} metals')
    return bad


if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    sys.exit(1 if main(sys.argv[1]) else 0)
