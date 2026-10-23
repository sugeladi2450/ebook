// OpenAPI 3.0 规范自检脚本：JSON 合法性 + $ref 解析 + 路径参数名与模板一致性 + 基础结构检查
const fs = require('fs');
const path = 'D:/项目/ebook/openapi.json';
const raw = fs.readFileSync(path, 'utf8');
let doc;
try {
  doc = JSON.parse(raw);
  console.log('[PASS] JSON 语法合法');
} catch (e) {
  console.error('[FAIL] JSON 解析失败:', e.message);
  process.exit(1);
}

const errors = [];
const warnings = [];

// 1. openapi 版本
if (!/^3\.0\.\d+$/.test(doc.openapi || '')) errors.push('openapi 字段必须是 3.0.x');
else console.log('[PASS] openapi =', doc.openapi);

// 2. info
for (const k of ['title', 'version']) {
  if (!doc.info || !doc.info[k]) errors.push('info 缺少 ' + k);
}
console.log('[PASS] info.title =', doc.info.title, '/ version =', doc.info.version);

// 3. servers
if (!Array.isArray(doc.servers) || doc.servers.length === 0) warnings.push('未定义 servers');

// 4. 收集 components.schemas
const schemas = (doc.components && doc.components.schemas) || {};

// 5. 遍历 paths 检查
const templateRe = /\{([^}]+)\}/g;
let opCount = 0;
const METHODS = ['get', 'post', 'put', 'patch', 'delete', 'head', 'options', 'trace'];
for (const [p, item] of Object.entries(doc.paths || {})) {
  // 路径必须以 / 开头
  if (!p.startsWith('/')) errors.push('路径未以 / 开头: ' + p);
  for (const m of METHODS) {
    const op = item[m];
    if (!op) continue;
    opCount++;
    if (!op.operationId) warnings.push(`${m.toUpperCase()} ${p} 缺少 operationId`);
    if (!op.responses || Object.keys(op.responses).length === 0) {
      errors.push(`${m.toUpperCase()} ${p} 没有定义 responses`);
    }
    // responses 状态码格式
    for (const code of Object.keys(op.responses || {})) {
      if (!/^[1-5](\d{2}|XX)$/.test(code)) errors.push(`${m.toUpperCase()} ${p} 非法状态码: ${code}`);
    }
    // 路径参数名必须与模板一致
    const tplVars = [...p.matchAll(templateRe)].map(x => x[1]);
    const declared = (op.parameters || []).filter(x => x.in === 'path').map(x => x.name);
    for (const v of tplVars) {
      if (!declared.includes(v)) errors.push(`${m.toUpperCase()} ${p} 模板变量 {${v}} 未声明为 path 参数`);
    }
    for (const d of declared) {
      if (!tplVars.includes(d)) errors.push(`${m.toUpperCase()} ${p} 声明了模板中不存在的 path 参数: ${d}`);
      const param = (op.parameters || []).find(x => x.in === 'path' && x.name === d);
      if (param && param.required !== true) errors.push(`${m.toUpperCase()} ${p} path 参数 ${d} 必须 required: true`);
    }
    // 写操作必须标注 security（图书管理要求）
    if (['post', 'put', 'patch', 'delete'].includes(m) && !op.security && !p.startsWith('/api/auth')) {
      warnings.push(`${m.toUpperCase()} ${p} 写操作未声明 security`);
    }
  }
}
console.log('[PASS] 共', Object.keys(doc.paths || {}).length, '个路径 /', opCount, '个操作');

// 6. $ref 解析检查（递归）
const refRe = /^#\/components\/([^/]+)\/(.+)$/;
function walk(node, where) {
  if (Array.isArray(node)) { node.forEach((n, i) => walk(n, where + '[' + i + ']')); return; }
  if (node && typeof node === 'object') {
    for (const [k, v] of Object.entries(node)) {
      if (k === '$ref' && typeof v === 'string') {
        const mm = v.match(refRe);
        if (!mm) { errors.push('非标准 $ref: ' + v + ' @ ' + where); continue; }
        const bucket = doc.components && doc.components[mm[1]];
        if (!bucket || !(mm[2] in bucket)) errors.push('$ref 无法解析: ' + v + ' @ ' + where);
      } else walk(v, where + '.' + k);
    }
  }
}
walk(doc, '$');
console.log('[PASS] $ref 检查完成');

// 7. 作业核心要求检查
const books = doc.paths['/api/books'];
if (!books || !books.get) errors.push('缺少 GET /api/books');
if (!books || !books.post) errors.push('缺少 POST /api/books');
if (!doc.paths['/api/books/{id}'] || !doc.paths['/api/books/{id}'].get) errors.push('缺少 GET /api/books/{id}');
if (!doc.paths['/api/books/{bookId}'] || !doc.paths['/api/books/{bookId}'].put) errors.push('缺少 PUT /api/books/{bookId}');
if (books && books.get) {
  const names = (books.get.parameters || []).map(x => x.name);
  for (const need of ['page', 'size', 'category']) {
    if (!names.includes(need)) errors.push('GET /api/books 缺少查询参数: ' + need);
  }
}
if (books && books.post) {
  const codes = Object.keys(books.post.responses);
  for (const need of ['201', '400', '401', '403']) {
    if (!codes.includes(need)) errors.push('POST /api/books 缺少状态码: ' + need);
  }
}
console.log('[PASS] 作业核心接口检查完成');

console.log('\n===== 结果 =====');
if (warnings.length) { console.log('WARNINGS:'); warnings.forEach(w => console.log('  [warn]', w)); }
if (errors.length) { console.log('ERRORS:'); errors.forEach(e => console.log('  [fail]', e)); process.exit(1); }
console.log('全部检查通过：' + (warnings.length ? warnings.length + ' 条警告' : '无警告无错误'));
