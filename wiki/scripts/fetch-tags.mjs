// Fetches the release tags the wiki reads and nothing else, so a shallow checkout is enough.
import { execFileSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { git, newestTags } from './lib.mjs';

const repo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const remote = git(repo, 'ls-remote', '--tags', '--refs', 'origin', 'mc*').split('\n').map((line) => line.split('refs/tags/')[1]);
const have = new Set(git(repo, 'tag', '--list', 'mc*').split('\n'));
const wanted = [...newestTags(remote), ...newestTags(remote, 'fabric')].map((r) => r.tag).filter((tag) => !have.has(tag));
if (wanted.length) {
	const shallow = git(repo, 'rev-parse', '--is-shallow-repository') === 'true' ? ['--depth=1'] : [];
	execFileSync('git', ['-C', repo, 'fetch', '--no-tags', ...shallow, 'origin', ...wanted.map((tag) => `refs/tags/${tag}:refs/tags/${tag}`)], { stdio: 'inherit' });
}
console.log(wanted.length ? `fetched ${wanted.join(', ')}` : 'every release tag is here');
