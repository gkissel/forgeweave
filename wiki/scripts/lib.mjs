// Helpers for extract.mjs: git access, Java constant parsing, lang formatting.
import { execFileSync, spawnSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, readdirSync, rmSync } from 'node:fs';
import path from 'node:path';

export const problems = [];
export function problem(message) {
	problems.push(message);
}
export function need(value, message) {
	if (value === undefined || value === null || value === '') throw new Error(message);
	return value;
}

export function git(repo, ...args) {
	return execFileSync('git', ['-C', repo, ...args], { encoding: 'utf8', maxBuffer: 1 << 28 }).trim();
}

/** The newest release tag of every Minecraft version, from the tag names alone. */
export function releaseTags(repo, loader = '') {
	return newestTags(git(repo, 'tag', '--list', 'mc*').split('\n'), loader);
}
export function newestTags(tags, loader = '') {
	const pattern = loader
		? new RegExp(`^mc([\\d.]+)-${loader}-v(\\d+)\\.(\\d+)\\.(\\d+)(?:-beta\\.(\\d+))?$`)
		: /^mc([\d.]+)-v(\d+)\.(\d+)\.(\d+)$/;
	const newest = new Map();
	for (const tag of tags) {
		const match = pattern.exec(tag);
		if (!match) continue;
		const key = match.slice(2).map((n) => Number(n ?? 9999));
		const best = newest.get(match[1]);
		if (!best || compare(key, best.key) > 0) {
			newest.set(match[1], { mc: match[1], tag, version: tag.slice(tag.lastIndexOf('-v') + 2), key });
		}
	}
	return [...newest.values()].sort((a, b) => compare(a.mc.split('.').map(Number), b.mc.split('.').map(Number)));
}
function compare(a, b) {
	for (let i = 0; i < Math.max(a.length, b.length); i++) {
		const d = (a[i] ?? 0) - (b[i] ?? 0);
		if (d) return d;
	}
	return 0;
}

/** Unpacks the given paths of a tag once per commit; later builds reuse the folder. */
export function checkout(repo, tag, paths, cacheDir) {
	const commit = git(repo, 'rev-parse', '--short=12', `${tag}^{commit}`);
	const dir = path.join(cacheDir, `${tag}-${commit}`);
	if (existsSync(path.join(dir, '.done'))) return { dir, commit };
	rmSync(dir, { recursive: true, force: true });
	mkdirSync(dir, { recursive: true });
	const archive = spawnSync('git', ['-C', repo, 'archive', '--format=tar', tag, ...paths], { maxBuffer: 1 << 30 });
	if (archive.status !== 0) throw new Error(`git archive ${tag}: ${archive.stderr}`);
	const tar = spawnSync('tar', ['-x', '-C', dir], { input: archive.stdout });
	if (tar.status !== 0) throw new Error(`tar ${tag}: ${tar.stderr}`);
	mkdirSync(path.join(dir, '.done'));
	return { dir, commit };
}

export const json = (file) => JSON.parse(readFileSync(file, 'utf8'));
export function jsonDir(dir) {
	const out = {};
	if (!existsSync(dir)) throw new Error(`missing data folder ${dir}`);
	for (const name of readdirSync(dir).sort()) {
		if (name.endsWith('.json')) out[name.slice(0, -5)] = json(path.join(dir, name));
	}
	return out;
}

/** Java source with comments removed and strings left alone. */
export function java(file) {
	const source = readFileSync(file, 'utf8');
	return source.replace(/"(?:\\.|[^"\\])*"|\/\*[\s\S]*?\*\/|\/\/[^\n]*/g, (m) => (m[0] === '"' ? m : ' '));
}
/** `static final int X = 3 * Y;` style constants of a source, as numbers. */
export function constants(source, seed = {}) {
	const out = { ...seed };
	const pattern = /static final (?:int|float|double|long)\s+(\w+)\s*=\s*([^;]+);/g;
	for (const [, name, expression] of source.matchAll(pattern)) {
		const value = number(expression, out);
		if (value !== undefined) out[name] = value;
	}
	return out;
}
export function number(expression, scope = {}) {
	const text = expression
		.trim()
		.replace(/\b[A-Z]\w*\.(?=[A-Z_]+\b)/g, '')
		.replace(/(?<=\d)_(?=\d)/g, '')
		.replace(/(\d(?:\.\d+)?)[fFdDL]\b/g, '$1')
		.replace(/\b[A-Z][A-Z0-9_]*\b/g, (name) => (name in scope ? `(${scope[name]})` : name));
	if (!/^[\d\s.+\-*/()]+$/.test(text)) return undefined;
	return Function(`return (${text})`)();
}
export function strings(source) {
	return [...source.matchAll(/"((?:\\.|[^"\\])*)"/g)].map((m) => JSON.parse(`"${m[1]}"`));
}
/** The argument list that starts at `open`, split at top-level commas. */
export function args(source, open) {
	const out = [];
	let depth = 0;
	let start = open + 1;
	for (let i = open; i < source.length; i++) {
		const c = source[i];
		if (c === '"') {
			while (source[++i] !== '"') if (source[i] === '\\') i++;
			continue;
		}
		if ('([{'.includes(c)) depth++;
		else if (')]}'.includes(c)) {
			if (--depth === 0) {
				if (source.slice(start, i).trim()) out.push(source.slice(start, i).trim());
				return { list: out, end: i };
			}
		} else if (c === ',' && depth === 1) {
			out.push(source.slice(start, i).trim());
			start = i + 1;
		}
	}
	throw new Error('unbalanced Java source');
}

/** Minecraft's `%s` and `%1$s` formatting, without the section-sign colour codes. */
export function format(template, values = []) {
	let next = 0;
	const text = template.replace(/%(?:(\d+)\$)?s|%%/g, (m, index) => {
		if (m === '%%') return '%';
		const value = values[index ? index - 1 : next++];
		if (value === undefined) throw new Error(`no value for ${m} in "${template}"`);
		return value;
	});
	return text.replace(/§./g, '');
}
export const round = (n, digits = 2) => Number(Number(n).toFixed(digits));
export const local = (id) => id.replace(/^[a-z0-9_.-]+:/, '');
export const title = (id) =>
	id
		.split('_')
		.map((w) => (/^(of|the|and|on|a)$/.test(w) ? w : w[0].toUpperCase() + w.slice(1)))
		.join(' ');
export const ROMAN = ['', '', 'II', 'III', 'IV', 'V'];
