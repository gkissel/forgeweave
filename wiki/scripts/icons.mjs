// Draws every picture of the site from the mod's own textures. A model that asks for a texture of
// another namespace gets no picture, so a Mojang texture can never reach the site.
import { existsSync, mkdirSync } from 'node:fs';
import path from 'node:path';
import sharp from 'sharp';
import { json, local, problem } from './lib.mjs';

const cache = new Map();

export class Icons {
	constructor(assetRoots, out) {
		this.roots = assetRoots;
		this.out = out;
		this.items = new Map();
	}
	find(relative) {
		return this.roots.map((root) => path.join(root, relative)).find(existsSync);
	}
	texturePath(id) {
		if (id.includes(':') && !id.startsWith('forgeweave:')) return undefined;
		return this.find(`textures/${local(id)}.png`);
	}
	/** First 16x16 frame of a texture as RGBA. */
	async texture(id) {
		const file = this.texturePath(id);
		if (!file) return undefined;
		return this.read(file);
	}
	async read(file) {
		if (!cache.has(file)) {
			cache.set(
				file,
				(async () => {
					const { data, info } = await sharp(file).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
					const size = info.width;
					return { w: size, h: Math.min(info.height, size), data: data.subarray(0, size * Math.min(info.height, size) * 4) };
				})(),
			);
		}
		return cache.get(file);
	}
	async save(image, relative) {
		const file = path.join(this.out, relative);
		mkdirSync(path.dirname(file), { recursive: true });
		await sharp(image.data, { raw: { width: image.w, height: image.h, channels: 4 } })
			.png({ compressionLevel: 9 })
			.toFile(file);
		return `/icons/${relative}`;
	}
	async finish(kind, material, layer) {
		const file = this.find(`textures/material_finishes/${kind}/${material}/${layer}.png`);
		if (!file) throw new Error(`no finish ${kind}/${material}/${layer}`);
		return this.read(file);
	}
	/** Item model layers, in draw order, without the tool prefix: ["handle", "head", ...]. */
	layers(item) {
		const model = json(this.find(`models/item/${item}.json`) ?? missing(`item model ${item}`));
		return Object.entries(model.textures ?? {})
			.filter(([key]) => /^layer\d+$/.test(key))
			.sort()
			.map(([, id]) => id);
	}
	async tool(item, materialFor) {
		const images = [];
		for (const id of this.layers(item)) {
			const layer = id.split('/').pop().slice(item.length + 1);
			images.push(await this.finish(item, materialFor(layer), layer));
		}
		return compose(images);
	}
	async armor(item, colorFor) {
		const images = [];
		for (const id of this.layers(item)) {
			const layer = id.split('/').pop().slice(item.length + 1);
			const texture = (await this.texture(id)) ?? missing(`texture ${id}`);
			images.push(tint(texture, colorFor(layer)));
		}
		return compose(images);
	}
	blockModel(id) {
		const file = this.find(`models/block/${local(id).replace(/^block\//, '')}.json`);
		return file && json(file);
	}
	async block(id) {
		const model = this.blockModel(id);
		const t = model?.textures;
		if (!t) return undefined;
		const pick = async (...keys) => {
			for (const key of keys) if (t[key]) return this.texture(t[key]);
			return undefined;
		};
		const top = await pick('top', 'end', 'all', 'up');
		const left = await pick('front', 'north', 'side', 'all');
		const right = await pick('side', 'all', 'east');
		return top && left && right ? cube({ top, left, right }) : undefined;
	}
	/** Site path of an item's picture, or null when it has none of ours. */
	async item(id) {
		if (!id.startsWith('forgeweave:')) return null;
		if (!this.items.has(id)) this.items.set(id, await this.drawItem(local(id)));
		return this.items.get(id);
	}
	async drawItem(name) {
		// Leaves, vines and grass are grey in the texture and get their colour from the game.
		if (/_slime_(leaves|vine\w*|grass|tall_grass|fern)$/.test(name)) return null;
		const file = this.find(`models/item/${name}.json`);
		if (!file) return null;
		const model = json(file);
		if (model.textures?.layer0) {
			const images = [];
			for (const [key, id] of Object.entries(model.textures)) {
				if (!/^layer\d+$/.test(key)) continue;
				const image = await this.texture(id);
				if (!image) return null;
				images.push(image);
			}
			return this.save(compose(images), `items/${name}.png`);
		}
		const image = model.parent?.startsWith('forgeweave:block/') ? await this.block(model.parent) : undefined;
		return image ? this.save(image, `items/${name}.png`) : null;
	}
}

function missing(what) {
	throw new Error(`missing ${what}`);
}
export function blank(w, h) {
	return { w, h, data: Buffer.alloc(w * h * 4) };
}
function over(target, i, r, g, b, a) {
	if (a === 0) return;
	const d = target.data;
	const alpha = a / 255;
	const under = (d[i + 3] / 255) * (1 - alpha);
	const total = alpha + under;
	d[i] = (r * alpha + d[i] * under) / total;
	d[i + 1] = (g * alpha + d[i + 1] * under) / total;
	d[i + 2] = (b * alpha + d[i + 2] * under) / total;
	d[i + 3] = total * 255;
}
export function paste(target, image, x, y) {
	for (let j = 0; j < image.h; j++)
		for (let i = 0; i < image.w; i++) {
			const s = (j * image.w + i) * 4;
			over(target, ((y + j) * target.w + x + i) * 4, ...image.data.subarray(s, s + 4));
		}
}
export function compose(images) {
	const out = blank(images[0].w, images[0].h);
	for (const image of images) paste(out, image, 0, 0);
	return out;
}
export function tint(image, hex) {
	const c = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255);
	const out = { ...image, data: Buffer.from(image.data) };
	for (let i = 0; i < out.data.length; i += 4) for (let k = 0; k < 3; k++) out.data[i + k] *= c[k];
	return out;
}
/** Draws one cube at (cx, y0): the top corner of the top face. `a` is half the width, `h` the height. */
export function drawCube(target, faces, cx, y0, a, h, lift = 0) {
	const b = a / 2;
	const put = (face, u, v, x, y, light) => {
		const s = (Math.min(15, Math.floor(v * 16)) * face.w + Math.min(15, Math.floor(u * 16))) * 4;
		const [r, g, bl, al] = face.data.subarray(s, s + 4);
		if (x < 0 || y < 0 || x >= target.w || y >= target.h) return;
		over(target, (y * target.w + x) * 4, r * light, g * light, bl * light, al);
	};
	for (let y = 0; y < 2 * b + h; y++)
		for (let x = -a; x < a; x++) {
			const px = x + 0.5;
			const py = y + 0.5;
			const u = (px / a + py / b) / 2;
			const v = (py / b - px / a) / 2;
			const X = cx + x;
			const Y = Math.round(y0 + y);
			if (faces.top && u >= 0 && u < 1 && v >= 0 && v < 1) put(faces.top, u, v, X, Y, 1);
			else if (px < 0 && faces.left) {
				const t = (py - b - ((px + a) / a) * b) / h;
				if (t >= 0 && t < 1) put(faces.left, (px + a) / a, t, X, Y, 0.82);
			} else if (px >= 0 && faces.right) {
				const t = (py - 2 * b + (px / a) * b) / h;
				if (t >= 0 && t < 1) put(faces.right, px / a, t, X, Y, 0.62);
			}
		}
}
export function cube(faces) {
	const out = blank(128, 144);
	drawCube(out, faces, 64, 0, 64, 80);
	return out;
}

/** Draws a book structure (blocks with x, y, z) as one picture. */
export async function scene(icons, structure, textures, fluid) {
	const [sx, sy, sz] = structure.size;
	const a = 40;
	const b = a / 2;
	const h = 48;
	const out = blank((sx + sz) * a, (sx + sz) * b + sy * h);
	const blocks = [];
	for (const part of structure.structure) {
		const [x0, y0, z0] = part.pos;
		const [x1, y1, z1] = part.endPos ?? part.pos;
		for (let x = x0; x <= x1; x++)
			for (let y = y0; y <= y1; y++)
				for (let z = z0; z <= z1; z++) blocks.push({ x, y, z, block: local(part.block), facing: part.state?.facing });
	}
	const solid = new Set(blocks.map((p) => `${p.x},${p.y},${p.z}`));
	if (fluid)
		for (let x = 1; x < sx - 1; x++)
			for (let z = 1; z < sz - 1; z++)
				if (!solid.has(`${x},1,${z}`)) blocks.push({ x, y: 1, z, fluid: true });
	blocks.sort((p, q) => p.x + p.z + p.y - (q.x + q.z + q.y) || p.y - q.y);
	for (const p of blocks) {
		const cx = (sz + p.x - p.z) * a;
		const top = (p.x + p.z) * b + (sy - 1 - p.y) * h;
		if (p.fluid) {
			drawCube(out, { top: fluid }, cx, top + h * 0.55, a, h);
			continue;
		}
		const faces = await textures(p.block);
		if (!faces) {
			problem(`no texture for ${p.block} in the smeltery picture`);
			continue;
		}
		drawCube(out, { top: faces.top, left: p.facing === 'south' ? faces.front : faces.side, right: faces.side }, cx, top, a, h);
	}
	return out;
}
