// Everything the pages show comes from here: the files scripts/extract.mjs writes before each build.
import meta from '../data/generated/meta.json';
import materials from '../data/generated/materials.json';
import traits from '../data/generated/traits.json';
import modifiers from '../data/generated/modifiers.json';
import tools from '../data/generated/tools.json';
import parts from '../data/generated/parts.json';
import armor from '../data/generated/armor.json';
import smeltery from '../data/generated/smeltery.json';
import config from '../data/generated/config.json';
import levels from '../data/generated/levels.json';
import recipes from '../data/generated/recipes.json';
import home from '../data/generated/home.json';
import book from '../data/generated/book.json';

export { meta, materials, traits, modifiers, tools, parts, armor, smeltery, config, levels, recipes, home, book };
export type Material = Omit<(typeof materials)[number], 'differs'> & { differs: { mc: string; rows: { what: string; here: string; there: string }[] }[] };

const base = import.meta.env.BASE_URL.replace(/\/$/, '');
/** Puts the site's base in front of a path such as "/materials/". */
export const url = (path: string) => base + path;

export const materialById = new Map(materials.map((m) => [m.id, m]));
export const stageById = new Map(meta.stages.map((s) => [s.id, s]));
export const allVersions = meta.versions.map((v) => v.mc);
export const everywhere = (versions: string[]) => versions.length === allVersions.length;

/** 144 units are one ingot, 1000 are one bucket. */
export const ingots = (amount: number) => {
	const n = Math.round((amount / 144) * 100) / 100;
	return `${n} ${n === 1 ? 'ingot' : 'ingots'}`;
};
export const buckets = (amount: number) => {
	const n = amount / 1000;
	return `${n} ${n === 1 ? 'bucket' : 'buckets'}`;
};
export const list = (items: string[], word = 'and') =>
	items.length < 2 ? (items[0] ?? '') : `${items.slice(0, -1).join(', ')} ${word} ${items.at(-1)}`;

/** A guide book text as blocks, without the lines that only make sense inside the book. */
export function bookBlocks(key: string, skip = 0, take = Infinity) {
	const entry = (book as Record<string, { title: string; text: string }>)[key];
	if (!entry) throw new Error(`the guide book has no text ${key}`);
	const bookish = /next page|pages? (that follow|after)|pages on|has that page|page (covers|says)|page draws|What next:|From here the book|Come back to|Read a shape's page/i;
	const paragraphs = entry.text
		.replace(/\bLeveling chapter/g, 'Levels page')
		.replace(/\b([A-Z]\w+) chapter/g, '$1 page')
		.split(/\n\n+/)
		.filter((p) => !p.startsWith('What next:'))
		.map((p) => p.split(/(?<=[.!?])\s+(?=[A-Z0-9])/).filter((s) => !bookish.test(s)).join(' '))
		.filter(Boolean)
		.slice(skip, skip + take);
	const blocks: { type: 'p' | 'ol'; items: string[] }[] = [];
	for (const p of paragraphs) {
		const step = /^(?:One|Two|Three|Four|Five|Six)\. (.+)$/s.exec(p);
		const last = blocks.at(-1);
		if (step && last?.type === 'ol') last.items.push(step[1]!);
		else blocks.push(step ? { type: 'ol', items: [step[1]!] } : { type: 'p', items: [p] });
	}
	return blocks;
}
