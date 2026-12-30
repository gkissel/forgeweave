"""Make every partner item our load conditions wait for, so that the `open` pass loads what `bare` cannot.

usage: python3 -I open_gates.py <neoforge-jar> <out-dir>

Writes <out-dir>/items.txt, the ids the probe registers as plain items on both loaders: each id of a mod that
a `neoforge:item_exists` condition names an item of, and one `census:` item for each tag a
`forgeweave:common_tag_filled` condition names. The tag files that hold the latter go in <out-dir>/data.
`mod_loaded` gates stay closed, since what they guard needs the partner's own recipe types. So do the gates
of a mod whose fluids our recipes pour, since the probe makes items only.
"""
import json, os, re, sys, zipfile


def gates(condition, items, tags):
    if condition['type'] == 'neoforge:item_exists':
        items.add(condition['item'])
    elif condition['type'] == 'forgeweave:common_tag_filled':
        tags.update(condition['tags'])
    value = condition.get('value')
    for child in condition.get('values', []) + ([value] if isinstance(value, dict) else []):
        gates(child, items, tags)


def fluid_mods(data, mods, in_fluid=False):
    """Adds the namespace of every fluid the file names."""
    if isinstance(data, dict):
        for key, value in data.items():
            fluid_mods(value, mods, 'fluid' in key or in_fluid and key == 'id')
    elif isinstance(data, list):
        for value in data:
            fluid_mods(value, mods, in_fluid)
    elif in_fluid and isinstance(data, str) and not data.startswith('#'):
        mods.add(data.partition(':')[0])


def main(jar, out):
    items, tags, pours, named = set(), set(), set(), set()
    with zipfile.ZipFile(jar) as z:
        for name in z.namelist():
            if name.startswith('data/') and name.endswith('.json'):
                text = z.read(name).decode()
                data = json.loads(text)
                if name.startswith('data/forgeweave/forgeweave/'):  # our own registries: recipes and materials
                    named.update(re.findall(r'"([a-z0-9_.-]+:[a-z0-9_./-]+)"', text))
                fluid_mods(data, pours)
                for condition in data.get('neoforge:conditions', []) if isinstance(data, dict) else []:
                    gates(condition, items, tags)
    closed = pours - {'forgeweave', 'minecraft'}
    partners = {item.partition(':')[0] for item in items} - closed - {'forgeweave', 'minecraft'}
    items = {name for name in named if name.partition(':')[0] in partners}
    for tag in tags:
        namespace, path = tag.split(':')
        item = 'census:' + path.replace('/', '_')
        items.add(item)
        file = f'{out}/data/{namespace}/tags/item/{path}.json'
        os.makedirs(os.path.dirname(file), exist_ok=True)
        with open(file, 'w') as f:
            json.dump({'values': [item]}, f)
    with open(f'{out}/items.txt', 'w') as f:
        f.write('\n'.join(sorted(items)) + '\n')
    print(f'open pass: {len(items)} items, {len(tags)} tags; left closed: {", ".join(sorted(closed))}')


if __name__ == '__main__':
    main(*sys.argv[1:3])
