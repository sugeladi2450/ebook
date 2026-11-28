import assert from 'node:assert/strict';

// mysql --batch --raw emits 12 tab-separated columns for traditional EXPLAIN.
// Ignore COUNT, SHOW INDEX and the EXPLAIN ANALYZE tree in the same output.
export function parseExplainRows(output) {
  return output.split(/\r?\n/)
    .map(line => line.split('\t'))
    .filter(cols => cols.length >= 12 && /^\d+$/.test(cols[0]) && cols[1] === 'SIMPLE' && cols[2] === 'book')
    .map(cols => ({
      type: cols[4], key: cols[6], estimatedRows: Number(cols[9]),
      extra: cols.slice(11).join('\t').trim(),
      flags: cols.slice(11).join('\t').split(';').map(flag => flag.trim()),
    }));
}

export function verifyAssignment8Plan(output, exactCount) {
  assert.equal(Number(exactCount), 100000, '图书精确行数必须为 100000');
  const plans = parseExplainRows(output);
  assert.equal(plans.length, 3, '必须有 ICP、覆盖索引、忽略索引三条传统 EXPLAIN 计划');
  const [icp, covering, control] = plans;
  for (const plan of [icp, covering]) {
    assert.equal(plan.type, 'range', '前两条查询应采用索引范围扫描');
    assert.equal(plan.key, 'idx_category_price', '前两条查询应采用类别价格复合索引');
  }
  assert.ok(icp.flags.includes('Using index condition'), '第一条计划必须启用 ICP');
  // Exact Extra flag comparison: "Using index condition" is NOT "Using index".
  assert.ok(covering.flags.includes('Using index'), '第二条计划必须含独立的 Using index 覆盖索引标记');
  assert.equal(control.type, 'ALL', 'IGNORE INDEX 对照必须为全表扫描');
  assert.equal(control.key, 'NULL', '全表扫描对照不应选用索引');
  return plans;
}
