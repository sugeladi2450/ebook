import assert from 'node:assert/strict';
import {readFileSync, statSync} from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const summary = [];
for (let assignment = 5; assignment <= 12; assignment++) {
  const file = path.join(root, 'docs/coursework/evidence', `作业${assignment}.md`);
  const markdown = readFileSync(file, 'utf8');
  let links = 0, ranges = 0;
  for (const [, label, url] of markdown.matchAll(/\[([^\]]+)\]\(([^)]+)\)/g)) {
    if (/^(https?:|#)/.test(url)) continue;
    const [relative, fragment] = url.split('#');
    const target = path.resolve(path.dirname(file), relative);
    assert.ok(statSync(target).isFile(), `${file}: 文件不存在 ${url}`);
    if (fragment) {
      const match = /^L(\d+)(?:-L(\d+))?$/.exec(fragment);
      assert.ok(match, `${file}: 非法行号锚点 ${url}`);
      const lines = readFileSync(target, 'utf8').replace(/\r\n/g, '\n').split('\n');
      if (lines.at(-1) === '') lines.pop();
      const start = Number(match[1]), end = Number(match[2] ?? match[1]);
      assert.ok(start >= 1 && end >= start && end <= lines.length, `${file}: 行号越界 ${url}`);
      if (label.includes("#L")) assert.ok(label.endsWith(`#${fragment}`), `${file}: 显示行号与目标不一致 ${label}`);
      ranges++;
    }
    links++;
  }
  summary.push({assignment, links, lineRanges: ranges});
}
console.log(JSON.stringify({passed: true, totalLinks: summary.reduce((n, x) => n + x.links, 0), guides: summary}, null, 2));
