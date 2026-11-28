-- Separate benchmark schema: never inserts 100k mock books into the user's catalog.
CREATE DATABASE IF NOT EXISTS ebook_index_lab DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE ebook_index_lab;
-- 实验图书表与业务书目分库，复合索引先按类别、再按价格组织。
CREATE TABLE book (
 id bigint NOT NULL PRIMARY KEY,
 title varchar(255) NOT NULL,
 category varchar(64) NOT NULL,
 price int NOT NULL COMMENT '人民币分',
 description text,
 CONSTRAINT ck_price CHECK(price>=0),
 INDEX idx_category_price(category,price)
) ENGINE=InnoDB;
-- 五组 0 至 9 的数字做笛卡尔积，生成 10 万条可重复的模拟数据。
INSERT INTO book(id,title,category,price,description)
WITH digit AS (SELECT 0 AS n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9)
SELECT n+1,CONCAT('模拟图书',n+1),CONCAT('category-',MOD(n,20)),
       1000+MOD(FLOOR(n/20)*37,19000),REPEAT('模拟内容',20)
FROM (SELECT a.n+10*b.n+100*c.n+1000*d.n+10000*e.n AS n
 FROM digit a CROSS JOIN digit b CROSS JOIN digit c CROSS JOIN digit d CROSS JOIN digit e) numbers;
ANALYZE TABLE book;
