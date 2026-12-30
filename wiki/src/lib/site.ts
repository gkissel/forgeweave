// Everything the pages show comes through site(Astro): the files scripts/extract.mjs writes for each
// language, the site's own phrases, and links that stay in the reader's language.
import languages from '../i18n/languages.json';
import pt from '../i18n/pt-br.json';
import zh from '../i18n/zh-cn.json';
import type armorT from '../data/generated/en/armor.json';
import type bookT from '../data/generated/en/book.json';
import type configT from '../data/generated/en/config.json';
import type homeT from '../data/generated/en/home.json';
import type levelsT from '../data/generated/en/levels.json';
import type materialsT from '../data/generated/en/materials.json';
import type metaT from '../data/generated/en/meta.json';
import type modifiersT from '../data/generated/en/modifiers.json';
import type partsT from '../data/generated/en/parts.json';
import type recipesT from '../data/generated/en/recipes.json';
import type smelteryT from '../data/generated/en/smeltery.json';
import type toolsT from '../data/generated/en/tools.json';
import type traitsT from '../data/generated/en/traits.json';

export type Material = Omit<(typeof materialsT)[number], 'differs'> & { differs: { mc: string; rows: { what: string; here: string; there: string }[] }[] };
export type Modifier = (typeof modifiersT)[number];
export type Tool = (typeof toolsT)[number];
export type Trait = (typeof traitsT)[number];
interface Data {
	armor: typeof armorT; book: typeof bookT; config: typeof configT; home: typeof homeT; levels: typeof levelsT; materials: Material[]; meta: typeof metaT;
	modifiers: Modifier[]; parts: typeof partsT; recipes: typeof recipesT; smeltery: typeof smelteryT; tools: Tool[]; traits: Trait[];
}

const files = import.meta.glob('../data/generated/*/*.json', { eager: true, import: 'default' });
const generated: Record<string, Data> = {};
for (const [file, value] of Object.entries(files)) {
	const [locale, name] = file.split('/').slice(-2) as [string, string];
	((generated[locale] ??= {} as Data) as unknown as Record<string, unknown>)[name.replace('.json', '')] = value;
}
const dictionaries: Record<string, Record<string, string>> = { en: {}, 'pt-br': pt, 'zh-cn': zh };
const base = import.meta.env.BASE_URL.replace(/\/$/, '');

type Values = Record<string, string | number>;
/** The address of a picture or another file, the same in every language. */
export const asset = (path: string) => base + path;
export const ROMAN = ['', 'I', 'II', 'III', 'IV', 'V'];

/** One path per language, for the [...locale] pages. English has no prefix. */
export function localePaths<T>(entries: (data: Data) => { params: Record<string, string>; props: T }[] = () => [{ params: {}, props: {} as T }]) {
	return languages.flatMap((l) => entries(generated[l.locale]!).map((e) => ({ params: { locale: l.path || undefined, ...e.params }, props: e.props })));
}

export function site(astro: { url: URL }) {
	const first = astro.url.pathname.slice(base.length + 1).split('/')[0];
	const language = languages.find((l) => l.path && l.path === first) ?? languages[0]!;
	return forLocale(language.locale);
}

const cache = new Map<string, ReturnType<typeof build>>();
export function forLocale(locale: string) {
	if (!cache.has(locale)) cache.set(locale, build(locale));
	return cache.get(locale)!;
}

function build(locale: string) {
	const language = languages.find((l) => l.locale === locale)!;
	const data = generated[locale]!;
	const english = locale === 'en';
	const prefix = language.path ? `/${language.path}` : '';
	const url = (path: string) => base + prefix + path;

	/** A phrase of the site by its English text. "{n} ingot|{n} ingots" picks a form by n. */
	const t = (phrase: string, values: Values = {}) => {
		if (!english && !(phrase in dictionaries[locale]!)) (((globalThis as Record<string, unknown>).untranslated ??= new Set()) as Set<string>).add(`${locale}: ${phrase}`);
		const forms = (dictionaries[locale]![phrase] ?? phrase).split('|');
		const form = forms.length > 1 && values.n !== 1 ? forms[1]! : forms[0]!;
		return form.replace(/\{(\w+)\}/g, (_, key) => String(values[key] ?? `{${key}}`));
	};
	/** The same with links written as [text](/path/), as HTML. */
	const md = (phrase: string, values: Values = {}) =>
		t(phrase, values)
			.replace(/\[([^\]]+)\]\(([^)]+)\)/g, (_, text, to) => `<a href="${to.startsWith('/') ? url(to) : to}">${text}</a>`)
			.replace(/`([^`]+)`/g, '<code>$1</code>');
	const number = (n: number) => n.toLocaleString(language.lang);
	const list = (items: string[], word: 'and' | 'or' = 'and') => {
		if (items.length < 2) return items[0] ?? '';
		return items.slice(0, -1).join(t(', ')) + (word === 'and' ? t(' and ') : t(' or ')) + items.at(-1);
	};
	const materialById = new Map(data.materials.map((m) => [m.id, m]));
	const allVersions = data.meta.versions.map((v) => v.mc);

	return {
		...data, language, english, t, md, url, asset, number, list, materialById, allVersions,
		stageById: new Map(data.meta.stages.map((s) => [s.id, s])),
		everywhere: (versions: string[]) => versions.length === allVersions.length,
		/** 144 units are one ingot, 1000 are one bucket. */
		ingots: (amount: number) => t('{n} ingot|{n} ingots', { n: Math.round((amount / 144) * 100) / 100 }),
		buckets: (amount: number) => t('{n} bucket|{n} buckets', { n: amount / 1000 }),
		/** A molten metal without the word "Molten". */
		metal: (part: { name: string; material?: string | null }) => (part.material ? materialById.get(part.material)!.name : part.name.replace(/^Molten /, '')),
		/** "50 × Redstone Dust, or 6 × Block of Redstone" for one level. */
		cost: (recipe: Modifier['recipes'][number]) => {
			const counts = new Map<string, number>();
			for (const o of recipe.options) counts.set(o.name, (recipe.all ? (counts.get(o.name) ?? 0) : 0) + o.count);
			return [...counts].map(([name, count]) => `${count} × ${name}`).join(recipe.all ? t(' and ') : t(', or '));
		},
		bookBlocks: (key: string, skip?: number, take?: number) => bookBlocks(data.book, key, skip, take),
		/** True when the guide book texts of a page are still in English. */
		bookFallback: (keys: string[]) => keys.some((key) => entry(data.book, key).fallback),
	};
}

type Book = Record<string, { text: string; english: string; fallback: boolean }>;
function entry(book: unknown, key: string) {
	const found = (book as Book)[key];
	if (!found) throw new Error(`the guide book has no text ${key}`);
	return found;
}
// Sentences that only make sense inside the book, such as "Read the next page".
const BOOKISH = /next page|pages? (that follow|after)|pages on|has that page|page (covers|says)|page draws|What next:|From here the book|Come back to|Read a shape's page/i;
const BOOKISH_LOCAL = /próxima página|página seguinte|páginas seguintes|E agora:|A seguir:|下一页|接下来：|后面的页面|后面几页/i;
const STEP = /^(?:One|Two|Three|Four|Five|Six)\. /;
const paragraphs = (text: string) => text.split(/\n\n+/);
const sentences = (text: string) => text.split(/(?<=[.!?])\s+(?=[\p{Lu}0-9])|(?<=[。！？])/u);

/** A guide book text as paragraphs and numbered steps, without the lines about the book itself. */
function bookBlocks(book: unknown, key: string, skip = 0, take = Infinity) {
	const found = entry(book, key);
	const chapters = (s: string) => s.replace(/\bLeveling chapter/g, 'Levels page').replace(/\b([A-Z]\w+) chapter/g, '$1 page');
	const source = paragraphs(chapters(found.english));
	const shown = paragraphs(chapters(found.text));
	const aligned = source.length === shown.length;
	const blocks: { type: 'p' | 'ol'; items: string[] }[] = [];
	let kept = 0;
	for (const [i, paragraph] of shown.entries()) {
		const original = aligned ? source[i]! : '';
		if (/^What next:/.test(original) || /^(What next:|E agora:|A seguir:|接下来：)/.test(paragraph)) continue;
		const wanted = sentences(original);
		const parts = sentences(paragraph);
		const same = wanted.length === parts.length;
		let text = parts.filter((s, n) => !(same && BOOKISH.test(wanted[n]!)) && !BOOKISH.test(s) && !BOOKISH_LOCAL.test(s)).join(/[。！？]/.test(paragraph) ? '' : ' ');
		if (!text) continue;
		if (kept++ < skip || kept > skip + take) continue;
		const step = STEP.test(original || paragraph);
		if (step) text = text.replace(/^[^.。]{1,14}[.。]\s*/, '');
		const last = blocks.at(-1);
		if (step && last?.type === 'ol') last.items.push(text);
		else blocks.push({ type: step ? 'ol' : 'p', items: [text] });
	}
	return blocks;
}
