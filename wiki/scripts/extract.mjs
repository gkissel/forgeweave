// Reads the mod's data at its newest release tags and writes src/data/generated/<language>/*.json plus
// the pictures under public/icons. Anything missing or not understood stops the build.
//
// Without arguments it runs once for every language in src/i18n/languages.json. Names and descriptions
// come from the mod's own language files. A text the mod has no translation for stays in English, and
// the record it belongs to says so with `fallback`, which puts Starlight's notice on its page.
import { spawnSync } from 'node:child_process';
import { mkdirSync, readFileSync, rmSync, writeFileSync, existsSync, readdirSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
	args, checkout, constants, format, git, java, json, jsonDir, local, need, number, problem, problems,
	releaseTags, ROMAN, round, strings, title,
} from './lib.mjs';
import { blank, compose, Icons, paste, tint } from './icons.mjs';

const wiki = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const repo = path.resolve(wiki, process.env.WIKI_MOD_REPO ?? '..');
const languages = json(path.join(wiki, 'src/i18n/languages.json'));
if (!process.argv[2]) {
	rmSync(path.join(wiki, 'src/data/generated'), { recursive: true, force: true });
	for (const { locale } of languages) {
		const run = spawnSync(process.execPath, [fileURLToPath(import.meta.url), locale], { stdio: 'inherit' });
		if (run.status !== 0) process.exit(run.status ?? 1);
	}
	process.exit(0);
}
const language = need(languages.find((l) => l.locale === process.argv[2]), `languages.json has no ${process.argv[2]}`);
const english = language.locale === 'en';
const out = path.join(wiki, 'src/data/generated', language.locale);
const settings = json(path.join(wiki, 'src/data/settings.json'));
const names = json(path.join(wiki, 'src/data/names.json'));
const dictionary = english ? {} : json(path.join(wiki, `src/i18n/${language.locale}.json`));
const localNames = english ? {} : json(path.join(wiki, `src/data/names.${language.locale}.json`));
/** One of the site's own phrases in the current language, by its English text. */
const ui = (phrase, values = {}) => {
	if (!english && !(phrase in dictionary)) untranslatedPhrases.add(phrase);
	return (dictionary[phrase] ?? phrase).replace(/\{(\w+)\}/g, (_, key) => values[key]);
};
const untranslatedPhrases = new Set();

const MAIN = 'src/main/resources';
const GEN = 'src/generated/resources';
const JAVA = 'src/main/java/dev/gkissel/forgeweave';
const DATA = `${MAIN}/data/forgeweave/forgeweave`;

// ---------------------------------------------------------------- versions
const releases = releaseTags(repo);
if (releases.length === 0) throw new Error('no release tags found: run "pnpm tags"');
const fabric = releaseTags(repo, 'fabric');
const reference = need(releases.find((r) => r.mc === settings.reference), `no release tag for ${settings.reference}`);
const cache = path.join(wiki, '.cache');
for (const release of releases) {
	const paths = [`${DATA}`, `${GEN}/assets/forgeweave/lang`, JAVA, 'gradle.properties'];
	if (release === reference) paths.push(`${MAIN}/assets`, `${MAIN}/data/forgeweave`, GEN);
	const { dir, commit } = checkout(repo, release.tag, paths, cache);
	Object.assign(release, { dir, commit });
}
const at = (release, ...parts) => path.join(release.dir, ...parts);
const load = (kind) => new Map(releases.map((r) => [r.mc, jsonDir(at(r, DATA, kind))]));
const source = (file) => java(at(reference, JAVA, `${file}.java`));
const properties = (text) => Object.fromEntries([...text.matchAll(/^([a-z_]+)=(.*)$/gm)].map((m) => [m[1], m[2]]));

const versions = releases.map((r) => {
	const p = properties(readFileSync(at(r, 'gradle.properties'), 'utf8'));
	return {
		mc: r.mc, mod: r.version, tag: r.tag, commit: r.commit,
		neoforge: need(p.neo_version, `neo_version of ${r.tag}`),
		java: Number(need(/JavaLanguageVersion\.of\((\d+)\)/.exec(git(repo, 'show', `${r.tag}:build.gradle`)), `Java version in the build.gradle of ${r.tag}`)[1]),
	};
});
const fabricVersions = fabric.map((r) => {
	const p = properties(git(repo, 'show', `${r.tag}:gradle.properties`));
	return {
		mc: r.mc, mod: r.version, tag: r.tag,
		api: need(p.fabric_api_version, `fabric_api_version of ${r.tag}`),
		loader: need(p.fabric_loader_version, `fabric_loader_version of ${r.tag}`),
	};
});

// ---------------------------------------------------------------- text
const langs = new Map(releases.map((r) => [r.mc, json(at(r, GEN, 'assets/forgeweave/lang/en_us.json'))]));
const lang = Object.assign({}, ...[...langs.values()].reverse());
const translation = english ? {} : translations(`${MAIN}/assets/forgeweave/lang/${language.file}.json`);
/** The mod's language file at the release, plus lines translated since for a text that did not change. */
function translations(file) {
	const read = (name) => (existsSync(name) ? json(name) : {});
	const newer = read(path.join(repo, file));
	const newerEnglish = read(path.join(repo, GEN, 'assets/forgeweave/lang/en_us.json'));
	return { ...read(at(reference, file)), ...Object.fromEntries(Object.entries(newer).filter(([key]) => newerEnglish[key] === lang[key])) };
}
let untranslated = 0;
const has = (key) => key in lang;
const raw = (key) => {
	const source = need(lang[key], `lang key ${key} is missing`);
	if (!english && !(key in translation)) untranslated++;
	return translation[key] ?? source;
};
const text = (key, values) => {
	try {
		return format(raw(key), values);
	} catch (error) {
		if (english || !(key in translation)) throw error;
		console.warn(`note: ${language.file}.json, ${key}: ${error.message}`);
		untranslated++;
		return format(lang[key], values);
	}
};
const englishText = (key, values) => format(lang[key], values);
const label = (key) => text(key, ['', '', '', '']).replace(/[:：\s]*(x|%|s)?$/, '').trim();
/** Runs `build` and marks the record when one of its texts had to stay in English. */
async function marked(build) {
	const before = untranslated;
	const record = await build();
	return { ...record, fallback: untranslated > before };
}

/** Names an item, tag or fluid id. Our own come from the lang file, vanilla ones are title case. */
const plain = (thing) => (typeof thing === 'string' ? (thing.startsWith('#') ? { tag: thing.slice(1) } : { item: thing }) : thing);
function itemName(id) {
	const [namespace, name] = id.includes(':') ? id.split(':') : ['minecraft', id];
	if (namespace === 'forgeweave') {
		return raw(has(`item.forgeweave.${name}`) ? `item.forgeweave.${name}` : `block.forgeweave.${name}`);
	}
	if (namespace === 'minecraft') return localNames.vanilla?.[name] ?? names.vanilla[name] ?? title(name);
	const word = title(name).replace(/^(Ingot|Nugget|Block|Gem|Storage) (.+)$/, '$2 $1');
	return `${names.items[id] ?? word} (${modName(namespace)})`;
}
function tagName(id) {
	if (names.tags[id]) return ui(names.tags[id]);
	const match = /^(?:c|forgeweave):(ingots|nuggets|gems|dusts|ores|raw_materials|plates|rods|storage_blocks|crops|essences)\/(.+)$/.exec(id);
	if (!match) throw new Error(`names.json has no text for the tag ${id}`);
	const what = has(`material.forgeweave.${match[2]}`) ? raw(`material.forgeweave.${match[2]}`) : title(match[2]);
	const shape = { ingots: 'ingot', nuggets: 'nugget', gems: '', dusts: 'dust', ores: 'ore', raw_materials: 'raw', plates: 'plate', rods: 'rod', storage_blocks: 'block', crops: '', essences: 'essence' }[match[1]];
	return ui(shape === 'raw' ? 'Any raw {name}' : `Any {name}${shape ? ` ${shape}` : ''}`, { name: what });
}
function ingredientName(raw) {
	const thing = plain(raw);
	if (Array.isArray(thing)) return thing.map(ingredientName).join(ui(' or '));
	if (thing.item) return itemName(thing.item);
	if (thing.type === 'neoforge:components') return itemName(thing.items);
	if (thing.tag) return tagName(thing.tag);
	if (thing.id) return itemName(thing.id);
	throw new Error(`ingredient not understood: ${JSON.stringify(raw)}`);
}
function modName(id) {
	return need(names.mods[id], `names.json has no name for the mod "${id}"`);
}
function fluidName(id) {
	if (id === 'minecraft:lava') return ui('Lava');
	if (id === 'minecraft:water') return ui('Water');
	return text(`fluid_type.forgeweave.${local(id)}`);
}

if (english) rmSync(path.join(wiki, 'public/icons'), { recursive: true, force: true });
const pictures = json(path.join(wiki, 'src/data/pictures.json'));
const icons = new Icons([at(reference, MAIN, 'assets/forgeweave'), at(reference, GEN, 'assets/forgeweave')], path.join(wiki, 'public/icons'), path.join(wiki, 'public/items'), !english);
/** An ingredient's name and picture, and for "any planks" the pictures of a few that fit. */
async function ingredient(raw) {
	const options = [];
	for (const one of [plain(raw)].flat().map(plain)) {
		const ids = one.tag ? (icons.wantTag(one.tag), settings.tagExamples[one.tag] ?? pictures.tags[one.tag] ?? []) : [one.item ?? one.items ?? one.id];
		for (const id of ids) options.push({ name: itemName(id), icon: await icons.item(id) });
	}
	const shown = options.filter((o) => o.icon);
	return { name: ingredientName(raw), icon: shown[0]?.icon ?? null, options: shown.length > 1 ? shown : null };
}

// ---------------------------------------------------------------- traits
const traitDefinitions = load('trait_definition');
const rungs = new Map();
const familySource = source('trait/TraitFamilies');
const javaRungs = familySource.slice(familySource.indexOf('Rung> JAVA'), familySource.indexOf('ALIASES ='));
for (const m of javaRungs.matchAll(/id\("(\w+)"\),\s*rung\("(\w+)",\s*(\d+),\s*(\d+)((?:,\s*"[^"]*")*)\)/g)) {
	rungs.set(m[1], { family: m[2], level: Number(m[3]), max: Number(m[4]), args: strings(m[5]) });
}
if (rungs.size === 0 || rungs.size !== [...javaRungs.matchAll(/rung\("/g)].length) {
	throw new Error('TraitFamilies.java changed shape: not every rung was read');
}
for (const [id, definition] of Object.entries(Object.assign({}, ...[...traitDefinitions.values()].reverse()))) {
	rungs.set(id, {
		family: definition.family || id, level: definition.level ?? 1, max: definition.max_level ?? 1,
		args: definition.description_args ?? [],
	});
}
const rungOf = (id) => rungs.get(id) ?? { family: id, level: 1, max: 1, args: [] };
const traitName = (id) => {
	const rung = rungOf(id);
	return `${text(`trait.forgeweave.${rung.family}.name`)}${rung.level > 1 ? ` ${ROMAN[rung.level]}` : ''}`;
};
const traitText = (id) => text(`trait.forgeweave.${rungOf(id).family}.description`, rungOf(id).args);

// ---------------------------------------------------------------- mining levels and stages
const tiers = ['wooden', 'stone', 'iron', 'diamond', 'netherite', 'hardcinder', 'warspar', 'resonite'].map((id, rank) => ({
	id, rank, name: text(`tooltip.forgeweave.tier.${id}`), note: text(`book.forgeweave.ladder.note.${id}`),
}));
const tierOf = (tag) => {
	const id = /incorrect_for_(\w+)_tool$/.exec(tag)?.[1];
	return need(tiers.find((t) => t.id === id), `mining level of ${tag}`);
};
const stageSource = source('material/MaterialStage');
const stages = [...stageSource.slice(0, stageSource.indexOf('ORDER')).matchAll(/[A-Z_]+\("(\w+)"\)/g)].map((m) => ({
	id: m[1], name: text(`book.forgeweave.stage.${m[1]}.name`), unlock: text(`book.forgeweave.stage.${m[1]}.unlock`),
}));
const band = need(/RUNG_BAND = \{([\d,\s]+)\}/.exec(stageSource), 'RUNG_BAND in MaterialStage.java')[1].split(',').map(Number);
const stageOverrides = {};
const stageTags = at(reference, MAIN, 'data/forgeweave/tags/forgeweave/material/stage');
for (const file of existsSync(stageTags) ? readdirSync(stageTags) : []) {
	for (const id of json(path.join(stageTags, file)).values) stageOverrides[local(id)] = file.slice(0, -5);
}

// ---------------------------------------------------------------- fluids, melting, alloys, fuels
const temperatures = { 'minecraft:lava': 1300 };
const fluidSource = source('fluid/ForgeweaveFluids');
for (const m of fluidSource.matchAll(/MoltenMetal \w+\s*=\s*register(?:StarMetal)?\("(\w+)",\s*0x\w+,\s*(\d+)(\s*,)?/g)) {
	temperatures[`forgeweave:${m[3] ? m[1] : `molten_${m[1]}`}`] = Number(m[2]);
}
const oreTemps = fluidSource.slice(fluidSource.indexOf('TRACK_B_ORE_TEMPERATURES ='));
for (const m of oreTemps.slice(0, oreTemps.indexOf(';')).matchAll(/entry\("(\w+)",\s*(\d+)\)/g)) temperatures[`forgeweave:molten_${m[1]}`] = Number(m[2]);
for (const m of source('trackb/TrackBAlloy').matchAll(/new TrackBAlloy\("(\w+)",\s*0x\w+,\s*(\d+)\)/g)) temperatures[`forgeweave:molten_${m[1]}`] = Number(m[2]);
const colors = {};
for (const m of fluidSource.matchAll(/MoltenMetal \w+\s*=\s*register\("(\w+)",\s*0x(\w+)/g)) colors[m[1]] = `#${m[2]}`;

const fuels = Object.values(jsonDir(at(reference, DATA, 'smeltery_fuel')))
	.map((f) => ({
		fluid: f.fluid, name: fluidName(f.fluid), amount: f.amount, duration: f.duration,
		temperature: f.temperature ?? need(temperatures[f.fluid], `temperature of ${f.fluid}`),
	}))
	.sort((a, b) => a.temperature - b.temperature);
const slowest = Math.min(...fuels.map((f) => f.duration / f.amount));
for (const fuel of fuels) fuel.work = round(fuel.duration / fuel.amount / slowest, 1);
const fuelFor = (temperature) => fuels.find((f) => f.temperature >= temperature);

const meltingSource = source('recipe/MeltingRecipe');
const melting = constants(meltingSource, { ORE_TO_INGOT_BASELINE: 2 });
const log9of2 = need(/LOG9_2 = ([\d.]+)/.exec(meltingSource), 'LOG9_2 in MeltingRecipe.java')[1];
const meltTemperature = (recipe) => {
	if (recipe.temperature) return recipe.temperature;
	const fluid = need(temperatures[recipe.fluid], `temperature of ${recipe.fluid}`);
	const amount = recipe.amount * (recipe.ore ? melting.ORE_TO_INGOT_BASELINE : 1);
	return melting.AMBIENT_TEMPERATURE + Math.trunc((amount / melting.VALUE_BLOCK) ** log9of2 * Math.max(0, fluid - melting.AMBIENT_TEMPERATURE));
};
const meltingRecipes = Object.values(jsonDir(at(reference, DATA, 'melting_recipe')));
const castingRecipes = jsonDir(at(reference, DATA, 'casting_recipe'));
const castMaterials = new Set();
for (const recipe of Object.values(castingRecipes)) {
	const material = recipe.result?.components?.['forgeweave:material'];
	if (material) castMaterials.add(local(material));
}

const alloySets = load('alloy_recipe');
const alloys = Object.entries(alloySets.get(reference.mc)).map(([id, recipe]) => ({
	id,
	result: { fluid: recipe.result.fluid, name: fluidName(recipe.result.fluid), amount: recipe.result.amount },
	inputs: recipe.inputs.map((i) => ({ fluid: i.fluid, name: fluidName(i.fluid), amount: i.amount })),
	mods: modsOf(recipe['neoforge:conditions']).names,
}));
// A recipe in small whole parts, such as 3 to 1, reads better as what one ingot takes.
for (const alloy of alloys) {
	const amounts = [alloy.result, ...alloy.inputs];
	const factor = melting.VALUE_INGOT / alloy.result.amount;
	if (alloy.result.amount < melting.VALUE_NUGGET && amounts.every((a) => Number.isInteger(a.amount * factor))) for (const a of amounts) a.amount *= factor;
}
const alloyByResult = new Map(alloys.map((a) => [a.result.fluid, a]));
function alloyDepth(fluid, walked = []) {
	const alloy = alloyByResult.get(fluid);
	if (!alloy || walked.includes(fluid)) return 0;
	return 1 + Math.max(...alloy.inputs.map((i) => alloyDepth(i.fluid, [...walked, fluid])));
}
for (const alloy of alloys) alloy.depth = 1 + Math.max(...alloy.inputs.map((i) => alloyDepth(i.fluid, [alloy.result.fluid])));

// ---------------------------------------------------------------- load conditions
function modsOf(conditions) {
	const ids = new Set();
	const tags = new Set();
	const walk = (c) => {
		const type = local(c.type);
		if (type === 'item_exists') ids.add(c.item.split(':')[0]);
		else if (type === 'registered') ids.add(c.value.split(':')[0]);
		else if (type === 'mod_loaded') ids.add(c.modid);
		else if (type === 'common_tag_filled') c.tags.forEach((t) => tags.add(t));
		else if (type === 'or' || type === 'and') c.values.forEach(walk);
		else if (type !== 'compat_toggle') throw new Error(`load condition not understood: ${c.type}`);
	};
	(conditions ?? []).forEach(walk);
	const list = [...ids].filter((id) => id !== 'minecraft' && id !== 'forgeweave');
	return { ids: list, names: list.map(modName), anyMod: tags.size > 0 };
}

// ---------------------------------------------------------------- tools and parts
const toolSource = source('tool/ToolConstants');
const assemblySource = source('menu/ToolAssemblyRecipes');
const toolScope = constants(toolSource);
const stringScope = Object.fromEntries([...toolSource.matchAll(/String (\w+) = "(\w+)";/g)].map((m) => [m[1], m[2]]));
const itemSource = source('item/ForgeweaveItems');
const partKinds = Object.fromEntries([...itemSource.matchAll(/part\("(\w+)", PartItem\.Kind\.(\w+)\)/g)].map((m) => [m[1], m[2].toLowerCase()]));
const partSource = source('menu/PartBuilderRecipes');
const partScope = constants(partSource);
const partCosts = {};
for (const m of partSource.matchAll(/new Entry\(ForgeweaveItems\.PATTERN_(\w+),\s*ForgeweaveItems\.\w+,\s*(\w+)\)/g)) {
	partCosts[m[1].toLowerCase()] = partScope[m[2]] / partScope.INGOT_VALUE;
}
const large = new Set(json(at(reference, GEN, 'data/forgeweave/tags/item/large_tools.json')).values.map(local));

const entries = {};
for (const file of [toolSource, assemblySource]) {
	for (const m of file.matchAll(/\bEntry (\w+)\s*=\s*new (?:ToolConstants\.)?Entry(?=\()/g)) {
		const { list, end } = args(file, m.index + m[0].length);
		const slots = args(list[2], list[2].indexOf('(')).list.map((slot) => {
			const [role, part, weight] = args(slot, slot.indexOf('(')).list;
			return { role: role.split('.').pop().toLowerCase(), part: stringScope[part] ?? strings(part)[0], weight: weight ? number(weight) : 1 };
		});
		const rest = file.slice(end + 1, file.indexOf(';', end));
		const n = list.slice(3, 9).map((value) => need(number(value, toolScope), `${m[1]}: number ${value}`));
		entries[strings(list[0])[0]] = {
			category: list[1].split('.').pop().toLowerCase(), slots,
			attackSpeed: n[0], potential: n[1], preAttack: n[2], flat: n[3], durability: n[4], mining: n[5],
			sumHeads: list[9] === 'true',
			xp: /withBaseXpMultiplier/.test(rest) ? toolScope.AOE_BASE_XP : 1,
		};
	}
}
const bookTools = json(at(reference, MAIN, 'assets/forgeweave/book/sections/tools.json')).filter((p) => p.type === 'tool').map((p) => local(p.item));
const armorIds = ['helmet', 'chestplate', 'leggings', 'boots'];
const armorAll = [...armorIds, ...armorIds.map((id) => `heavy_${id}`)];
const toolIds = [...bookTools.filter((id) => entries[id]), ...Object.keys(entries).filter((id) => !bookTools.includes(id))];
for (const id of bookTools) if (!entries[id] && !armorAll.includes(id)) problem(`the guide book lists the tool ${id}, but no assembly was read for it`);

function numbered(prefix, show = text) {
	const list = [];
	for (let i = 0; has(`${prefix}.${i}`); i++) list.push(show(`${prefix}.${i}`));
	return list;
}
const innateSource = source('combat/ForgeweaveInnates');
const innateIds = Object.fromEntries([...innateSource.matchAll(/TOOL_(\w+)\.get\(\)\)\)\s*\{\s*return Optional\.of\(id\("(\w+)"\)\)/g)].map((m) => [m[1].toLowerCase(), m[2]]));
const innateNames = Object.fromEntries([...innateSource.matchAll(/Innate (\w+)\s*=\s*new Innate\("(\w+)"/g)].map((m) => [m[1], m[2]]));
/** The tool's own ability, the one its tooltip names. */
function innateOf(id) {
	const start = itemSource.search(new RegExp(`\\bTOOL_${id.toUpperCase()}\\s*=`));
	if (start < 0) throw new Error(`no registration of the tool ${id}`);
	let body = itemSource.slice(start, itemSource.indexOf(';', start));
	const klass = /(\w+Item)::new/.exec(body)?.[1];
	if (klass) body = source(`item/${klass}`);
	const constant = /ForgeweaveInnates\.([A-Z_]+)\b/.exec(body)?.[1];
	const key = innateIds[id] ?? (constant && (innateNames[constant] ?? constant.toLowerCase()));
	return key ? { name: text(`tooltip.forgeweave.innate.${key}.name`), text: text(`tooltip.forgeweave.innate.${key}.description`) } : null;
}
const demo = ['cobalt', 'wood', 'manyullyn', 'ardite'];
const demoMaterial = (layer) => ({ handle: 'wood', handle2: 'wood', body: 'wood', shaft: 'wood', limb: 'cobalt', limb2: 'cobalt', string: 'string', fletching: 'feather', binding: 'manyullyn' })[layer] ?? demo[(Number(/\d$/.exec(layer)?.[0] ?? 1) - 1) * 2 % 4];
// A part the Part Builder does not make takes its cost from the casting recipe, and is cast only.
const castCosts = {};
for (const recipe of Object.values(castingRecipes)) {
	const id = recipe.result?.id;
	if (id && recipe.result.components?.['forgeweave:material'] && recipe.amount) castCosts[local(id)] ??= recipe.amount / melting.VALUE_INGOT;
}
/** What gold is poured over for a cast that no carved part can make. */
const castFrom = (id) => {
	const over = castingRecipes[`cast_${id}`]?.cast;
	return over && !JSON.stringify(over).includes(id) ? ingredientName(over) : null;
};
const partInfo = (id) => ({
	id, name: text(`item.forgeweave.${id}`), kind: need(partKinds[id], `kind of part ${id}`),
	cost: need(partCosts[id] ?? castCosts[id], `cost of part ${id}`), castOnly: !(id in partCosts), castFrom: id in partCosts ? null : castFrom(id), icon: `/icons/parts/${id}.png`,
});
const parts = Object.keys(partKinds).map(partInfo);
for (const part of parts) {
	const demoFor = { handle: 'wood', extra: 'manyullyn', bowstring: 'string', shaft: 'wood', fletching: 'feather' }[part.kind] ?? 'cobalt';
	await icons.save(await icons.finish('parts', demoFor, part.id), `parts/${part.id}.png`);
}
const roleName = (role) => ({
	head: 'Head', extra: 'Binding', handle: 'Handle', crossbow_body: 'Body', limb: 'Limb', bowstring: 'Bowstring',
	shuriken_blade: 'Blade', arrow_head: 'Head', shaft: 'Shaft', fletching: 'Fletching', plating: 'Plating', maille: 'Maille',
})[role] ?? problem(`no name for the part role ${role}`);

const tools = [];
for (const id of toolIds) {
	const e = entries[id];
	tools.push(await marked(async () => ({
		id, name: text(`item.forgeweave.${id}`), description: text(`item.forgeweave.${id}.description`),
		properties: numbered(`item.forgeweave.${id}.property`), category: e.category,
		station: large.has(id) ? 'tool_forge' : 'tool_station', innate: innateOf(id),
		attackSpeed: round(e.attackSpeed), damage: round(e.potential * e.preAttack), flat: round(e.flat * e.potential),
		durability: round(e.durability), mining: round(e.mining), sumHeads: e.sumHeads, xp: e.xp,
		parts: e.slots.map((s) => ({ role: roleName(s.role), ...partInfo(s.part) })),
		icon: await icons.save(await icons.tool(id, demoMaterial), `tools/${id}.png`),
	})));
}

// ---------------------------------------------------------------- ores of our own
const oreRanges = {};
const placedDir = at(reference, MAIN, 'data/forgeweave/worldgen/placed_feature');
const biomeModifiers = jsonDir(at(reference, MAIN, 'data/forgeweave/neoforge/biome_modifier'));
for (const [id, feature] of Object.entries(jsonDir(placedDir))) {
	const height = feature.placement.find((p) => p.type.endsWith('height_range'))?.height;
	const ore = id.replace(/_ore(_band)?$/, '');
	const home = Object.entries(biomeModifiers).find(([name, m]) => !name.startsWith('allthemodium') && [m.features].flat().includes(`forgeweave:${id}`))?.[1];
	const biomes = JSON.stringify(need(home, `biome modifier of ${id}`).biomes);
	const where = biomes.includes('nether') ? 'the Nether' : biomes.includes('end') ? 'the outer End islands' : 'the Overworld';
	const low = height.min_inclusive.absolute;
	const high = height.max_inclusive.absolute;
	if (typeof low !== 'number' || typeof high !== 'number') throw new Error(`height range of ${id} not understood`);
	const known = oreRanges[ore];
	oreRanges[ore] = { where, low: Math.min(low, known?.low ?? low), high: Math.max(high, known?.high ?? high) };
}

// ---------------------------------------------------------------- materials
const materialSets = load('material');
const allMaterialIds = [...new Set(releases.flatMap((r) => Object.keys(materialSets.get(r.mc))))].sort();
const ownIds = new Set(strings(need(/TRACK_B = List\.of\(([\s\S]*?)\)/.exec(source('material/MaterialFamily')), 'TRACK_B ids in MaterialFamily.java')[1]));
const heavyFactor = need(toolScope.HEAVY_ARMOR_FACTOR, 'HEAVY_ARMOR_FACTOR');
const cells = ['pickaxe', 'pickaxe_head', 'tool_handle', 'tool_binding', 'bow_limb', 'bow_string', 'arrow_shaft', 'fletching', 'large_plate', 'maille', 'plating_helmet', 'plating_chestplate', 'plating_leggings', 'plating_boots'];

function statsOf(m) {
	const stat = (key, value) => ({ key, label: label(`gui.forgeweave.stat.${key}`), help: text(`gui.forgeweave.stat.${key}.desc`), value });
	const groups = [];
	const add = (kind, partIds, stats) => groups.push({ kind, name: text(`tooltip.forgeweave.stat_type.${kind}`), cell: partIds, stats });
	if (m.head) {
		const list = [stat('durability', m.head.durability), stat('mining_speed', round(m.head.mining_speed)), stat('attack_damage', round(m.head.attack_damage))];
		if (m.head.attack_speed) list.push(stat('attack_speed', `+${round(m.head.attack_speed)}`));
		add('head', 'pickaxe_head', list);
	}
	if (m.handle) add('handle', 'tool_handle', [stat('handle_modifier', `${round(m.handle.durability_modifier)}x`), stat('handle_durability', m.handle.durability)]);
	if (m.extra_durability !== undefined) add('extra', 'tool_binding', [stat('extra_durability', m.extra_durability)]);
	if (m.bow) add('bow', 'bow_limb', [stat('drawspeed', round(1 / m.bow.drawspeed)), stat('range', round(m.bow.range)), stat('bonus_damage', round(m.bow.bonus_damage))]);
	if (m.bowstring) add('bowstring', 'bow_string', [stat('bowstring_modifier', `${round(m.bowstring.modifier)}x`)]);
	if (m.shaft) add('shaft', 'arrow_shaft', [stat('shaft_modifier', `${round(m.shaft.modifier)}x`), stat('bonus_ammo', m.shaft.bonus_ammo)]);
	if (m.fletching) add('fletching', 'fletching', [stat('fletching_modifier', `${round(m.fletching.modifier)}x`), stat('accuracy', `${round(m.fletching.accuracy * 100)}%`)]);
	return groups;
}
function armorOf(m) {
	if (!m.plating) return null;
	return armorIds.map((id) => {
		const p = need(m.plating[id], `plating ${id}`);
		return {
			id, name: text(`item.forgeweave.${id}`), cell: `plating_${id}`, durability: p.durability, armor: round(p.armor),
			toughness: round(p.toughness ?? 0), knockback: round((p.knockback_resistance ?? 0) * 10), extra: round(p.armor * (heavyFactor - 1)),
		};
	});
}
/** Which parts grant which traits, by the rules of Material.Traits#forPart. */
function traitsOf(m) {
	const t = Object.fromEntries(Object.entries(m.traits).map(([k, v]) => [k, v.map(local)]));
	const general = t.general ?? [];
	const groups = new Map();
	const put = (ids, part) => {
		for (const id of ids) groups.set(id, [...(groups.get(id) ?? []), part]);
	};
	const slot = (key, present, name) => present && put(t[key]?.length ? t[key] : general, name);
	slot('head', m.head, 'Head');
	slot('handle', m.handle, 'Handle');
	slot('extra', m.extra_durability !== undefined, 'Binding');
	slot('bow', m.bow, 'Bow limb');
	slot('bowstring', m.bowstring, 'Bowstring');
	slot('shaft', m.shaft, 'Arrow shaft');
	slot('fletching', m.fletching, 'Fletching');
	slot('armor', m.plating || m.maille || m.head, 'Armor');
	if (t.shield?.length) put(t.shield, 'Shield');
	if (t.projectile?.length) put(t.projectile, 'Shuriken');
	return [...groups].map(([id, partsOf]) => ({ id, family: rungOf(id).family, name: traitName(id), text: traitText(id), parts: partsOf }));
}
// Handle and binding have no trait list of their own in Material.Traits#forPart: a key that the code
// does not read would show up here as a trait the game never grants.
const readKeys = new Set([...source('material/Material').matchAll(/optionalFieldOf\("(\w+)", List\.of\(\)\)/g)].map((m) => m[1]));

const unread = [];
/** Every number and trait of a material as "Head, Durability" -> 780, to compare two versions. */
function flat(m) {
	const out = {};
	for (const g of statsOf(m)) for (const s of g.stats) out[`${g.name}, ${s.label}`] = String(s.value);
	for (const a of armorOf(m) ?? []) {
		for (const [key, value] of [['armor', a.armor], ['toughness', a.toughness], ['durability', a.durability], ['knockback_resistance', a.knockback]]) {
			out[`${a.name}, ${label(`gui.forgeweave.stat.${key}`)}`] = String(value);
		}
	}
	const kept = { ...m, traits: Object.fromEntries(Object.entries(m.traits).filter(([key]) => readKeys.has(key))) };
	out.Traits = traitsOf(kept).map((t) => t.name).join(', ');
	out['Mining level'] = tierOf(m.incorrect_for_tool).name;
	return out;
}
/** What other versions change, so the page of the material can say it. */
function differences(m, others) {
	const mine = flat(m);
	return others.flatMap(([mc, other]) => {
		const theirs = flat(other);
		const rows = [...new Set([...Object.keys(mine), ...Object.keys(theirs)])].filter((k) => mine[k] !== theirs[k]).map((k) => ({ what: k, here: mine[k] ?? 'none', there: theirs[k] ?? 'none' }));
		return rows.length ? [{ mc, rows }] : [];
	});
}
const materials = [];
const sheet = blank(16 * 17, 16 * Math.ceil(allMaterialIds.length / 17));
for (const [index, id] of allMaterialIds.entries()) {
	const inVersions = releases.filter((r) => materialSets.get(r.mc)[id]);
	const home = inVersions.includes(reference) ? reference : inVersions[0];
	const m = materialSets.get(home.mc)[id];
	const traits = {};
	for (const [key, value] of Object.entries(m.traits)) {
		if (readKeys.has(key)) traits[key] = value;
		else unread.push(`${id}: the game does not read "traits.${key}" (${value.map((t) => traitName(local(t))).join(', ')})`);
	}
	m.traits = traits;
	const mods = modsOf(m['neoforge:conditions']);
	const conditional = Boolean(m['neoforge:conditions']);
	const fluid = `forgeweave:molten_${id}`;
	const melts = meltingRecipes.filter((r) => r.fluid === fluid);
	const ingot = melts.filter((r) => !r.ore && r.amount === melting.VALUE_INGOT).sort((a, b) => Number(!plain(a.input).tag?.startsWith('c:ingots')) - Number(!plain(b.input).tag?.startsWith('c:ingots')))[0];
	const ore = melts.find((r) => r.ore);
	const heat = (recipe) => recipe && { temperature: meltTemperature(recipe), fuel: need(fuelFor(meltTemperature(recipe)), `${id} needs more heat than any fuel gives`).name };
	const tier = tierOf(m.incorrect_for_tool);
	const depth = alloyDepth(fluid);
	const stage = stageOverrides[id] ?? stages[Math.min(stages.length - 1, band[Math.min(tier.rank, band.length - 1)] + (depth > 0 ? 1 : 0))].id;
	const groups = statsOf(m);
	const armor = armorOf(m);
	const differs = differences(m, inVersions.filter((r) => r !== home).map((r) => [r.mc, materialSets.get(r.mc)[id]]));
	const has = { pickaxe: m.head && m.handle && m.extra_durability !== undefined, pickaxe_head: m.head, tool_handle: m.handle, tool_binding: m.extra_durability !== undefined, bow_limb: m.bow, bow_string: m.bowstring, arrow_shaft: m.shaft, fletching: m.fletching, large_plate: m.head, maille: m.maille };
	const main = cells.find((cell) => has[cell]) ?? 'maille';
	const strip = blank(16 * cells.length, 16);
	for (const [i, cell] of cells.entries()) {
		const image = cell === 'pickaxe' ? await icons.tool('pickaxe', () => id) : await icons.finish('parts', id, cell);
		paste(strip, image, i * 16, 0);
		if (cell === main) paste(sheet, image, (index % 17) * 16, Math.floor(index / 17) * 16);
	}
	await icons.save(strip, `materials/${id}.png`);
	const items = [];
	for (const entry of m.crafting_items) items.push({ ...(await ingredient(entry.ingredient)), value: round(entry.value / partScope.INGOT_VALUE, 3) });
	const cast = castMaterials.has(id);
	if (m.cast_only && !cast && home === reference) problem(`${id} is cast only, but no casting recipe makes a part of it`);
	const lines = await marked(() => ({ name: text(`material.forgeweave.${id}`), traits: traitsOf(m) }));
	materials.push({
		fallback: lines.fallback, id, index, name: lines.name, color: m.color, main: cells.indexOf(main),
		group: conditional ? 'mod' : ownIds.has(id) ? 'own' : 'base', mods: mods.names, anyMod: mods.anyMod,
		versions: inVersions.map((r) => r.mc), differs, madeWith: settings.madeWith[id] ?? null, tier: tier.rank, stage, depth,
		head: m.head ? { durability: m.head.durability, speed: round(m.head.mining_speed), damage: round(m.head.attack_damage) } : null,
		armorTotal: armor ? round(armor.reduce((sum, p) => sum + p.armor, 0)) : null,
		toughness: armor ? round(armor.reduce((sum, p) => sum + p.toughness, 0)) : null,
		kinds: groups.map((g) => g.kind).concat(armor ? ['plating'] : [], m.maille ? ['maille'] : []),
		groups, armor, maille: Boolean(m.maille), traits: lines.traits, items, repair: ingredientName(m.repair_item),
		enchantability: m.enchantability ?? 14, castOnly: Boolean(m.cast_only), cast,
		ore: oreRanges[id] ? { ...oreRanges[id], name: raw(`block.forgeweave.${id}_ore`), icon: await icons.item(`forgeweave:${id}_ore`) } : null,
		melt: cast ? { ore: heat(ore), ingot: heat(ingot) } : null,
		alloys: alloys.filter((a) => a.result.fluid === fluid).map((a) => a.id),
		usedIn: alloys.filter((a) => a.inputs.some((i) => i.fluid === fluid)).map((a) => a.id),
	});
}
await icons.save(sheet, 'materials.png');
const byMaterial = new Map(materials.map((m) => [m.id, m]));
const broken = [];
for (const [layer, material] of [['handle', 'wood'], ['head_broken', 'cobalt'], ['binding', 'manyullyn']]) {
	broken.push(tint(need(await icons.texture(`forgeweave:derived/tools/pickaxe_${layer}`), `texture pickaxe_${layer}`), byMaterial.get(material).color));
}
await icons.save(compose(broken), 'broken.png');
for (const alloy of alloys) {
	const link = (part) => {
		const id = local(part.fluid).replace(/^molten_/, '');
		part.material = byMaterial.has(id) && part.fluid.startsWith('forgeweave:') ? id : null;
	};
	link(alloy.result);
	alloy.inputs.forEach(link);
}

// ---------------------------------------------------------------- trait pages
const families = new Map();
for (const m of materials)
	for (const t of m.traits) {
		const family = families.get(t.family) ?? { id: t.family, name: text(`trait.forgeweave.${t.family}.name`), levels: new Map() };
		const rung = rungOf(t.id);
		const level = family.levels.get(rung.level) ?? { id: t.id, level: rung.level, name: t.name, text: t.text, materials: [] };
		level.materials.push({ id: m.id, parts: t.parts });
		family.levels.set(rung.level, level);
		families.set(t.family, family);
	}
const traits = [...families.values()]
	.map((f) => {
		const levels = [...f.levels.values()].sort((a, b) => a.level - b.level);
		const grants = levels.flatMap((l) => l.materials);
		return {
			id: f.id, name: f.name, levels, fallback: !english && ![`trait.forgeweave.${f.id}.name`, `trait.forgeweave.${f.id}.description`].every((k) => k in translation), max: Math.max(...levels.map((l) => rungOf(l.id).max)),
			on: [grants.some((g) => g.parts.some((p) => p !== 'Armor')) && 'tools', grants.some((g) => g.parts.includes('Armor')) && 'armor'].filter(Boolean),
			versions: releases.map((r) => r.mc).filter((mc) => grants.some((g) => byMaterial.get(g.id).versions.includes(mc))),
		};
	})
	.sort((a, b) => a.name.localeCompare(b.name, language.lang));

// ---------------------------------------------------------------- modifiers
const modifierSource = source('modifier/ForgeweaveModifiers');
const wornSource = source('modifier/WornModifiers');
const registry = modifierSource.slice(modifierSource.indexOf('Modifier> REGISTRY'));
const registered = new Map();
const idConstants = Object.fromEntries([...(modifierSource + wornSource + source('compat/apotheosis/ApotheosisSockets')).matchAll(/ResourceLocation (\w+)\s*=\s*(?:\w+\.)?(?:id|fromNamespaceAndPath)\((?:Forgeweave\.MODID,\s*)?"(\w+)"\)/g)].map((m) => [m[1], m[2]]));
for (const m of registry.slice(0, registry.indexOf(';')).matchAll(/Map\.entry\((?:id\("(\w+)"\)|(?:\w+\.)?(\w+)),\s*(?:\w+\.)?(\w+)\)/g)) {
	registered.set(need(m[1] ?? idConstants[m[2]], `modifier id ${m[2]}`), m[3]);
}
const flagsOf = (constant) => {
	const all = modifierSource + wornSource;
	const start = all.search(new RegExp(`Modifier ${constant}\\s*=`));
	if (start < 0) return new Set();
	let end = start;
	for (let depth = 0; depth > 0 || all[end] !== ';'; end++) depth += '({'.includes(all[end]) ? 1 : ')}'.includes(all[end]) ? -1 : 0;
	const body = all.slice(start, end);
	const flags = new Set([...body.matchAll(/boolean (\w+)\(\)\s*\{\s*return true;/g)].map((m) => m[1]));
	if (/=\s*protection\(/.test(body)) flags.add('armorOnly').add('alsoHeld');
	if (/AoeAxis/.test(body)) flags.add('area');
	const worn = /(?:new Worn|attribute)\((null|EquipmentSlot\.(\w+))/.exec(body);
	if (worn) flags.add('armorOnly').add(worn[2] ?? 'any');
	return flags;
};
const notOnArmor = new Set(need(/NOT_ON_ARMOR = Set\.of\(([^;]*)\);/.exec(modifierSource), 'NOT_ON_ARMOR')[1].match(/\w+/g));
const FITS = [
	['Only fits the Warmace', 'Warmace'], ['Only fits the chestplate', 'Chestplate'], ['Only fits a helmet', 'Helmet'],
	['Only fits leggings', 'Leggings'], ['Only fits boots', 'Boots'], ['Fits any armor piece', 'Any armor piece'],
];
const conflicts = {};
const clash = (a, b, how) => (conflicts[a] ??= []).push({ id: b, how });
const compatSource = source('modifier/ModifierCompatibility');
const local2 = Object.fromEntries([...compatSource.matchAll(/ResourceLocation (\w+) = id\("(\w+)"\)/g)].map((m) => [m[1], m[2]]));
const pairs = [...compatSource.slice(0, compatSource.indexOf('EXCLUDED_ENCHANTMENTS')).matchAll(/List\.of\(([A-Z_]+), ([A-Z_]+)\)/g)];
if (pairs.length === 0) throw new Error('ModifierCompatibility.java changed shape: no conflicts were read');
for (const [, a, b] of pairs) {
	clash(need(local2[a], a), need(local2[b], b), 'conflict');
	clash(local2[b], local2[a], 'conflict');
}
const replacement = source('modifier/ModifierReplacement');
const replaces = replacement.slice(replacement.indexOf('REPLACES'), replacement.indexOf(';', replacement.indexOf('REPLACES')));
for (const m of replaces.matchAll(/\.?(\w+_ID), Set\.of\(([^)]*)\)/g)) {
	for (const weaker of m[2].match(/\b\w+_ID\b/g)) {
		clash(need(idConstants[m[1]], m[1]), need(idConstants[weaker], weaker), 'replaces');
		clash(idConstants[weaker], idConstants[m[1]], 'replaced');
	}
}
const recipeSets = load('modifier_recipe');
const special = settings.specialModifiers;
const modifierIds = [...new Set(Object.keys(lang).filter((k) => /^modifier\.forgeweave\.\w+\.name$/.test(k)).map((k) => k.split('.')[2]))].sort();
for (const id of registered.keys()) if (!modifierIds.includes(id)) problem(`modifier ${id} has no name in the lang file`);
/** The modifier's own mark, drawn on the first tool or armor piece that has art for it. */
async function markedTool(id) {
	for (const tool of ['pickaxe', 'broadsword', 'warmace', 'arrow', 'shield', 'chestplate', 'helmet', 'leggings', 'boots']) {
		const mark = icons.find(`textures/tools/mods/${tool}_${id}.png`) ?? icons.find(`textures/derived/tools/mods/${tool}_${id}.png`);
		if (!mark) continue;
		const base = armorIds.includes(tool) ? await icons.armor(tool, () => '#CACACA') : await icons.tool(tool, (layer) => (/handle|shaft/.test(layer) ? 'wood' : layer === 'fletching' ? 'feather' : 'iron'));
		return icons.save(compose([base, await icons.read(mark)]), `modifiers/${id}.png`);
	}
	return null;
}
const modifiers = [];
for (const id of modifierIds) {
	const bullets = numbered(`modifier.forgeweave.${id}.effect`, englishText);
	const find = (pattern) => bullets.map((e) => pattern.exec(e)).find(Boolean);
	const levels = special[id]?.levels ?? (find(/^One level only|^Maximum of 1 level per piece/) ? 1 : Number(find(/^Up to (\d+) levels/)?.[1])) ;
	const slotText = special[id]?.slots ?? (find(/no modifier slot/) ? 'None' : find(/modifier slot in total/) ? '1 in total' : find(/1 modifier slot/) ? (levels > 1 ? '1 per level' : '1') : undefined);
	if (!levels || !slotText) problem(`modifier ${id}: its lang bullets do not say ${levels ? 'the slot cost' : 'how many levels it has'}`);
	const flags = registered.has(id) ? flagsOf(registered.get(id)) : new Set();
	const bullet = FITS.find(([start]) => bullets.some((e) => e.startsWith(start)));
	const fits = special[id]?.fits ?? bullet?.[1] ??
		(flags.has('alsoHeld') ? 'Armor, melee weapons and shields'
			: flags.has('area') ? 'Tools that can break an area'
				: flags.has('harvestOnly') ? 'Mining and farming tools'
					: flags.has('projectileOnly') ? 'Arrows and shuriken'
						: flags.has('armorOnly') ? (id === 'thorns' ? 'Armor and shields' : 'Any armor piece')
							: notOnArmor.has(registered.get(id)) ? 'Tools and weapons' : 'Tools, weapons and armor');
	const recipes = [];
	for (const [name, recipe] of Object.entries(recipeSets.get(reference.mc))) {
		if (local(recipe.modifier) !== id) continue;
		const reagents = recipe.reagents ?? [{ ingredient: recipe.reagent }];
		const total = recipe.max_level;
		// Surgebound and Vital take another item for each level, one recipe a level.
		const ladder = id === 'surgebound' || Object.values(recipeSets.get(reference.mc)).some((r) => local(r.modifier) === id && r.requires_level);
		const perLevel = ladder ? 1 : total / levels;
		if (levels && !recipe.cost_per_level && !special[id] && !ladder && !Number.isInteger(perLevel)) problem(`modifier ${id}: ${total} units do not divide into ${levels} levels (${name})`);
		const options = [];
		for (const r of reagents) {
			const units = r.units ?? 1;
			options.push({ ...(await ingredient(r.ingredient)), units, count: recipe.require_all_reagents ? units : Math.ceil(perLevel / units) * (recipe.cost ?? 1) });
		}
		recipes.push({ id: name, all: Boolean(recipe.require_all_reagents), options, mods: modsOf(recipe['neoforge:conditions']).names, costs: recipe.cost_per_level ?? null });
	}
	const values = (special[id]?.args ?? []).map((v) => ui(v));
	modifiers.push(await marked(async () => ({
		id, effects: numbered(`modifier.forgeweave.${id}.effect`), name: special[id]?.name ? ui(special[id].name) : text(`modifier.forgeweave.${id}.name`, values), description: text(`modifier.forgeweave.${id}.description`, values), levels, slots: slotText, fits, recipes,
		conflicts: (conflicts[id] ?? []).map((c) => ({ ...c, name: c.id in rungs || !modifierIds.includes(c.id) ? traitName(c.id) : text(`modifier.forgeweave.${c.id}.name`), trait: !modifierIds.includes(c.id) })),
		action: Boolean(special[id]?.action),
		icon: (await markedTool(id)) ?? (special[id]?.icon ? await icons.item(special[id].icon) : null) ?? recipes.flatMap((r) => r.options).find((o) => o.icon)?.icon ?? null,
		versions: releases.filter((r) => langs.get(r.mc)[`modifier.forgeweave.${id}.name`]).map((r) => r.mc),
	})));
}
for (const [id, recipe] of Object.entries(recipeSets.get(reference.mc))) if (!modifierIds.includes(local(recipe.modifier))) problem(`recipe ${id} applies the unknown modifier ${recipe.modifier}`);

// ---------------------------------------------------------------- config
const configScope = {};
for (const file of ['compat/mekanism/modules/MekanismGearModules', 'compat/mekanism/ForgeweaveMekanismCompat', 'modifier/ForgeweaveModifiers', 'config/ForgeweaveConfig']) {
	Object.assign(configScope, constants(source(file)));
}
function configFile(file, spec, name) {
	const code = source(file);
	const list = [];
	const scope = { ...constants(code), ...configScope };
	const end = code.search(new RegExp(`\\b${spec} = builder\\.build\\(\\)`));
	const start = Math.max(code.lastIndexOf('new ModConfigSpec.Builder()', end), 0);
	for (const m of code.slice(start, end).matchAll(/(\w+) = builder\b/g)) {
		const from = start + m.index;
		let cursor = code.indexOf('.', from);
		let comment = '';
		for (;;) {
			const call = /^\s*\.\s*(\w+)/.exec(code.slice(cursor));
			if (!call) break;
			const open = code.indexOf('(', cursor);
			const { list: values, end: close } = args(code, open);
			if (call[1] === "comment") comment = values.flatMap(strings).join(" ").replace(/\s*\((?:D-M|#)\d[^)]*\)/g, "").replace(/\s+/g, " ").trim();
			else if (call[1].startsWith('define')) {
				const key = strings(values[0])[0];
				let fallback = values[1].replace(/^\(\) ->\s*/, '');
				if (/^"/.test(fallback)) fallback = strings(fallback)[0];
				else if (/^(true|false)$/.test(fallback)) fallback = fallback;
				else if (/^List/.test(fallback)) fallback = strings(fallback).join(', ') || (/of\(\)$/.test(fallback) ? 'empty' : args(fallback, fallback.indexOf('(')).list.map((v) => number(v, scope)).join(', '));
				else if (/\.DEFAULT$/.test(fallback)) {
					const type = fallback.split('.')[0];
					fallback = need(new RegExp(`${type} DEFAULT = (?:\\w+\\.)?(\\w+);`).exec(source(`config/${type}`)), `default of ${type}`)[1];
				} else fallback = number(fallback, scope)?.toString();
				if (!fallback) problem(`config ${key}: default "${values[1]}" not understood`);
				const range = call[1] === 'defineInRange' ? values.slice(2, 4).map((v) => number(v, scope)) : null;
				list.push({ key, name: has(`forgeweave.configuration.${key}`) ? raw(`forgeweave.configuration.${key}`) : problem(`config ${key} has no name`), comment, fallback, range: range?.every((v) => v !== undefined) ? range : null });
			}
			cursor = close + 1;
		}
	}
	if (list.length === 0) problem(`no options were read from ${file} (${spec})`);
	return { name, options: list };
}
const config = [
	configFile('config/ForgeweaveConfig', 'GENERAL_SPEC', 'general'),
	configFile('config/ForgeweaveConfig', 'CONTENT_SPEC', 'content'),
	configFile('config/ForgeweaveConfig', 'COMPAT_SPEC', 'compat'),
	configFile('config/ForgeweaveConfig', 'WORLDGEN_SPEC', 'worldgen'),
	configFile('config/ForgeweaveClientConfig', 'SPEC', 'client'),
];
const option = (key) => need(config.flatMap((f) => f.options).find((o) => o.key === key), `config option ${key}`);

// ---------------------------------------------------------------- guide book texts and smeltery
const book = Object.fromEntries(Object.keys(lang).filter((k) => /^book\.forgeweave\.\w+\.\w+\.text$/.test(k)).map((k) => {
	const id = k.split('.').slice(2, 4).join('.');
	return [id, { text: raw(k), english: lang[k], fallback: !english && !(k in translation) }];
}));
const meltSpeeds = option('coreMeltSpeed').fallback.split(', ').map(Number);
const transforms = Object.values(jsonDir(at(reference, DATA, 'core_transform_recipe')));
const cores = [...source('block/SmelteryCore').matchAll(/\b([A-Z]+)\("(\w+)", ([\d.]+)F\)/g)].map((m, i) => {
	const step = transforms.find((t) => local(t.to_block) === m[2]);
	return {
		id: m[1].toLowerCase(), block: m[2], name: text(`block.forgeweave.${m[2]}`), ingots: Number(m[3]), speed: need(meltSpeeds[i], `melt speed of ${m[2]}`),
		from: step ? { block: text(`block.forgeweave.${local(step.from_block)}`), fluid: fluidName(step.fluid), amount: step.amount } : null,
	};
});
const mobs = Object.values(jsonDir(at(reference, DATA, 'entity_melting_recipe')))
	.map((r) => ({ mobs: r.entities.map((e) => localNames.mobs?.[local(e)] ?? title(local(e))), fluid: fluidName(r.fluid), amount: r.amount }))
	.sort((a, b) => a.fluid.localeCompare(b.fluid) || b.amount - a.amount);
if (!book['smeltery.entity_melting'].english.includes('worth 20 of blood')) problem('the default blood per heart in the guide book changed');

// ---------------------------------------------------------------- crafting recipes that pages show
async function recipe(name) {
	const r = json(at(reference, GEN, `data/forgeweave/recipe/${name}.json`));
	const resultId = r.result.id ?? r.result.item;
	const cell = (raw) => ingredient(raw);
	let grid;
	if (r.pattern) grid = await Promise.all([0, 1, 2].flatMap((y) => [0, 1, 2].map((x) => {
		const key = r.pattern[y]?.[x];
		return key && key !== ' ' ? cell(need(r.key[key], `${name}: key ${key}`)) : null;
	})));
	else if (r.ingredients) {
		grid = await Promise.all(r.ingredients.map(cell));
		while (grid.length < 9) grid.push(null);
	} else return { id: name, smelt: await cell(r.ingredient), result: { name: itemName(resultId), icon: await icons.item(resultId), count: r.result.count ?? 1 } };
	return { id: name, grid, shapeless: !r.pattern, result: { name: itemName(resultId), icon: await icons.item(resultId), count: r.result.count ?? 1 } };
}
const recipes = {};
for (const name of settings.recipes) recipes[name] = await recipe(name);
for (const id of settings.morePictures) await icons.item(id); // on the home page

// ---------------------------------------------------------------- armor, levels, home pictures
const speeds = Object.fromEntries([...toolSource.slice(toolSource.indexOf('heavyArmorSpeed')).matchAll(/case ([A-Z, ]+) -> (-?[\d.]+)f/g)].flatMap((m) => m[1].split(', ').map((k) => [k.toLowerCase(), Number(m[2])])));
const armorPieces = [];
for (const id of armorAll) {
	const heavy = id.startsWith('heavy_');
	const piece = id.replace('heavy_', '');
	const layers = { maille: '#CACACA', plating: byMaterial.get('cobalt').color, plate: byMaterial.get('manyullyn').color };
	armorPieces.push({
		id, heavy, name: text(`item.forgeweave.${id}`), description: text(`item.forgeweave.${id}.description`),
		station: large.has(id) ? 'tool_forge' : 'tool_station', speed: heavy ? round(need(speeds[piece], `speed of ${id}`) * 100) : 0,
		parts: [`plating_${piece}`, 'maille', ...(heavy ? ['large_plate'] : [])].map(partInfo),
		icon: await icons.save(await icons.armor(id, (layer) => need(layers[layer], `layer ${layer} of ${id}`)), `armor/${id}.png`),
	});
}
const baseXp = Number(option('defaultBaseXP').fallback);
const factor = Number(option('levelMultiplier').fallback);
const levelNames = [];
let total = 0;
for (let level = 0; level <= 11; level++) {
	const cost = level === 0 ? 0 : level === 1 ? baseXp : Math.trunc(baseXp * factor ** (level - 2 < 0 ? 0 : level - 2)) ;
	total += cost;
	levelNames.push({ level, name: text(`tooltip.forgeweave.level.${level}`), cost, total });
}
const wall = [['pickaxe', 'cobalt'], ['broadsword', 'manyullyn'], ['hammer', 'ardite'], ['battleaxe', 'rose_gold'], ['katana', 'obsidian'], ['scythe', 'emerald'], ['longbow', 'glowveil'], ['spear', 'sunsteel'], ['excavator', 'voltcinder'], ['rapier', 'queens_slime'], ['shield', 'diamond'], ['lumberaxe', 'fulmenite'], ['glaive', 'resonite'], ['mattock', 'iron'], ['cleaver', 'warspar'], ['shuriken', 'hepatizon']];
const parade = [];
for (const [tool, material] of wall) {
	const m = need(byMaterial.get(material), `home picture material ${material}`);
	const image = await icons.tool(tool, (layer) => (/handle|shaft|body/.test(layer) ? 'wood' : layer === 'string' ? 'string' : material));
	parade.push({ tool, name: ui('{material} {tool}', { material: m.name, tool: text(`item.forgeweave.${tool}`) }), material, color: m.color, icon: await icons.save(image, `home/${tool}.png`) });
}

// ---------------------------------------------------------------- counts, cross-checks, output
const counts = {
	tools: tools.filter((t) => !['arrow', 'shuriken'].includes(t.id)).length, armor: armorPieces.length, materials: materials.length,
	base: materials.filter((m) => m.group === 'base').length, own: materials.filter((m) => m.group === 'own').length, mod: materials.filter((m) => m.group === 'mod').length,
	traits: traits.length, modifiers: modifiers.filter((m) => !m.action).length, alloys: alloys.length, fuels: fuels.length, versions: versions.length,
	mods: new Set(materials.flatMap((m) => m.mods)).size,
	perVersion: Object.fromEntries(versions.map((v) => [v.mc, materials.filter((m) => m.versions.includes(v.mc)).length])),
};
// The numbers the book states in words must match the data the tables use.
if (!book['smeltery.fuel'].english.includes(`Lava at ${fuels[0].temperature} degrees`)) problem('lava temperature differs between the guide book and the fuel table');
if (!book['leveling.curve'].english.includes(`costs ${baseXp} experience`)) problem('first level cost differs between the guide book and the config default');
// Materials show their differences per version. The shared recipes below have one table for every
// version, so a change in one version only is worth a look.
for (const kind of ['smeltery_fuel', 'core_transform_recipe', 'alloy_recipe', 'trait_definition', 'entity_melting_recipe']) {
	const strip = ({ 'neoforge:conditions': _c, ...recipe }) => JSON.stringify(recipe);
	const mine = jsonDir(at(reference, DATA, kind));
	for (const release of releases) {
		if (release === reference) continue;
		for (const [id, other] of Object.entries(jsonDir(at(release, DATA, kind)))) {
			if (!mine[id] || strip(mine[id]) !== strip(other)) unread.push(`${kind}/${id} is different on Minecraft ${release.mc}, and the wiki shows ${reference.mc}`);
		}
	}
}

mkdirSync(out, { recursive: true });
const write = (name, value) => writeFileSync(path.join(out, `${name}.json`), JSON.stringify(value));
write('meta', { versions, fabric: fabricVersions, reference: reference.mc, counts, tiers, stages, cells });
write('materials', materials);
write('traits', traits);
write('modifiers', modifiers);
write('tools', tools);
write('parts', parts);
write('armor', { pieces: armorPieces, heavyFactor });
write('smeltery', { cores, fuels, alloys, mobs, oreRanges });
write('config', config);
write('levels', { names: levelNames, baseXp, factor, area: toolScope.AOE_BASE_XP, areaTools: tools.filter((t) => t.xp > 1).map((t) => t.name) });
write('recipes', recipes);
write('home', parade);
write('book', book);

// For scripts/pictures.mjs: what the pages would like to have a picture of.
writeFileSync(path.join(cache, 'pictures-wanted.txt'), `${icons.wanted().join('\n')}\n`);
for (const id of icons.missing) unread.push(`no picture of ${id}: run "pnpm pictures" and commit wiki/public/items`);

if (problems.length) {
	console.error(`\nThe wiki data has ${problems.length} problem(s):`);
	for (const p of problems) console.error(`  - ${p}`);
	process.exit(1);
}
for (const phrase of untranslatedPhrases) console.warn(`${process.env.GITHUB_ACTIONS ? '::warning::' : 'note: '}src/i18n/${language.locale}.json has no "${phrase}"`);
if (english) for (const line of unread) console.warn(process.env.GITHUB_ACTIONS ? `::warning::${line}` : `note: ${line}`);
console.log(english ? `wiki data: ${versions.map((v) => `${v.mc}=${v.mod}`).join(', ')}; ${JSON.stringify(counts)}` : `wiki data in ${language.lang}: ${Object.keys(translation).filter(has).length} of ${Object.keys(lang).length} texts of the mod are translated`);
