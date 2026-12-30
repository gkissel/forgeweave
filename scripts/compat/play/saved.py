"""Reads what a world has saved of a mod: the states of its blocks, and every block entity and entity."""
import gzip, io, struct, zlib
from pathlib import Path


def nbt(data):
    stream = io.BytesIO(data)

    def number(form):
        return struct.unpack(form, stream.read(struct.calcsize(form)))[0]

    def text():
        return stream.read(number('>H')).decode('utf8', 'replace')

    def value(kind):
        if kind <= 6:
            return number({1: '>b', 2: '>h', 3: '>i', 4: '>q', 5: '>f', 6: '>d'}[kind])
        if kind == 7:
            return list(stream.read(number('>i')))
        if kind == 8:
            return text()
        if kind == 9:
            inner = number('>b')
            return [value(inner) for _ in range(number('>i'))]
        if kind == 10:
            compound = {}
            while inner := number('>b'):
                name = text()
                compound[name] = value(inner)
            return compound
        return [number('>i' if kind == 11 else '>q') for _ in range(number('>i'))]
    kind = number('>b')
    text()
    return value(kind)


def chunks(folder):
    for file in sorted(Path(folder).glob('*.mca')):
        data = file.read_bytes()
        for index in range(1024 if len(data) >= 8192 else 0):
            place = struct.unpack('>I', data[index * 4:index * 4 + 4])[0] >> 8
            if place:
                length, packed = struct.unpack('>IB', data[place * 4096:place * 4096 + 5])
                raw = data[place * 4096 + 5:place * 4096 + 4 + length]
                yield nbt(zlib.decompress(raw) if packed == 2 else gzip.decompress(raw) if packed == 1 else raw)


def name(state):
    """A block state as text. Up to 26.3 it has a Name and Properties, since then an id and properties, or is the id alone."""
    if isinstance(state, str):
        return state
    if '' in state:
        return state['']
    more = state.get('Properties') or state.get('properties') or {}
    return (state.get('Name') or state['id']) + (str(sorted(more.items())) if more else '')


def states(section):
    """The state of each of the 4,096 blocks of a section."""
    held = section.get('block_states', {})
    palette = [name(state) for state in held.get('palette', [])]
    if len(palette) <= 1:
        return palette * 4096
    bits = max(4, (len(palette) - 1).bit_length())
    each, names = 64 // bits, []
    for word in held['data']:
        word &= (1 << 64) - 1
        names += [palette[word >> bits * n & (1 << bits) - 1] for n in range(each)]
    return names[:4096]


def world(folder, mod):
    """By place: the mod's blocks, the block entities, and by id and position the entities."""
    dimension = Path(folder) / 'dimensions/minecraft/overworld'
    dimension = dimension if dimension.exists() else Path(folder)
    found = {}
    for chunk in chunks(dimension / 'region'):
        for section in chunk.get('sections', []):
            for n, state in enumerate(states(section)):
                if state.startswith(mod + ':'):
                    found[f"block {chunk['xPos'] * 16 + n % 16} {section['Y'] * 16 + n // 256} {chunk['zPos'] * 16 + n // 16 % 16}"] = state
        for held in chunk.get('block_entities', []):
            found[f"block entity {held['x']} {held['y']} {held['z']}"] = held
    for chunk in chunks(dimension / 'entities'):
        for held in chunk.get('Entities', []):
            held.get('attributes', []).sort(key=lambda attribute: attribute['id'])  # they come in no fixed order
            found[f"entity {held['id']} {held['UUID']}"] = held
    return found
