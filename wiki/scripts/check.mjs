// Runs after the build: every internal link and picture must exist, and no page may carry text that
// was meant for the guide book or a dash the house style does not use.
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const dist = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../dist');
const base = (process.env.WIKI_BASE ?? '/forgeweave').replace(/\/$/, '');
const pages = readdirSync(dist, { recursive: true }).filter((f) => f.endsWith('.html'));
const problems = new Set();
const html = new Map(pages.map((p) => [p, readFileSync(path.join(dist, p), 'utf8')]));
const ids = new Map([...html].map(([p, text]) => [p, new Set([...text.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1]))]));

for (const [page, text] of html) {
	for (const [, raw] of text.matchAll(/\s(?:href|src)="([^"]+)"/g)) {
		const link = raw.replaceAll('&amp;', '&');
		if (/^(https?:|data:|mailto:)/.test(link)) continue;
		if (link.startsWith('#')) {
			if (link.length > 1 && !ids.get(page).has(decodeURIComponent(link.slice(1)))) problems.add(`${page}: no anchor ${link}`);
			continue;
		}
		if (!link.startsWith(`${base}/`)) {
			problems.add(`${page}: ${link} leaves the site's base`);
			continue;
		}
		const [target, anchor] = link.slice(base.length + 1).split('?')[0].split('#');
		const file = target === '' || target.endsWith('/') ? `${target}index.html` : target;
		if (!existsSync(path.join(dist, file))) problems.add(`${page}: ${link} does not exist`);
		else if (anchor && !ids.get(file)?.has(anchor)) problems.add(`${page}: ${link} has no such anchor`);
	}
	for (const [, url] of text.matchAll(/url\(([^)]+)\)/g)) {
		if (url.startsWith(`${base}/`) && !existsSync(path.join(dist, url.slice(base.length + 1)))) problems.add(`${page}: picture ${url} does not exist`);
	}
	const words = text.replace(/<(script|style)[\s\S]*?<\/\1>/g, ' ').replace(/<[^>]+>/g, ' ');
	const dash = page.startsWith('zh-cn/') ? [] : [/[^.]{0,40}[\u2014\u2013][^.]{0,40}/]; // Chinese writes with dashes
	for (const pattern of [...dash, /[^.]{0,40}\b(?:next page|undefined|NaN|\[object)[^.]{0,30}/, /(?:trait|item|block|material|modifier)\.forgeweave\.\w+/, /%s/]) {
		const hit = pattern.exec(words);
		if (hit) problems.add(`${page}: "${hit[0].replace(/\s+/g, ' ').trim()}"`);
	}
}
if (problems.size) {
	console.error(`${problems.size} problem(s) in the built site:`);
	for (const p of [...problems].slice(0, 60)) console.error(`  - ${p}`);
	process.exit(1);
}
console.log(`checked ${pages.length} pages: links, pictures and text are fine`);
