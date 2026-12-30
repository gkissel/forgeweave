import { defineConfig } from 'astro/config';
import { unified } from '@astrojs/markdown-remark';
import starlight from '@astrojs/starlight';
import languages from './src/i18n/languages.json' with { type: 'json' };
import pt from './src/i18n/pt-br.json' with { type: 'json' };
import zh from './src/i18n/zh-cn.json' with { type: 'json' };

// The address lives only here. An own domain later is WIKI_SITE=https://wiki.example WIKI_BASE=/
const site = process.env.WIKI_SITE ?? 'https://gkissel.github.io';
const base = process.env.WIKI_BASE ?? '/forgeweave';

/**
 * Pages link to "/materials/". This puts the base in front and, in a translated page, the language,
 * so no page knows the address and a reader stays in the same language.
 */
function rehypeBase() {
	const prefix = base.replace(/\/$/, '');
	return (tree, file) => {
		const folder = /content\/docs\/([^/]+)\//.exec(file.path ?? '')?.[1];
		const locale = languages.some((l) => l.path && l.path === folder) ? `/${folder}` : '';
		const walk = (node) => {
			for (const key of ['href', 'src']) {
				const value = node.properties?.[key];
				if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')) node.properties[key] = prefix + locale + value;
			}
			node.children?.forEach(walk);
		};
		walk(tree);
	};
}

/** Stops the build when a page used a phrase that src/i18n has no translation for. */
const everythingTranslated = {
	name: 'forgeweave-translations',
	hooks: {
		'astro:build:done': () => {
			const missing = [...(globalThis.untranslated ?? [])].sort();
			if (missing.length) throw new Error(`src/i18n has no translation for:\n  ${missing.join('\n  ')}`);
		},
	},
};
const page = (label, link) => ({ label, translations: { 'pt-BR': pt[label], 'zh-CN': zh[label] }, ...(link ? { link } : {}) });

export default defineConfig({
	site,
	base,
	trailingSlash: 'always',
	compressHTML: true,
	markdown: { processor: unified({ rehypePlugins: [rehypeBase] }) },
	integrations: [
		everythingTranslated,
		starlight({
			title: 'Forgeweave Wiki',
			description: 'Guide and reference for Forgeweave, a Minecraft mod about modular tools, armor and a smeltery.',
			logo: { src: './src/assets/logo.png', alt: '' },
			favicon: '/favicon.png',
			defaultLocale: 'root',
			locales: Object.fromEntries(languages.map((l) => [l.path || 'root', { label: l.label, lang: l.lang }])),
			social: [{ icon: 'github', label: 'GitHub', href: 'https://github.com/gkissel/forgeweave' }],
			customCss: ['@fontsource/jersey-20/400.css', './src/styles/theme.css'],
			components: {
				ThemeProvider: './src/components/DarkOnly.astro',
				ThemeSelect: './src/components/VersionPicker.astro',
				Footer: './src/components/Footer.astro',
			},
			pagination: false,
			credits: false,
			tableOfContents: { minHeadingLevel: 2, maxHeadingLevel: 3 },
			sidebar: [
				{ ...page('Start here'), items: [
					page('Home', '/'),
					page('Getting started', '/getting-started/'),
					page('Download', '/download/'),
					page('FAQ', '/faq/'),
				] },
				{ ...page('Smeltery'), items: [
					page('Building and fuel', '/smeltery/'),
					page('Casting', '/smeltery/casting/'),
					page('Alloys', '/smeltery/alloys/'),
					page('Casters', '/smeltery/casters/'),
				] },
				{ ...page('Gear'), items: [
					page('Tools and weapons', '/tools/'),
					page('Armor', '/armor/'),
					page('Materials', '/materials/'),
					page('Traits', '/traits/'),
					page('Modifiers', '/modifiers/'),
					page('Levels', '/levels/'),
					page('Tool Planner', '/tool-planner/'),
				] },
				{ ...page('Packs and servers'), items: [
					page('Compatible mods', '/compatible-mods/'),
					page('Config options', '/config/'),
					page('Converting plain gear', '/gear-conversion/'),
					page('Packs without vanilla gear', '/replaced-gear/'),
					page('Addons and datapacks', '/addons/'),
					page('Fabric beta', '/fabric/'),
				] },
				page('Credits', '/credits/'),
			],
		}),
	],
});
