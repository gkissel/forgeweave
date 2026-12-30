import type { modifiers } from './data';
type Recipe = (typeof modifiers)[number]['recipes'][number];
/** "50 × Redstone Dust, or 6 × Block of Redstone" for one level. */
export function cost(recipe: Recipe) {
	const counts = new Map<string, number>();
	for (const o of recipe.options) counts.set(o.name, (recipe.all ? (counts.get(o.name) ?? 0) : 0) + o.count);
	return [...counts].map(([name, count]) => `${count} × ${name}`).join(recipe.all ? ' and ' : ', or ');
}
