// Takes the item pictures of the wiki from the running game, for `pnpm pictures`. It needs Java and a
// screen-less display (sway or Xvfb), so it runs on a developer's machine and the result is committed.
//
// 1. extract.mjs writes down which items and tags the pages show.
// 2. The mod's screenshot harness draws each one the way an inventory slot does, at 512 pixels.
// 3. Every picture is averaged down to 128 pixels into public/items, and src/data/pictures.json keeps
//    the source of each one and which items stand for a tag.
import { spawnSync } from 'node:child_process';
import { mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import sharp from 'sharp';

const wiki = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const repo = path.resolve(wiki, '..');
const list = path.join(wiki, '.cache/pictures-wanted.txt');
const shots = path.join(repo, 'build/screenshots');
const run = (command, ...args) => {
	const done = spawnSync(command, args, { cwd: repo, stdio: 'inherit' });
	if (done.status !== 0) process.exit(done.status ?? 1);
};

if (!process.argv.includes('--no-game')) {
	run(process.execPath, path.join(wiki, 'scripts/extract.mjs'));
	run('scripts/screenshots-headless.sh', `-PharnessWikiPictures=${list}`, ...process.argv.slice(2)); // extra arguments go to Gradle
}

const FROM = 512;
const TO = 128;
/** Averages blocks of pixels, so a flat sprite keeps its hard edges and a block gets smooth ones. */
async function shrink(file) {
	const { data } = await sharp(file).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
	const step = FROM / TO;
	const out = Buffer.alloc(TO * TO * 4);
	for (let y = 0; y < TO; y++)
		for (let x = 0; x < TO; x++) {
			const sum = [0, 0, 0, 0];
			for (let j = 0; j < step; j++)
				for (let i = 0; i < step; i++) {
					const s = ((y * step + j) * FROM + x * step + i) * 4;
					for (let k = 0; k < 3; k++) sum[k] += data[s + k] * data[s + 3];
					sum[3] += data[s + 3];
				}
			const d = (y * TO + x) * 4;
			for (let k = 0; k < 3; k++) out[d + k] = sum[3] ? sum[k] / sum[3] : 0;
			out[d + 3] = sum[3] / step ** 2;
		}
	return sharp(out, { raw: { width: TO, height: TO, channels: 4 } }).png({ compressionLevel: 9, palette: true, colours: 256, dither: 0 }).toBuffer();
}

const tags = Object.fromEntries(readFileSync(path.join(shots, 'wiki/tags.txt'), 'utf8').trim().split('\n').map((line) => line.slice(1).split(' ').filter(Boolean)).filter((w) => w.length > 1).map(([tag, ...items]) => [tag, items]));
const wanted = readFileSync(list, 'utf8').split('\n').filter((l) => l && !l.startsWith('#'));
const items = [...new Set([...wanted, ...Object.values(tags).flat()])].sort();
const out = path.join(wiki, 'public/items');
rmSync(out, { recursive: true, force: true });
mkdirSync(out, { recursive: true });
const have = new Set(readdirSync(path.join(shots, 'wiki')));
const sources = {};
for (const id of items) {
	const name = `${id.replace(':', '_')}.png`;
	if (!have.has(name)) throw new Error(`the game drew no ${id}`);
	writeFileSync(path.join(out, name), await shrink(path.join(shots, 'wiki', name)));
	sources[name] = id;
}
const gradle = readFileSync(path.join(repo, 'gradle.properties'), 'utf8');
writeFileSync(path.join(wiki, 'src/data/pictures.json'), `${JSON.stringify({
	source: `Screenshots of Minecraft ${/^minecraft_version=(.+)$/m.exec(gradle)[1]} with Forgeweave, taken by scripts/pictures.mjs through WikiPictureHarnessCaptures. Minecraft and its items belong to Mojang Studios and Microsoft.`,
	tags, items: sources,
}, null, 1)}\n`);
console.log(`${items.length} pictures, ${Object.keys(tags).length} tags`);
