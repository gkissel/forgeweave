import { defineConfig } from 'astro/config';
import { unified } from '@astrojs/markdown-remark';
import starlight from '@astrojs/starlight';

// The address lives only here. An own domain later is WIKI_SITE=https://wiki.example WIKI_BASE=/
const site = process.env.WIKI_SITE ?? 'https://gkissel.github.io';
const base = process.env.WIKI_BASE ?? '/forgeweave';

/** Pages link to "/materials/". This puts the base in front, so no page knows the address. */
function rehypeBase() {
	const prefix = base.replace(/\/$/, '');
	const walk = (node) => {
		for (const key of ['href', 'src']) {
			const value = node.properties?.[key];
			if (typeof value === 'string' && value.startsWith('/') && !value.startsWith('//')) node.properties[key] = prefix + value;
		}
		node.children?.forEach(walk);
	};
	return walk;
}

export default defineConfig({
	site,
	base,
	trailingSlash: 'always',
	compressHTML: true,
	markdown: { processor: unified({ rehypePlugins: [rehypeBase] }) },
	integrations: [
		starlight({
			title: 'Forgeweave Wiki',
			description: 'Guide and reference for Forgeweave, a Minecraft mod about modular tools, armor and a smeltery.',
			logo: { src: './src/assets/logo.png', alt: '' },
			favicon: '/favicon.png',
			// One language today. Portuguese is a "pt-br" entry here plus translated pages.
			defaultLocale: 'root',
			locales: { root: { label: 'English', lang: 'en' } },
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
				{ label: 'Start here', items: [
					{ label: 'Home', link: '/' },
					{ label: 'Getting started', link: '/getting-started/' },
					{ label: 'Download', link: '/download/' },
					{ label: 'FAQ', link: '/faq/' },
				] },
				{ label: 'Smeltery', items: [
					{ label: 'Building and fuel', link: '/smeltery/' },
					{ label: 'Casting', link: '/smeltery/casting/' },
					{ label: 'Alloys', link: '/smeltery/alloys/' },
					{ label: 'Casters', link: '/smeltery/casters/' },
				] },
				{ label: 'Gear', items: [
					{ label: 'Tools and weapons', link: '/tools/' },
					{ label: 'Armor', link: '/armor/' },
					{ label: 'Materials', link: '/materials/' },
					{ label: 'Traits', link: '/traits/' },
					{ label: 'Modifiers', link: '/modifiers/' },
					{ label: 'Levels', link: '/levels/' },
					{ label: 'Tool Planner', link: '/tool-planner/' },
				] },
				{ label: 'Packs and servers', items: [
					{ label: 'Compatible mods', link: '/compatible-mods/' },
					{ label: 'Config options', link: '/config/' },
					{ label: 'Addons and datapacks', link: '/addons/' },
					{ label: 'Fabric beta', link: '/fabric/' },
				] },
				{ label: 'Credits', link: '/credits/' },
			],
		}),
	],
});
