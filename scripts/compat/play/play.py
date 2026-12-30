#!/usr/bin/env python3
"""Plays built jars in ordinary clients on an ordinary server, with no development setup around them.

    play.py survival --fabric-jar forgeweave-fabric-X.jar [--mods a.jar b.jar ...] [--guest] [--minutes N]
    play.py speed --fabric-jar ... --neoforge-jar ...

Each client gets a hidden display of its own (sway with Xwayland), so nothing opens on the desktop. The game,
its libraries and the loaders download once into ~/.cache/forgeweave-play. README.md has the scenarios.
"""
import argparse, hashlib, json, os, re, shutil, signal, subprocess, sys, tempfile, time, urllib.request, uuid
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[2]
CACHE = Path(os.environ.get('FW_PLAY_CACHE', Path.home() / '.cache/forgeweave-play'))
OUT = Path(os.environ.get('FW_PLAY_OUT', REPO / 'build/play'))
JAVA = os.environ.get('FW_JAVA') or shutil.which('java')
# A wrapper for the heavy processes, such as one that lowers their priority.
NICE = os.environ.get('FW_PLAY_WRAP', '').split()
PORT = int(os.environ.get('FW_PLAY_PORT', '25599'))


def prop(name):
    return re.search(rf'^{name}=(.*)$', (REPO / 'gradle.properties').read_text(), re.M).group(1).strip()


MC, LOADER, FABRIC_API, NEO = prop('minecraft_version'), prop('fabric_loader_version'), prop('fabric_api_version'), prop('neo_version')
NEO = os.environ.get('FW_NEO', NEO)  # some mods want a newer one than we build with


def fetch(url, to, sha1=None):
    to = Path(to)
    if to.exists() and (not sha1 or hashlib.sha1(to.read_bytes()).hexdigest() == sha1):
        return to
    to.parent.mkdir(parents=True, exist_ok=True)
    part = to.with_suffix(to.suffix + '.part')
    request = urllib.request.Request(url, headers={'User-Agent': 'compat-play/1'})
    with urllib.request.urlopen(request) as reply, open(part, 'wb') as out:
        shutil.copyfileobj(reply, out)
    if sha1 and hashlib.sha1(part.read_bytes()).hexdigest() != sha1:
        raise SystemExit(f'{url} did not download whole')
    part.rename(to)
    return to


def fetch_json(url, to):
    return json.loads(fetch(url, to).read_text())


# ---------------------------------------------------------------------------------------------- installs

def allowed(rules):
    """Whether launcher rules let something through on 64-bit Linux without extra features."""
    verdict = not rules
    for rule in rules:
        system = rule.get('os', {})
        if rule.get('features') or system.get('name', 'linux') != 'linux' or system.get('arch', 'x86_64') not in ('x86_64', 'amd64'):
            continue
        verdict = rule['action'] == 'allow'
    return verdict


def maven_path(name):
    group, artifact, version, *rest = name.split(':')
    classifier = '-' + rest[0] if rest else ''
    return f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}{classifier}.jar"


def vanilla():
    index = fetch_json('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json', CACHE / f'manifest-{MC}.json')
    url = next(version['url'] for version in index['versions'] if version['id'] == MC)
    info = fetch_json(url, CACHE / f'versions/{MC}/{MC}.json')
    fetch(info['downloads']['client']['url'], CACHE / f'versions/{MC}/{MC}.jar', info['downloads']['client']['sha1'])
    assets = fetch_json(info['assetIndex']['url'], CACHE / f"assets/indexes/{info['assetIndex']['id']}.json")
    loom = Path.home() / '.gradle/caches/fabric-loom/assets/objects'
    for asset in assets['objects'].values():
        path = f"{asset['hash'][:2]}/{asset['hash']}"
        to = CACHE / 'assets/objects' / path
        if not to.exists():
            if (loom / path).exists():
                to.parent.mkdir(parents=True, exist_ok=True)
                os.link(loom / path, to)
            else:
                fetch(f'https://resources.download.minecraft.net/{path}', to)
    return info


def libraries(info):
    jars = {}
    for library in info['libraries']:
        if not allowed(library.get('rules', [])):
            continue
        artifact = library.get('downloads', {}).get('artifact')
        name = library['name'].split('@')[0]
        parts = name.split(':')
        key = (parts[0], parts[1], tuple(parts[3:]))
        path = artifact['path'] if artifact else maven_path(name)
        to = CACHE / 'libraries' / path
        url = artifact['url'] if artifact else library['url'].rstrip('/') + '/' + path
        if url:
            fetch(url, to, artifact.get('sha1') if artifact else library.get('sha1'))
        jars.setdefault(key, to)
    return jars


def client_install(loader):
    """The class path, main class and extra arguments of a client, from the loader's own launcher profile."""
    base = vanilla()
    if loader == 'fabric':
        profile = fetch_json(f'https://meta.fabricmc.net/v2/versions/loader/{MC}/{LOADER}/profile/json',
                             CACHE / f'versions/fabric-{MC}-{LOADER}.json')
    else:
        target = CACHE / f'neoforge-client-{NEO}'
        done = list(target.glob('versions/neoforge-*/*.json'))
        if not done:
            installer = fetch(f'https://maven.neoforged.net/releases/net/neoforged/neoforge/{NEO}/neoforge-{NEO}-installer.jar',
                              target / 'installer.jar')
            (target / 'launcher_profiles.json').write_text('{"profiles": {}}')
            (target / f'versions/{MC}').mkdir(parents=True, exist_ok=True)
            for suffix in ('jar', 'json'):
                shutil.copy(CACHE / f'versions/{MC}/{MC}.{suffix}', target / f'versions/{MC}/{MC}.{suffix}')
            subprocess.run([JAVA, '-jar', installer, '--installClient', target], cwd=target, check=True, stdout=subprocess.DEVNULL)
            done = list(target.glob('versions/neoforge-*/*.json'))
        profile = json.loads(done[0].read_text())
        for made in (target / 'libraries').rglob('*.jar'):
            to = CACHE / 'libraries' / made.relative_to(target / 'libraries')
            if not to.exists():
                to.parent.mkdir(parents=True, exist_ok=True)
                os.link(made, to)
    jars = libraries(profile)
    for key, jar in libraries(base).items():
        jars.setdefault(key, jar)
    paths = list(dict.fromkeys(str(jar) for jar in jars.values()))
    if loader == 'fabric':
        paths.append(str(CACHE / f'versions/{MC}/{MC}.jar'))
    words = {'${library_directory}': str(CACHE / 'libraries'), '${classpath_separator}': ':', '${version_name}': profile['id'],
             '${natives_directory}': str(CACHE / 'natives'), '${launcher_name}': 'play', '${launcher_version}': '1',
             '${classpath}': ':'.join(paths), '${primary_jar_name}': f'{MC}.jar'}

    def flat(arguments):
        for argument in arguments:
            if isinstance(argument, dict):
                if allowed(argument['rules']):
                    value = argument['value']
                    yield from ([value] if isinstance(value, str) else value)
            else:
                yield argument

    def fill(text):
        for word, value in words.items():
            text = text.replace(word, value)
        return text
    jvm = [fill(a) for a in flat(base['arguments']['jvm']) if a not in ('-cp', '${classpath}')]
    jvm += [fill(a).strip() for a in flat(profile['arguments'].get('jvm', []))]
    game = [fill(a) for a in flat(profile['arguments'].get('game', []))]
    return {'jvm': jvm, 'classpath': ':'.join(paths), 'main': profile['mainClass'], 'game': game, 'assets': base['assetIndex']['id']}


def server_install(loader):
    compat = Path(os.environ.get('FW_COMPAT_CACHE', Path.home() / '.cache/forgeweave-compat'))
    base = compat / (f'fabric-{MC}-{LOADER}' if loader == 'fabric' else f'neoforge-{NEO}')
    if not base.exists():
        raise SystemExit(f'{base} is missing: scripts/compat/loaders/run_loaders.sh installs both servers')
    return base


# ---------------------------------------------------------------------------------------------- processes

class Server:
    def __init__(self, folder, loader, mods, properties, memory='2500M', world=None):
        self.folder, self.loader, self.memory = Path(folder), loader, memory
        base = server_install(loader)
        self.folder.mkdir(parents=True, exist_ok=True)
        for item in base.iterdir():
            to = self.folder / item.name
            if not to.exists() and item.name not in ('mods', 'world', 'logs', 'config', 'installer.jar'):
                os.symlink(item, to)
        shutil.rmtree(self.folder / 'mods', ignore_errors=True)
        (self.folder / 'mods').mkdir()
        for mod in mods:
            shutil.copy(mod, self.folder / 'mods')
        if world and not (self.folder / 'world').exists():
            shutil.copytree(world, self.folder / 'world')
        (self.folder / 'eula.txt').write_text('eula=true\n')
        # Written at once, as is the default, chunks can keep a busy disk minutes behind: drops then come back late.
        settings = {'sync-chunk-writes': 'false', 'online-mode': 'false', 'server-port': PORT, 'spawn-protection': 0, 'view-distance': 12, 'simulation-distance': 8,
                    'max-tick-time': -1, 'enable-command-block': 'true', 'motd': 'play', 'allow-flight': 'true', 'enforce-secure-profile': 'false', **properties}
        (self.folder / 'server.properties').write_text(''.join(f'{key}={value}\n' for key, value in settings.items()))
        (self.folder / 'ops.json').write_text(json.dumps([
            {'uuid': offline(name), 'name': name, 'level': 4, 'bypassesPlayerLimit': True} for name in ('Host', 'Guest')]))

    def start(self):
        began = time.time()
        if self.loader == 'fabric':
            command = [JAVA, f'-Xmx{self.memory}', '-jar', 'fabric-server-launch.jar', 'nogui']
        else:
            arguments = next((self.folder / 'libraries/net/neoforged/neoforge').glob('*/unix_args.txt'))
            command = [JAVA, f'-Xmx{self.memory}', f'@{arguments.relative_to(self.folder)}', 'nogui']
        self.console = open(self.folder / 'console.out', 'ab')
        self.start_at = self.console.tell()
        self.process = subprocess.Popen(NICE + command, cwd=self.folder, stdin=subprocess.PIPE, stdout=self.console,
                                        stderr=subprocess.STDOUT, start_new_session=True)
        while 'Done (' not in self.text():
            if self.process.poll() is not None or time.time() - began > 900:
                raise SystemExit('the server did not start:\n' + self.text()[-3000:])
            time.sleep(0.5)
        self.boot = time.time() - began
        print(f'server up in {self.boot:.1f}s', flush=True)
        return self

    def text(self):
        with open(self.folder / 'console.out', 'rb') as file:
            file.seek(self.start_at)
            return file.read().decode(errors='replace')

    def command(self, line, wait=1.0):
        before = len(self.text())
        self.process.stdin.write((line + '\n').encode())
        self.process.stdin.flush()
        time.sleep(wait)
        return self.text()[before:]

    def java(self):
        """The game's own process, below whatever wraps it."""
        found = subprocess.run(['pgrep', '-f', '-n', '--', f'-Xmx{self.memory} .*nogui'], capture_output=True, text=True).stdout.split()
        return found[-1] if found else None

    def stop(self):
        if self.process.poll() is None:
            self.command('stop', 0)
            try:
                self.process.wait(180)
            except subprocess.TimeoutExpired:
                os.killpg(self.process.pid, signal.SIGKILL)
                raise SystemExit('the server did not stop')


def offline(name):
    digest = bytearray(hashlib.md5(f'OfflinePlayer:{name}'.encode()).digest())
    digest[6] = digest[6] & 0x0f | 0x30
    digest[8] = digest[8] & 0x3f | 0x80
    return str(uuid.UUID(bytes=bytes(digest)))


class Display:
    """A hidden screen with a window manager, so that the client's window has the focus."""
    # What picks the graphics card. For the game alone: a window manager that has them leaks the card's memory.
    CARD = ('__NV_PRIME_RENDER_OFFLOAD', '__GLX_VENDOR_LIBRARY_NAME', '__EGL_VENDOR_LIBRARY_FILENAMES')

    def __init__(self):
        self.work = Path(tempfile.mkdtemp(prefix='play-display-'))
        (self.work / 'report.sh').write_text(f'printf "%s\\n" "$DISPLAY" > "{self.work}/display"\n')
        (self.work / 'config').write_text('xwayland enable\ndefault_border none\ndefault_floating_border none\n'
                                          f'output HEADLESS-1 resolution 1920x1080\nexec sh "{self.work}/report.sh"\n')
        environment = {key: value for key, value in os.environ.items()
                       if key not in ('DISPLAY', 'WAYLAND_DISPLAY', 'HYPRLAND_INSTANCE_SIGNATURE', 'SWAYSOCK', 'I3SOCK', *self.CARD)}
        self.card = {key: os.environ[key] for key in self.CARD if key in os.environ}
        self.environment = environment
        self.process = subprocess.Popen(['sway', '-c', self.work / 'config'], stdout=open(self.work / 'sway.log', 'wb'), stderr=subprocess.STDOUT,
                                        env={**environment, 'WLR_BACKENDS': 'headless', 'WLR_LIBINPUT_NO_DEVICES': '1'})
        for _ in range(100):
            if (self.work / 'display').exists() and (self.work / 'display').read_text().strip():
                break
            time.sleep(0.1)
        self.name = (self.work / 'display').read_text().strip()
        if not self.name or self.name == os.environ.get('DISPLAY'):
            raise SystemExit('no hidden display')

    def close(self):
        self.process.terminate()
        self.process.wait()
        shutil.rmtree(self.work, ignore_errors=True)


class Client:
    def __init__(self, name, folder, loader, mods, script, shared, memory='2G', properties=(), options=()):
        self.name, self.folder = name, Path(folder)
        self.folder.mkdir(parents=True, exist_ok=True)
        shutil.rmtree(self.folder / 'mods', ignore_errors=True)
        (self.folder / 'mods').mkdir()
        for mod in mods:
            shutil.copy(mod, self.folder / 'mods')
        settings = {'soundCategory_master': '0.0', 'pauseOnLostFocus': 'false', 'onboardAccessibility': 'false', 'tutorialStep': 'none',
                    'skipMultiplayerWarning': 'true', 'renderDistance': '12', 'enableVsync': 'false', 'joinedFirstServer': 'true',
                    'guiScale': '0', **dict(options)}
        (self.folder / 'options.txt').write_text(''.join(f'{key}:{value}\n' for key, value in settings.items()))
        install = client_install(loader)
        self.display = Display()
        properties = {'play.script': script, 'play.shared': shared, 'play.server': f'localhost:{PORT}', **dict(properties)}
        command = [JAVA, f'-Xmx{memory}', *[f'-D{key}={value}' for key, value in properties.items()], *install['jvm'],
                   '-cp', install['classpath'], install['main'], *install['game'],
                   '--username', name, '--version', MC, '--gameDir', self.folder, '--assetsDir', CACHE / 'assets',
                   '--assetIndex', install['assets'], '--uuid', offline(name).replace('-', ''), '--accessToken', '0',
                   '--width', '1920', '--height', '1080']
        (self.folder / 'play.log').unlink(missing_ok=True)
        self.process = subprocess.Popen(NICE + [str(part) for part in command], cwd=self.folder, start_new_session=True,
                                        stdout=open(self.folder / 'console.out', 'wb'), stderr=subprocess.STDOUT,
                                        env={**self.display.environment, **self.display.card, 'DISPLAY': self.display.name})

    def log(self):
        path = self.folder / 'play.log'
        return path.read_text() if path.exists() else ''

    def java(self):
        found = subprocess.run(['pgrep', '-f', '-n', '--', f'--username {self.name} '], capture_output=True, text=True).stdout.split()
        return found[-1] if found else None

    def stuck(self, log):
        """An error screen, or two silent minutes. An hour of game time in one go is silent for longer."""
        console = self.folder / 'console.out'
        last = max(path.stat().st_mtime for path in (console, self.folder / 'play.log') if path.exists())
        with open(console, 'rb') as file:
            file.seek(max(0, console.stat().st_size - 20000))
            tail = file.read().decode(errors='replace')
        broken = 'Incompatible mods found!' in tail or 'to a broken mod state' in tail or 'Mixin apply for mod' in tail and 'FAILED' in tail
        return broken or time.time() - last > (600 if log.rstrip().endswith('== hour') else 120)

    def wait(self, limit):
        """Waits for the script to end, printing its log. Returns whether it got through."""
        shown, began = 0, time.time()
        while self.process.poll() is None and time.time() - began < limit:
            text = self.log()
            if len(text) > shown:
                print(''.join(f'  {self.name}: {line}\n' for line in text[shown:].splitlines()), end='', flush=True)
                shown = len(text)
            if self.stuck(text):
                print(f'  {self.name}: STUCK, nothing new in its logs for 2 minutes or it could not load a mod', flush=True)
                os.killpg(self.process.pid, signal.SIGKILL)
                break
            time.sleep(2)
        print(''.join(f'  {self.name}: {line}\n' for line in self.log()[shown:].splitlines()), end='', flush=True)
        return self.log().rstrip().endswith('DONE')

    def close(self):
        if self.process.poll() is None:
            try:
                self.process.wait(60 if self.log().rstrip().endswith('DONE') else 1)
            except subprocess.TimeoutExpired:
                os.killpg(self.process.pid, signal.SIGKILL)
                self.process.wait()
        self.display.close()


# ---------------------------------------------------------------------------------------------- the bot

def driver(loader, mod):
    """The bot as a mod. NeoForge's is compiled against the mod's jar and the loader's. Fabric's comes from Gradle, because
    the game has other class names there on 1.21.1, which Loom has to put in (fabric/build.gradle)."""
    install = client_install(loader)
    work = OUT / f'driver-{loader}'
    shutil.rmtree(work, ignore_errors=True)
    classes = work / 'classes'
    classes.mkdir(parents=True)
    path = install['classpath'] + ':' + str(mod)
    if loader == 'fabric':
        import zipfile
        subprocess.run([*os.environ.get('FW_GRADLE', './gradlew').split(), '-q', ':fabric:remapPlayJar'], cwd=REPO, check=True)
        with zipfile.ZipFile(next((REPO / 'fabric/build/compat').glob('*-play.jar'))) as built:
            built.extractall(classes, [name for name in built.namelist() if name.endswith('.class')])
        (classes / 'fabric.mod.json').write_text(json.dumps({
            'schemaVersion': 1, 'id': 'forgeweave_play', 'version': '1', 'environment': 'client',
            'entrypoints': {'client': ['fabric.FabricPlay']}}))
    else:
        # The game as NeoForge patches it, then as Mojang names it, but not Mojang's own file, whose names are scrambled.
        jars = sorted((CACHE / f'neoforge-client-{NEO}/libraries').rglob('*.jar'), key=lambda jar: not re.fullmatch(r'neoforge-.*-client\.jar', jar.name))
        path = ':'.join([*(str(jar) for jar in jars if not re.fullmatch(r'client-.*-slim\.jar', jar.name)), str(mod), install['classpath']])
        (classes / 'META-INF').mkdir()
        (classes / 'META-INF/neoforge.mods.toml').write_text(
            'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="forgeweave_play"\nversion="1"\ndisplayName="play"\n')
    javac = Path(JAVA).resolve().parent / 'javac'
    if loader != 'fabric':
        sources = [*(HERE / 'src/play').glob('*.java'), *(HERE / f'src/{loader}').glob('*.java')]
        subprocess.run([javac, '-nowarn', '-proc:none', '-Xlint:none', '-Xlint:-deprecation', '-d', classes, '-cp', path, *sources], check=True)
    jar = work / f'forgeweave-play-{loader}.jar'
    subprocess.run([javac.parent / 'jar', '--create', '--file', jar, '-C', classes, '.'], check=True)
    return jar


def fabric_api():
    return fetch('https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{0}/fabric-api-{0}.jar'.format(FABRIC_API.replace('+', '%2B')),
                 CACHE / f'mods/fabric-api-{FABRIC_API}.jar')


def heap(pid):
    """Megabytes the game still holds after a full collection."""
    if not pid:
        return None
    jcmd = Path(JAVA).resolve().parent / 'jcmd'
    subprocess.run([jcmd, pid, 'GC.run'], capture_output=True)
    text = subprocess.run([jcmd, pid, 'GC.heap_info'], capture_output=True, text=True).stdout
    used = re.search(r'used (\d+)([KM])', text)
    return None if not used else int(used.group(1)) // (1024 if used.group(2) == 'K' else 1)


def problems(text):
    """Lines a player would worry about."""
    allowlist = [re.compile(line) for line in (HERE / 'log-allowlist.txt').read_text().splitlines() if line and not line.startswith('#')]
    return [line for line in text.splitlines() if re.search(r'/(WARN|ERROR|FATAL)\]|Exception', line) and not any(a.search(line) for a in allowlist)]


# ---------------------------------------------------------------------------------------------- scenarios

def report(title, text):
    found = problems(text)
    print(f'{title}: {len(found)} lines worth a look')
    for line, count in sorted({re.sub(r'^\[[^]]*\] ?', '', line): sum(line.split('] ', 1)[-1] == other.split('] ', 1)[-1] for other in found)
                               for line in found}.items(), key=lambda pair: -pair[1])[:40]:
        print(f'    {count}x {line[:300]}')


def survival(options):
    """The whole loop from an empty inventory, a second player, and what a session does to both."""
    folder, shared = OUT / 'survival', OUT / 'survival/shared'
    if not options.keep:
        shutil.rmtree(folder, ignore_errors=True)
        shutil.rmtree(shared, ignore_errors=True)
    shared.mkdir(parents=True, exist_ok=True)
    (shared / 'host-done').unlink(missing_ok=True)
    bot = driver('fabric', options.fabric_jar)
    server_mods = [fabric_api(), options.fabric_jar, *options.mods]
    server = Server(folder / 'server', 'fabric', [mod for mod in server_mods if runs_on(mod, 'server')],
                    {'level-seed': options.seed, 'gamemode': 'survival', 'difficulty': 'easy'}).start()
    clients, passed = [], True
    try:
        first = heap(server.java())
        client_mods = [*server_mods, bot]
        host = Client('Host', folder / 'host', 'fabric', client_mods, 'loop', shared, properties={'play.from': options.step}.items())
        clients.append(host)
        guest = None
        if options.guest:
            guest = Client('Guest', folder / 'guest', 'fabric', client_mods, 'guest', shared, properties={'play.minutes': str(options.minutes)}.items())
            clients.append(guest)
        passed = host.wait(4 * 3600)
        if guest:
            if not passed:
                (shared / 'host-done').write_text('')
            passed &= guest.wait(options.minutes * 60 + 1200)
        print(f'server heap after a collection: {first} MB at the start, {heap(server.java())} MB at the end')
        for client in clients:
            client.close()
        report('server log', server.text())
        for client in clients:
            report(f'{client.name} log', (client.folder / 'console.out').read_text(errors='replace'))
        clients.clear()
        if passed:
            server.stop()
            server.start()
            again = Client('Host', folder / 'host', 'fabric', client_mods, 'after-restart', shared)
            clients.append(again)
            passed = again.wait(900)
            report('server log after the restart', server.text())
    finally:
        for client in clients:
            client.close()
        server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def scene():
    """Commands for a flat world: a smeltery of the largest size at work, and 20 mobs that fight and do not die."""
    def saved(name):
        return '{' + saved_item(name) + '}'
    lines = ['gamerule doDaylightCycle false', 'gamerule doWeatherCycle false', 'gamerule doMobSpawning false', 'gamerule mobGriefing false',
             'time set midnight', 'difficulty hard', 'forceload add -32 -32 64 64',
             'fill 0 -60 0 10 -54 10 forgeweave:seared_bricks', 'fill 1 -59 1 9 -54 9 air',
             'fill 10 -58 1 10 -55 9 forgeweave:seared_glass', 'fill 0 -59 1 0 -59 9 forgeweave:seared_tank',
             'setblock 5 -59 0 forgeweave:standard_core[facing=north]']
    lines += [f'data merge block 0 -59 {z} {{tank:{{Fluid:{{amount:4000,id:"minecraft:lava"}}}}}}' for z in range(1, 10)]
    lines += ['fill 30 -60 0 50 -60 20 minecraft:stone', 'fill 30 -59 0 50 -56 20 minecraft:glass hollow',
              'fill 30 -56 0 50 -56 20 minecraft:light', 'fill 31 -59 1 49 -57 19 air']
    armor = ','.join(saved(f'm4_3_armor_{piece}') for piece in ('boots', 'leggings', 'chestplate', 'helmet'))
    worn = f"ArmorItems:[{armor}],HandItems:[{saved('m3_5_tool_broadsword_smite_necrotic')},{{}}]"
    tough = 'PersistenceRequired:1b,Health:1024f,attributes:[{id:"minecraft:generic.max_health",base:1024d}]'
    for i in range(10):
        lines.append(f'summon zombie {33 + i} -59 5 {{{tough},{worn}}}')
        lines.append(f'summon iron_golem {33 + i} -59 12 {{{tough}}}')
    return lines


def ore(server):
    """Fills the smeltery's slots again, by the way items thrown in from above take."""
    for i in range(24):
        server.command(f'summon item {1.5 + i % 8} -55 {2.5 + i // 8 * 2} {{Item:{{id:"minecraft:raw_iron",count:64}}}}', 0.02)
    time.sleep(3)


def sprint(server, ticks):
    """Milliseconds a tick takes when the server runs as fast as it can."""
    before = len(server.text())
    server.command(f'tick sprint {ticks}', 0.5)
    began = time.time()
    while 'Sprint completed' not in (said := server.text()[before:]) and time.time() - began < 600:
        time.sleep(0.5)
    found = re.findall(r'Sprint completed with .*?([\d.]+) ms per tick', said)
    if not found:
        raise SystemExit('no sprint result in\n' + said[-1500:])
    return float(found[-1])


def speed(options):
    """The same world, the same Java and the same machine under each loader. Prints a table.

    --step server or --step client does one half. The client's half needs the world the server's half made."""
    folder = OUT / 'speed'
    if options.step != 'client':
        shutil.rmtree(folder, ignore_errors=True)
    jars = {'fabric': options.fabric_jar, 'neoforge': options.neoforge_jar}
    base = {'fabric': [fabric_api()], 'neoforge': []}
    flat = {'level-type': 'minecraft\\:flat', 'level-seed': 'speed', 'generate-structures': 'false', 'view-distance': 10}
    table = []

    def rows(results, half):
        for (what, unit), values in results.items():
            values = {loader: sorted(numbers) for loader, numbers in values.items()}
            table.append((what, unit, values))
        lines = ['| Measured | Fabric | NeoForge | Unit |', '| --- | --- | --- | --- |']
        lines += [f"| {what} | {' '.join(map(str, values.get('fabric', [])))} | {' '.join(map(str, values.get('neoforge', [])))} | {unit} |"
                  for what, unit, values in table]
        (OUT / f'speed-{half}.md').write_text('\n'.join(lines) + '\n')
        print('\n'.join(lines), flush=True)

    def note(results, what, unit, loader, value):
        results.setdefault((what, unit), {}).setdefault(loader, []).append(round(value, 2))
        print(f'{loader}: {what} {value:.2f} {unit}', flush=True)

    # The loaders take turns, so that a busy minute of the machine does not fall on one of them alone.
    turns = [(run, loader) for run in range(options.runs) for loader in (('fabric', 'neoforge') if run % 2 == 0 else ('neoforge', 'fabric'))]
    if options.step != 'client':
        maker = Server(folder / 'maker', 'fabric', [*base['fabric'], jars['fabric']], flat).start()
        for line in scene():
            said = maker.command(line, 0.05)
            if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|Could not', said):
                raise SystemExit(f'{line[:200]}\n{said}')
        ore(maker)
        print(maker.command('data get block 5 -59 0 structure', 2).strip()[-300:])
        maker.command('save-all flush', 5)
        maker.stop()
        results = {}
        for run, loader in turns:
            shutil.rmtree(folder / f'plain-{loader}', ignore_errors=True)
            server = Server(folder / f'plain-{loader}', loader, base[loader], flat).start()
            note(results, 'server start without Forgeweave', 's', loader, server.boot)
            server.stop()
            shutil.rmtree(folder / loader, ignore_errors=True)
            server = Server(folder / loader, loader, [*base[loader], jars[loader]], flat, world=folder / 'maker/world').start()
            note(results, 'server start with it', 's', loader, server.boot)
            time.sleep(10)
            sprint(server, 1200)  # warms the Java machine up
            ore(server)
            note(results, 'server tick, smeltery and 20 mobs in combat', 'ms', loader, sprint(server, 2400))
            server.command('kill @e[type=!player,type=!item]', 2)
            ore(server)
            note(results, 'server tick, smeltery alone', 'ms', loader, sprint(server, 2400))
            server.command('fill 0 -60 0 10 -54 10 air', 2)
            server.command('kill @e[type=item]', 2)
            note(results, 'server tick, empty world', 'ms', loader, sprint(server, 2400))
            note(results, 'server heap after a collection', 'MB', loader, heap(server.java()))
            server.stop()
        rows(results, 'server')

    if options.step != 'server':
        results = {}
        bots = {loader: driver(loader, jars[loader]) for loader in jars}
        for run, loader in turns:
            shutil.rmtree(folder / loader, ignore_errors=True)
            server = Server(folder / loader, loader, [*base[loader], jars[loader]], flat, world=folder / 'maker/world').start()
            try:
                ore(server)
                player = Client('Host', folder / f'client-{loader}', loader, [*base[loader], jars[loader], bots[loader]], 'frames', folder,
                                options={'maxFps': '260', 'renderDistance': '10', 'guiScale': '0'}.items())
                try:
                    if not player.wait(900):
                        raise SystemExit('the client did not finish')
                    for what, unit, value in re.findall(r'measured (.+?), (\w+): ([\d.]+)', player.log()):
                        note(results, what, unit, loader, float(value))
                finally:
                    player.close()
            finally:
                server.stop()
        rows(results, 'client')
    return True


def computer(options):
    """The matrix's CC: Tweaked rig (fixtures/cc-tweaked) on a Fabric server: a computer and a turtle work a smeltery."""
    folder, rig = OUT / 'computer', HERE.parent / 'fixtures/cc-tweaked'
    shutil.rmtree(folder, ignore_errors=True)
    server = Server(folder, 'fabric', [fabric_api(), options.fabric_jar, *options.mods], {'level-type': 'minecraft\\:flat', 'generate-structures': 'false'})
    disks = folder / 'world/computercraft'
    scripts = sorted(rig.glob('*.lua'))
    for lua in scripts:
        for kind in ('computer', 'command_computer'):
            to = disks / kind / lua.stem
            to.mkdir(parents=True)
            shutil.copy(lua, to / 'startup.lua')
            (to / 'no-tank-methods').touch()
    server.start()
    passed = True
    try:
        for line in (rig / 'place.cmds').read_text().splitlines():
            if line and not line.startswith('#'):
                server.command(line, 0.1)
        for lua in scripts:
            began, result = time.time(), ''
            while 'DONE' not in result and time.time() - began < 420:
                time.sleep(1)
                result = ''.join(path.read_text() for path in disks.glob(f'*/{lua.stem}/result.txt'))
            lines = result.splitlines()
            failed = [line for line in lines if line.startswith('FAIL')]
            print(f"computer {lua.stem}: {sum(line.startswith('PASS') for line in lines)} checks passed, {len(failed)} failed"
                  + ('' if 'DONE' in result else ', never finished'))
            print(''.join(f'    {line}\n' for line in failed), end='')
            passed &= not failed and 'DONE' in result
        report('server log', server.text())
    finally:
        server.stop()
    return passed


def worn(material, other, heavy=False, more=''):
    """The four pieces of a set as an armor stand wears them, boots first."""
    parts = [material, other] + ([material] if heavy else [])
    materials = 'head:"forgeweave:%s",parts:[%s]' % (material, ','.join(f'"forgeweave:{part}"' for part in parts))
    return ','.join(f'{{id:"forgeweave:{"heavy_" if heavy else ""}{piece}",count:1,components:{{"forgeweave:tool_materials":{{{materials}}}{more}}}}}'
                    for piece in ('boots', 'leggings', 'chestplate', 'helmet'))


def news(options):
    """What 1.3.4 and 1.3.5 brought that a player sees, on each loader given: worn armor, tanks, raw blocks, the stations' messages,
    a part that is given and one that is dropped, a named mob in a Dusk Cage, two smelteries with one wall."""
    folder, passed = OUT / 'news', True
    shutil.rmtree(folder, ignore_errors=True)
    lines = ['gamerule doDaylightCycle false', 'gamerule doWeatherCycle false', 'gamerule sendCommandFeedback false', 'time set 6000',
             'forceload add -16 -16 63 47', 'fill -8 -61 -8 60 -61 36 smooth_stone']
    trim = ',"minecraft:trim":{material:"minecraft:gold",pattern:"minecraft:sentry"}'
    sets = [worn('wood', 'wood'), worn('stone', 'bone'), worn('iron', 'iron'), worn('copper', 'string'), worn('cobalt', 'cobalt'),
            worn('manyullyn', 'manyullyn'), worn('diamond', 'iron'), worn('obsidian', 'obsidian'), worn('paper', 'wood'), worn('ardite', 'cobalt'),
            worn('iron', 'iron', True), worn('cobalt', 'wood', True), worn('manyullyn', 'bone', True), worn('stone', 'stone', True), worn('steel', 'steel', True),
            worn('iron', 'iron', False, trim), worn('cobalt', 'cobalt', True, trim), worn('gold', 'gold'), worn('netherite', 'netherite'), worn('slime', 'slime')]
    for i, items in enumerate(sets):
        lines.append(f'summon armor_stand {i % 10 * 2 + 0.5} -60 {i // 10 * 12 + 0.5} {{NoGravity:1b,Invulnerable:1b,ArmorItems:[{items}]}}')
    for charge in range(6):
        lines += [f'setblock {30 + charge} -60 0 forgeweave:energized_tank[charge={charge}]{{energy:{charge * 20000}}}',
                  f'setblock {30 + charge} -58 0 forgeweave:energized_tank[overdrive=true,tier={("standard", "nether", "end", "deep")[charge % 4]}]{{energy:{charge * 20000},overdrive:1b}}']
    lines += ['setblock 41 -60 0 forgeweave:raw_cobalt_block', 'setblock 43 -60 0 forgeweave:raw_ardite_block',
              'setblock 50 -60 0 forgeweave:tool_forge', 'setblock 54 -60 0 forgeweave:part_builder']
    # Two smelteries of different tiers share the wall at x = 26. The Standard Core's forms first.
    lines += ['fill 22 -60 14 30 -57 18 forgeweave:seared_bricks', 'fill 23 -59 15 25 -57 17 air', 'fill 27 -59 15 29 -57 17 air',
              'setblock 22 -59 16 forgeweave:seared_tank', 'setblock 30 -59 16 forgeweave:seared_tank',
              'setblock 24 -59 18 forgeweave:standard_core[facing=south]']
    for loader, jar in (('fabric', options.fabric_jar), ('neoforge', options.neoforge_jar)):
        if jar is None:
            continue
        base = [jar] + ([fabric_api()] if loader == 'fabric' else [])
        server = Server(folder / f'server-{loader}', loader, base, {'level-type': 'minecraft\\:flat', 'generate-structures': 'false', 'difficulty': 'peaceful'}).start()
        try:
            for line in lines:
                said = server.command(line, 0.05)
                if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|does not|No such', said):
                    print(f'{line[:200]}\n{said[-300:]}')
            time.sleep(2)
            for charge in range(6):
                print(loader, server.command(f'data get block {30 + charge} -60 0 energy', 0.5).strip()[-60:],
                      'PASS look' if 'Test passed' in server.command(f'execute if block {30 + charge} -60 0 forgeweave:energized_tank[charge={charge}]', 0.5) else 'another look')
            player = Client('Host', folder / f'client-{loader}', loader, [*base, driver(loader, jar)], 'news', folder, options={'lang': options.lang}.items())
            try:
                passed &= player.wait(900)
            finally:
                player.close()
            report(f'{loader} client', (player.folder / 'console.out').read_text(errors='replace'))
            report(f'{loader} server', server.text())
        finally:
            server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def reads(options):
    """Better Combat and Tensura (--mods) read our weapons' numbers off the item: blows of both hands and an Aura Slash, against an iron sword's."""
    folder = OUT / 'reads'
    shutil.rmtree(folder, ignore_errors=True)
    mods = [fabric_api(), options.fabric_jar, *options.mods]
    server = Server(folder / 'server', 'fabric', [mod for mod in mods if runs_on(mod, 'server')],
                    {'level-type': 'minecraft\\:flat', 'generate-structures': 'false', 'difficulty': 'easy'}).start()
    passed = False
    try:
        katana = saved_item('m3_tool_katana_ramp')
        # Better Combat takes the broadsword and the katana in both hands, and gives the other hand a blow with this one.
        dagger = ('id:"forgeweave:dagger",count:1,components:{"forgeweave:tool_materials":{head:"forgeweave:iron",binding:"forgeweave:iron",handle:"forgeweave:iron",'
                  'parts:["forgeweave:iron","forgeweave:iron","forgeweave:iron"]},"forgeweave:tool_stats":{attack_damage:11.0f,durability:200,mining_speed:6.0f},'
                  '"minecraft:max_damage":200,"minecraft:damage":0}')
        for line in ('gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'time set 6000', 'forceload add -16 -16 15 31',
                     f'setblock 4 -60 0 minecraft:chest{{Items:[{{Slot:0b,{saved_item("m3_5_tool_broadsword_smite_necrotic")}}},{{Slot:1b,{katana}}},{{Slot:2b,{dagger}}}]}}'):
            said = server.command(line, 0.1)
            if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|Could not', said):
                print(f'{line[:160]}\n{said[-300:]}')
        player = Client('Host', folder / 'client', 'fabric', [*mods, driver('fabric', options.fabric_jar)], 'reads', folder, memory='3G',
                        properties={'play.mods': ' '.join(Path(mod).name for mod in options.mods)}.items())
        try:
            passed = player.wait(900)
        finally:
            player.close()
        report('server log', server.text())
    finally:
        server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def upgrade(options):
    """A world made with --old-jar, the published build: every saved fixture, a smeltery at work, tanks and a player in our gear.
    --fabric-jar opens it, and everything has to be as it was. --keep takes the last run's old world."""
    folder = OUT / 'upgrade'
    shutil.rmtree(folder / 'new' if options.keep else folder, ignore_errors=True)
    flat = {'level-type': 'minecraft\\:flat', 'generate-structures': 'false', 'difficulty': 'peaceful'}
    subprocess.run([sys.executable, '-I', HERE.parent / 'fixtures_to_cmds.py', REPO / 'src/test/resources/fixtures/save_compat',
                    folder.parent / 'upgrade.cmds', folder.parent / 'upgrade.idx'], check=True)
    fixtures = (folder.parent / 'upgrade.cmds').read_text().splitlines()
    gear = [saved_item(name) for name in ('m4_3_armor_boots', 'm4_3_armor_leggings', 'm4_3_armor_chestplate', 'm4_3_armor_helmet', 'm7_tool_level',
                                          'm3_5_tool_longbow', 'm653_tool_arrow', 'm3_tool_katana_ramp', 'm735_heavy_chestplate', 'm448_tool_shuriken')]
    lines = ['gamerule doDaylightCycle false', 'gamerule doMobSpawning false', 'gamerule sendCommandFeedback true', 'time set 6000', 'forceload add -16 -16 79 31',
             *fixtures, 'setblock 20 -60 0 minecraft:chest{Items:[' + ','.join(f'{{Slot:{i}b,{text}}}' for i, text in enumerate(gear)) + ']}',
             'fill 40 -60 0 50 -54 10 forgeweave:seared_bricks', 'fill 41 -59 1 49 -54 9 air', 'fill 40 -59 1 40 -59 3 forgeweave:seared_tank',
             'setblock 45 -59 0 forgeweave:standard_core[facing=north]', 'setblock 43 -58 0 forgeweave:seared_drain[facing=north]',
             'setblock 43 -58 -1 forgeweave:faucet[facing=south]', 'setblock 43 -59 -1 forgeweave:casting_basin', 'setblock 43 -60 -1 stone']
    lines += [f'data merge block 40 -59 {z} {{tank:{{Fluid:{{amount:4000,id:"minecraft:lava"}}}}}}' for z in (1, 2, 3)]
    lines += [f'setblock {30 + i} -60 0 forgeweave:energized_tank{{energy:{energy}}}' for i, energy in enumerate((0, 1000, 30000, 60000, 100000))]
    lines += [f'summon armor_stand {24 + 2 * i}.5 -60 6.5 {{NoGravity:1b,Tags:["stand{i}"],ArmorItems:[{items}]}}'
              for i, items in enumerate((worn('iron', 'iron'), worn('cobalt', 'cobalt', True), worn('manyullyn', 'bone')))]
    lines += [f'summon item {x} -60 16 {{Item:{{{held}}}}}' for x, held in (
        (58, 'id:"forgeweave:pickaxe_head",count:1'), (61, 'id:"forgeweave:tool_handle",count:3'), (64, saved_item('m3_5_tool_longbow')))]
    places = sorted({tuple(map(int, line.split()[1:4])) for line in lines if line.startswith('setblock')} | {(40, -59, z) for z in (1, 2, 3)})

    def dump(server):
        found = {}
        asked = len(server.text())
        for x, y, z in places:
            server.command(f'data get block {x} {y} {z}', 0.05)
        server.command('list', 0)
        while 'players online' not in server.text()[asked:]:  # the answers come when the server gets to them
            time.sleep(0.5)
        for x, y, z, data in re.findall(r'(-?\d+), (-?\d+), (-?\d+) has the following block data: (.*)', server.text()[asked:]):
            found[f'block {x} {y} {z}'] = data
        for i in range(3):
            said = server.command(f'data get entity @e[tag=stand{i},limit=1] ArmorItems', 3)
            found[f'stand {i}'] = said.split('entity data: ', 1)[1].splitlines()[0]
        for x in (58, 61, 64):  # dropped parts and tools
            said = server.command(f'data get entity @e[type=forgeweave:indestructible_item,x={x},y=-60,z=16,distance=..2,limit=1] Item', 3)
            found[f'drop {x}'] = said.split('entity data: ', 1)[1].splitlines()[0] if 'entity data: ' in said else 'none: ' + said
        return found

    def client(kind, jar):
        player = Client('Host', folder / f'client-{kind}', 'fabric', [fabric_api(), jar, driver('fabric', jar)], f'upgrade-{kind}', folder)
        try:
            good = player.wait(600)
        finally:
            player.close()
        report(f'{kind} client', (player.folder / 'console.out').read_text(errors='replace'))
        return good

    old = Server(folder / 'old', 'fabric', [fabric_api(), options.old_jar], flat).start()
    try:
        for line in [] if options.keep else lines:
            said = old.command(line, 0.05)
            if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|does not', said):
                print(f'{line[:140]}\n{said[-300:]}')
        for i in range(0 if options.keep else 12):
            old.command(f'summon item {41.5 + i % 8} -55 {2.5 + i // 8 * 2} {{Item:{{id:"minecraft:raw_iron",count:3}}}}', 0.02)
        passed = options.keep or client('before', options.old_jar)
        time.sleep(20)
        old.command('tick freeze', 2)
        before = dump(old)
        old.command('save-all flush', 5)
    finally:
        old.stop()
    new = Server(folder / 'new', 'fabric', [fabric_api(), options.fabric_jar], flat, world=folder / 'old/world').start()
    try:
        new.command('tick freeze', 1)
        after = dump(new)
        new.command('tick unfreeze', 1)
        for place, data in after.items():  # 1.3.5 saves when a smeltery formed, and one from before counts as the oldest
            after[place] = data if 'formed_at' in before.get(place, '') else re.sub(r'formed_at: 0L, |, formed_at: 0L', '', data)
        gone = [place for place in before if place not in after]
        changed = [place for place in before if place in after and before[place] != after[place]]
        print(f'{len(before)} blocks, stands and drops: {len(before) - len(gone) - len(changed)} the same, {len(changed)} changed, {len(gone)} gone')
        for place in changed:
            print(f'  {place}\n    old {before[place][:1500]}\n    new {after[place][:1500]}')
        passed &= not gone and not changed and client('after', options.fabric_jar)
        report('new server', new.text())
    finally:
        new.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def rig(options):
    """A rig of the compat matrix (fixtures/<--step>.cmds and .check.cmds) on a Fabric server with --mods: every check must pass."""
    folder, fixtures = OUT / 'rig', HERE.parent / 'fixtures'
    shutil.rmtree(folder, ignore_errors=True)
    server = Server(folder, 'fabric', [mod for mod in [fabric_api(), options.fabric_jar, *options.mods] if runs_on(mod, 'server')],
                    {'level-type': 'minecraft\\:flat', 'generate-structures': 'false'}).start()
    try:
        def lines(name):
            return [line for line in (fixtures / name).read_text().splitlines() if line and not line.startswith('#')]
        for line in lines(f'{options.step}.cmds'):
            said = server.command(line, 0.1)
            if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|Could not', said):
                print(f'{line[:160]}\n{said[-300:]}')
        checks, missing = lines(f'{options.step}.check.cmds'), []
        began = time.time()
        while time.time() - began < 300:
            time.sleep(10)
            missing = [check.split(' PASS ')[1] for check in checks if 'PASS ' not in server.command(check, 0.3)]
            if not missing:
                break
        print(f'{options.step}: {len(checks) - len(missing)} of {len(checks)} checks passed')
        print(''.join(f'    missing: {check}\n' for check in missing), end='')
        report('server log', server.text())
    finally:
        server.stop()
    print('FAIL' if missing else 'PASS')
    return not missing


def recast(options):
    """What only a client shows of 1.3.3, on both loaders: the tier change, a crossbow's release and a walk through a fluid."""
    folder, passed = OUT / 'recast', True
    bow = saved_item('m3_5_tool_crossbow_loaded')
    for loader, jar in (('fabric', options.fabric_jar), ('neoforge', options.neoforge_jar)):
        if options.step and options.step != loader:
            continue
        shutil.rmtree(folder / f'server-{loader}', ignore_errors=True)
        shutil.rmtree(folder / f'client-{loader}', ignore_errors=True)
        mods = [jar] + ([fabric_api()] if loader == 'fabric' else [])
        server = Server(folder / f'server-{loader}', loader, mods, {'level-type': 'minecraft\\:flat', 'generate-structures': 'false',
                                                                    'difficulty': 'peaceful'}).start()
        try:
            for line in ('gamerule doDaylightCycle false', 'time set noon', 'forceload add -16 -16 47 31',
                         'fill 0 -60 0 10 -54 10 forgeweave:seared_bricks', 'fill 1 -59 1 9 -54 9 air', 'setblock 2 -59 0 forgeweave:seared_tank',
                         'fill 7 -58 0 9 -57 0 forgeweave:seared_glass', 'setblock 5 -59 0 forgeweave:standard_core[facing=north]',
                         'fill 29 -61 -1 35 -58 15 minecraft:stone', 'fill 30 -60 0 34 -58 14 air',
                         f'setblock 5 -60 -11 minecraft:chest{{Items:[{{Slot:0b,{bow}}}]}}'):
                said = server.command(line, 0.1)
                if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|Could not', said):
                    raise SystemExit(f'{line[:160]}\n{said[-300:]}')
            player = Client('Host', folder / f'client-{loader}', loader, [*mods, driver(loader, jar)], 'recast', folder)
            try:
                passed &= player.wait(600)
            finally:
                player.close()
            report(f'{loader} client log', (player.folder / 'console.out').read_text(errors='replace'))
            report(f'{loader} server log', server.text())
        finally:
            server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def deaths(options):
    """A player dies far from the spawn point and comes back: Fabric without Forgeweave, Fabric with it, NeoForge with it."""
    folder, passed = OUT / 'deaths', True
    shutil.rmtree(folder, ignore_errors=True)
    for label, loader, jar, mods in (('fabric without Forgeweave', 'fabric', options.fabric_jar, [fabric_api()]),
                                     ('fabric', 'fabric', options.fabric_jar, [fabric_api(), options.fabric_jar]),
                                     ('neoforge', 'neoforge', options.neoforge_jar, [options.neoforge_jar])):
        if options.step and options.step != label:
            continue
        print(f'== {label}', flush=True)
        name = label.replace(' ', '-')
        server = Server(folder / f'server-{name}', loader, mods, {'level-type': 'minecraft\\:flat', 'generate-structures': 'false',
                                                                 'gamemode': 'survival', 'difficulty': 'peaceful'}).start()
        try:
            player = Client('Host', folder / f'client-{name}', loader, [*mods, driver(loader, jar)], 'deaths', folder)
            try:
                passed &= player.wait(900)
            finally:
                player.close()
            report('server log', server.text())
        finally:
            server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def looks(options):
    """The same few items in the inventory under each loader, one with its tooltip, for a look side by side."""
    folder = OUT / 'looks'
    shutil.rmtree(folder, ignore_errors=True)
    boots = saved_item('m4_3_armor_boots')
    for loader, jar in (('fabric', options.fabric_jar), ('neoforge', options.neoforge_jar)):
        mods = [jar] + ([fabric_api()] if loader == 'fabric' else [])
        server = Server(folder / f'server-{loader}', loader, mods, {'level-type': 'minecraft\\:flat', 'gamemode': 'creative'}).start()
        try:
            server.command(f'setblock 0 -60 0 minecraft:chest{{Items:[{{Slot:0b,{boots}}}]}}')
            player = Client('Host', folder / f'client-{loader}', loader, [*mods, driver(loader, jar)], 'looks', folder)
            try:
                if not player.wait(600):
                    return False
            finally:
                player.close()
        finally:
            server.stop()
    return True


BRICKS = [
    ['seared_bricks'] * 5,
    ['seared_small_bricks', 'seared_square_bricks', 'seared_tile', 'seared_paver', 'seared_stone'],
    ['seared_cobblestone', 'seared_cracked_bricks', 'seared_fancy_bricks', 'seared_long_bricks', 'seared_pillar'],
    ['seared_tank', 'seared_window', 'seared_gauge', 'energized_tank', 'seared_glass'],
    ['seared_drain[facing=south]', 'seared_duct[facing=south]', 'seared_chute', 'seared_caster[facing=south]', 'alloy_caster[facing=south]'],
    ['caster_hub[facing=south]', 'faucet[facing=north]', 'seared_channel', 'seared_stairs_bricks[facing=north]', 'seared_slab_bricks'],
    ['seared_stairs_tile[facing=south]', 'seared_slab_paver', 'seared_herringbone', 'seared_bricks', 'seared_bricks'],
]
UNKEPT = ('energized_tank', 'seared_caster', 'alloy_caster', 'caster_hub', 'faucet', 'seared_channel')


def bricks(options):
    """The moving mortar in the four tiers under each loader given. --mods, --config and --shaders go to the first loader. The pictures are to lay side by side."""
    folder = OUT / 'bricks'
    shutil.rmtree(folder, ignore_errors=True)
    lines = ['gamerule doDaylightCycle false', 'gamerule doWeatherCycle false', 'gamerule sendCommandFeedback false', 'time set 6000', 'weather clear',
             'forceload add -16 -16 31 15', 'fill -10 -61 -10 30 -61 20 smooth_stone']
    for tier, look in enumerate(('standard', 'kept_nether', 'kept_end', 'kept_deep')):
        for y, row in enumerate(BRICKS):
            for x, block in enumerate(row):
                name, _, more = block.partition('[')
                # Not every block can keep a look for good, and these stand in no smeltery that would take it away.
                tier_now = look.removeprefix('kept_') if name in UNKEPT else look
                state = ','.join(part for part in (f'tier={tier_now}', more.rstrip(']')) if part)
                lines.append(f'setblock {tier * 5 + x} {y - 60} 0 forgeweave:{name}[{state}]')
        core = ('standard', 'nether', 'end', 'deep')[tier]
        lines.append(f'setblock {tier * 5} -53 0 forgeweave:{core}_core[facing=south]')
    passed = True
    for loader, jar in (('fabric', options.fabric_jar), ('neoforge', options.neoforge_jar)):
        if jar is None:
            continue
        first = loader == 'fabric' or not options.fabric_jar
        base = [jar] + ([fabric_api()] if loader == 'fabric' else [])
        mods = base + (options.mods if first else [])
        server = Server(folder / f'server-{loader}', loader, base,
                        {'level-type': 'minecraft\\:flat', 'generate-structures': 'false', 'difficulty': 'peaceful'}).start()
        try:
            for line in lines:
                said = server.command(line, 0.05)
                if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|does not', said):
                    print(f'{line[:160]}\n{said[-300:]}')
            client = folder / f'client-{loader}'
            if options.config and first:
                shutil.copytree(options.config, client / 'config')
            if options.shaders and first:
                (client / 'shaderpacks').mkdir(parents=True)
                shutil.copy(options.shaders, client / 'shaderpacks')
                (client / 'config').mkdir(exist_ok=True)
                (client / 'config/iris.properties').write_text(f'enableShaders=true\nshaderPack={options.shaders.name}\n')
            player = Client('Host', client, loader, [*mods, driver(loader, jar)], 'bricks', folder, options={'renderDistance': '6'}.items(),
                            properties={'play.still': str(bool(options.config and first)).lower()}.items())
            try:
                passed &= player.wait(900)
            finally:
                player.close()
            report(f'{loader} client', (client / 'console.out').read_text(errors='replace'))
        finally:
            server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def shaders(options):
    """What we draw ourselves with --mods (Sodium and Iris) and --shaders, a pack's zip, once without the pack and once with it."""
    folder = OUT / 'shaders'
    shutil.rmtree(folder, ignore_errors=True)
    mods = [fabric_api(), options.fabric_jar, *options.mods]
    server = Server(folder / 'server', 'fabric', [mod for mod in mods if runs_on(mod, 'server')],
                    {'level-type': 'minecraft\\:flat', 'generate-structures': 'false', 'gamemode': 'survival'}).start()
    passed = True
    try:
        chest = ','.join(f'{{Slot:{slot}b,{saved_item(name)}}}' for slot, name in enumerate(
            ('m4_3_armor_boots', 'm4_3_armor_chestplate', 'm3_5_tool_broadsword_smite_necrotic')))
        for line in [*scene(), f'setblock -2 -60 -8 minecraft:chest{{Items:[{chest}]}}', 'difficulty peaceful', 'time set 1000']:
            said = server.command(line, 0.05)
            if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|Could not', said):
                print(f'{line[:160]}\n{said[-300:]}')
        ore(server)
        bot = driver('fabric', options.fabric_jar)
        for kind in ('plain', 'pack'):
            client = folder / f'client-{kind}'
            (client / 'shaderpacks').mkdir(parents=True)
            shutil.copy(options.shaders, client / 'shaderpacks')
            (client / 'config').mkdir()
            (client / 'config/iris.properties').write_text(f"enableShaders={str(kind == 'pack').lower()}\nshaderPack={options.shaders.name}\n")
            player = Client('Host', client, 'fabric', [*mods, bot], 'shaders', folder, properties={'play.kind': kind}.items())
            try:
                passed &= player.wait(900)
            finally:
                player.close()
            text = (client / 'console.out').read_text(errors='replace')
            print('\n'.join(line for line in text.splitlines() if 'haderpack' in line or 'shader pack' in line.lower())[:1500])
            report(f'{kind} log', text)
    finally:
        server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def saved_item(fixture):
    """An item of the save fixtures, as the fields of an inventory slot."""
    sys.path.insert(0, str(HERE.parent))
    from fixtures_to_cmds import compact, value_after
    return compact(value_after((REPO / f'src/test/resources/fixtures/save_compat/{fixture}.snbt').read_text(), 'nbt'))[1:-1]


def pages(options):
    """What the mods of --mods show of ours: EMI's recipe pages, WTHIT's overlay and Mod Menu's way to the config screen."""
    return modpack(options, 'pages', [
        'setblock 25 -58 20 forgeweave:seared_tank', 'data merge block 25 -58 20 {tank:{Fluid:{amount:4000,id:"forgeweave:molten_iron"}}}',
        'setblock 25 -58 21 forgeweave:faucet[facing=north]', 'setblock 25 -59 21 forgeweave:casting_basin', 'setblock 25 -60 21 stone',
        'setblock 28 -59 20 forgeweave:drying_rack', 'setblock 31 -60 20 forgeweave:cobalt_ore',
        'summon item 20 -56.5 1 {Item:{id:"minecraft:raw_iron",count:8}}'])


def modpack(options, script='modpack', more=()):
    """Forgeweave among the mods of --pack, on a flat world with the gear and blocks the script wants."""
    folder = OUT / script
    shutil.rmtree(folder, ignore_errors=True)
    mods = [fabric_api(), options.fabric_jar, *options.mods]
    server = Server(folder / 'server', 'fabric', [mod for mod in mods if runs_on(mod, 'server')],
                    {'level-type': 'minecraft\\:flat', 'generate-structures': 'false', 'difficulty': 'peaceful'}, memory='3G')
    if options.config:
        shutil.copytree(options.config, folder / 'server/config')
    server.start()
    passed = False
    try:
        bound = saved_item('m7_tool_level').replace('"forgeweave:modifiers":[', '"forgeweave:modifiers":[{id:"forgeweave:soulbound",level:1},', 1)
        # The fixture has no mining rules, which every tool a station builds has. These are the ones of an iron head.
        bound = bound.replace('"forgeweave:modifiers":[', '"minecraft:tool":{rules:[{blocks:"#minecraft:incorrect_for_iron_tool",correct_for_drops:0b},'
                              '{blocks:"#minecraft:mineable/pickaxe",correct_for_drops:1b,speed:6.0f}]},"forgeweave:modifiers":[', 1)
        gear = [bound, saved_item('m4_3_armor_boots'), saved_item('m4_3_armor_chestplate'), saved_item('m3_5_tool_broadsword_smite_necrotic'),
                saved_item('m3_5_tool_longbow'), saved_item('m735_heavy_helmet')]
        lines = ['gamerule doMobSpawning false', 'gamerule doDaylightCycle false', 'forceload add -32 -32 48 48',
                 'setblock 0 -60 0 minecraft:chest{Items:[' + ','.join(f'{{Slot:{slot}b,{text}}}' for slot, text in enumerate(gear)) + ']}',
                 'fill 18 -60 -1 22 -57 3 forgeweave:seared_bricks', 'setblock 20 -59 1 air', 'fill 19 -59 0 21 -57 2 air',
                 'fill 18 -59 3 22 -57 3 forgeweave:seared_bricks', 'setblock 20 -59 3 forgeweave:standard_core[facing=south]',
                 'setblock 19 -59 3 forgeweave:seared_tank', 'data merge block 19 -59 3 {tank:{Fluid:{amount:4000,id:"minecraft:lava"}}}',
                 'fill 21 -58 3 21 -58 3 forgeweave:seared_glass', 'fill -11 -60 19 -9 -58 19 minecraft:iron_ore', 'setblock -10 -60 20 minecraft:iron_ore']
        lines += [f'setblock {10 + 2 * i} -60 20 forgeweave:{block}' for i, block in enumerate(
            ('stencil_table', 'part_builder', 'tool_station', 'tool_forge', 'crafting_station', 'modifier_worktable'))]
        for line in [*lines, *more]:
            said = server.command(line, 0.1)
            if re.search(r'Unknown|Incorrect|Invalid|Expected|Unable|Could not', said):
                print(f'{line[:160]}\n{said[-300:]}')
        player = Client('Host', folder / 'client', 'fabric', [*mods, driver('fabric', options.fabric_jar)], script, folder, memory='3G',
                        properties={'play.mods': ' '.join(Path(mod).name for mod in options.mods), 'play.from': options.step}.items())
        try:
            passed = player.wait(1800)
        finally:
            player.close()
        report('server log', server.text())
        report('client log', (player.folder / 'console.out').read_text(errors='replace'))
    finally:
        server.stop()
    print('PASS' if passed else 'FAIL')
    return passed


def runs_on(mod, side):
    """Whether a Fabric jar wants to be on that side."""
    import zipfile
    with zipfile.ZipFile(mod) as archive:
        return json.loads(archive.read('fabric.mod.json'), strict=False).get('environment', '*') in ('*', side)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('scenario', choices=['survival', 'speed', 'computer', 'looks', 'recast', 'deaths', 'shaders', 'modpack', 'pages', 'bricks', 'rig', 'news', 'reads', 'upgrade'])
    parser.add_argument('--fabric-jar', type=lambda text: Path(text).resolve())
    parser.add_argument('--old-jar', type=lambda text: Path(text).resolve(), help='for upgrade, the published jar the world comes from')
    parser.add_argument('--neoforge-jar', type=lambda text: Path(text).resolve())
    parser.add_argument('--mods', nargs='*', default=[], type=lambda text: Path(text).resolve())
    parser.add_argument('--guest', action='store_true', help='a second player at the same time')
    parser.add_argument('--minutes', type=int, default=0, help='how long the second player goes on at least')
    parser.add_argument('--runs', type=int, default=3, help='how often speed measures each loader')
    parser.add_argument('--seed', default='forgeweave')
    parser.add_argument('--step', default='', help='with --keep, the step to go on from')
    parser.add_argument('--keep', action='store_true', help="go on in the last run's world")
    parser.add_argument('--lang', default='en_us', help="for news, the client's language")
    parser.add_argument('--pack', type=Path, help='a pack file of scripts/compat/packs, for mods to add')
    parser.add_argument('--config', type=Path, help="for bricks, a folder with settings of --mods that switch animations off")
    parser.add_argument('--shaders', type=lambda text: Path(text).resolve(), help="for shaders, a shader pack's zip")
    options = parser.parse_args()
    if options.pack:
        jars = OUT / 'pack' / options.pack.stem
        shutil.rmtree(jars, ignore_errors=True)
        jars.mkdir(parents=True)
        subprocess.run([sys.executable, '-I', HERE.parent / 'pack.py', 'mods', options.pack, jars], check=True)
        options.mods += sorted(jars.glob('*.jar'))
    sys.exit(0 if globals()[options.scenario](options) else 1)


if __name__ == '__main__':
    main()
