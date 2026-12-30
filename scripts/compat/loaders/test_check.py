"""Self-check for check.py: python3 -I scripts/compat/loaders/test_check.py (no server needed)."""
import json, os, subprocess, sys, tempfile, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
CENSUS = ['entry\tforgeweave:material\tforgeweave:iron', 'recipe\tforgeweave:grout\tminecraft:crafting_shaped\tminecraft:clay',
          'tag\tminecraft:item\tc:ingots/iron\tminecraft:iron_ingot']
ITEM = {'model': {'type': 'minecraft:model', 'model': 'forgeweave:item/grout'}}
MODEL = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'forgeweave:item/grout'}}
STATE = {'variants': {'': {'fabric:type': 'forgeweave:connected_pane', 'model': 'forgeweave:item/grout'}}}


def check(neo=CENSUS, fabric=CENSUS, log='[t] [main/INFO]: fine\n', item=ITEM, model=MODEL, state=STATE, differences=''):
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(f'{d}/bare')
        open(f'{d}/differences.txt', 'w').write(differences)
        open(f'{d}/log-allowlist.txt', 'w').write('known noise :: it is known\n')
        for loader, lines in (('neoforge', neo), ('fabric', fabric)):
            if lines is not None:
                open(f'{d}/bare/{loader}.census', 'w').write('\n'.join(lines) + '\n')
        open(f'{d}/bare/fabric.log', 'w').write(log)
        with zipfile.ZipFile(f'{d}/fabric.jar', 'w') as z:
            z.writestr('assets/forgeweave/items/grout.json', json.dumps(item))
            z.writestr('assets/forgeweave/models/item/grout.json', json.dumps(model))
            z.writestr('assets/forgeweave/blockstates/grout.json', json.dumps(state))
            z.writestr('assets/forgeweave/textures/item/grout.png', b'')
        return subprocess.run([sys.executable, '-I', f'{HERE}/check.py', d, f'{d}/fabric.jar', d, 'bare'],
                              capture_output=True, text=True).returncode


assert check() == 0, 'two equal servers pass'
assert check(fabric=None) == 1, 'a server that never wrote its census fails'
assert check(fabric=CENSUS[1:]) == 1, 'a missing material fails'
assert check(neo=CENSUS[1:]) == 1, 'a material only Fabric has fails'
changed = [CENSUS[0], CENSUS[1].replace('clay', 'dirt'), CENSUS[2]]
assert check(fabric=changed) == 1, 'a recipe that takes another item fails'
assert check(fabric=changed, differences='^different: recipe\tforgeweave:grout\t :: a reason\n') == 0, 'an explained one passes'
assert check(differences='^different: recipe :: a reason\n') == 1, 'a reason nothing needs fails'
assert check(log="[t] [main/ERROR]: Couldn't load tag c:ingots/iron\n") == 1, 'an error in the log fails'
assert check(log='[t] [main/WARN]: known noise\n') == 0, 'an allowlisted line passes'
assert check(item={'model': {'type': 'neoforge:fluid_container'}}) == 1, 'a NeoForge model type fails'
assert check(item={'model': {'type': 'minecraft:model', 'model': 'forgeweave:item/gone'}}) == 1, 'a missing model fails'
assert check(model={'textures': {'layer0': 'forgeweave:item/gone'}}) == 1, 'a missing texture fails'
assert check(state={'variants': {'': {'type': 'forgeweave:connected_pane', 'model': 'forgeweave:item/grout'}}}) == 1, \
    "NeoForge's spelling of a blockstate model type fails"
print('ok')
