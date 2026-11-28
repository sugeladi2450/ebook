import test from 'node:test';
import assert from 'node:assert/strict';
import {parseExplainRows, verifyAssignment8Plan} from '../lib/assignment8-plan.mjs';

const row = (type, key, extra, estimate = 1350) =>
  ['1', 'SIMPLE', 'book', 'NULL', type, key, key, '262', 'NULL', estimate, '100.00', extra].join('\t');
const fixture = (covering = 'Using where; Using index') => [
  '100000',
  'book\t1\tidx_category_price\t1\tcategory\tA\t20',
  row('range', 'idx_category_price', 'Using index condition; Using MRR'),
  row('range', 'idx_category_price', covering),
  row('ALL', 'NULL', 'Using where', 162702),
  '-> Covering index range scan on book using idx_category_price',
].join('\n');

test('真实批处理输出结构能分离三条计划，估算行数可大于精确行数', () => {
  const plans = verifyAssignment8Plan(fixture(), '100000');
  assert.equal(plans[2].estimatedRows, 162702);
});
test('只有 ICP 标记时不能冒充覆盖索引', () => {
  assert.throws(() => verifyAssignment8Plan(fixture('Using index condition'), 100000), /覆盖索引标记/);
});
test('Using index 作为独立标记且含空格时可正确识别', () => {
  assert.doesNotThrow(() => verifyAssignment8Plan(fixture(' Using index ; Using where '), 100000));
});
test('没有使用预期复合索引时不能通过', () => {
  assert.throws(() => verifyAssignment8Plan(fixture().replaceAll('idx_category_price', 'other_index'), 100000), /类别价格复合索引/);
});
test('缺失对照计划时不能通过', () => {
  const output = fixture().split('\n').filter(line => !line.includes('\tALL\t')).join('\n');
  assert.throws(() => verifyAssignment8Plan(output, 100000), /三条传统/);
});
test('精确行数不正确时不能通过', () => {
  assert.throws(() => verifyAssignment8Plan(fixture(), 99999), /精确行数/);
});
test('支持 Windows 换行且忽略统计和 ANALYZE 文本', () => {
  assert.equal(parseExplainRows(fixture().replaceAll('\n', '\r\n')).length, 3);
});
