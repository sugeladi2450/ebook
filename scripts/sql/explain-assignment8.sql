-- 先确认实验表的精确行数与索引列顺序，再对比三条查询计划。
USE ebook_index_lab;
SELECT COUNT(*) AS exact_book_count FROM book;
SHOW INDEX FROM book;
-- range query, ICP: description is not in the index and requires clustered row lookup.
-- 查询书名和正文时可使用索引条件下推，返回这些字段仍需读取完整记录。
EXPLAIN SELECT id,title,description FROM book
 WHERE category='category-3' AND price BETWEEN 5000 AND 10000;
-- covering query: secondary leaves contain category, price and primary key id.
-- 此查询只读取索引可提供的列，用于观察覆盖索引。
EXPLAIN SELECT id,category,price FROM book
 WHERE category='category-3' AND price BETWEEN 5000 AND 10000;
-- control: intentionally ignore the index to demonstrate ALL.
-- 排除实验复合索引作为对照。传统 EXPLAIN 的 rows 是估算值。
EXPLAIN SELECT id,title,description FROM book IGNORE INDEX(idx_category_price)
 WHERE category='category-3' AND price BETWEEN 5000 AND 10000;
-- EXPLAIN ANALYZE 会实际执行查询，报告实际返回行数与耗时。
EXPLAIN ANALYZE SELECT id,category,price FROM book
 WHERE category='category-3' AND price BETWEEN 5000 AND 10000;
