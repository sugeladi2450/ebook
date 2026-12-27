USE ebook_orders;
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS projection_migration (name VARCHAR(64) PRIMARY KEY);
START TRANSACTION;
SET @seed_books = NOT EXISTS (SELECT 1 FROM projection_migration WHERE name='books-v1');
INSERT INTO book(id,title,author,tag,intro,price,list_desc,cover)
SELECT 10,'三体','刘慈欣','科幻','外星舰队正驶向地球，人类能否在黑暗森林法则下保全自己的文明？',4500,'宇宙深处的危机',''
WHERE @seed_books AND NOT EXISTS (SELECT 1 FROM book WHERE id=10 AND title='三体');
INSERT INTO book(id,title,author,tag,intro,price,list_desc,cover)
SELECT 11,'数据密集型应用系统设计','马丁·克莱普曼','计算机','从复制、分区与事务入手，理解分布式存储的可靠性和一致性。',9900,'理解数据系统的设计取舍',''
WHERE @seed_books AND NOT EXISTS (SELECT 1 FROM book WHERE id=11 AND title='数据密集型应用系统设计');
INSERT INTO book(id,title,author,tag,intro,price,list_desc,cover)
SELECT 12,'活着','余华','文学','福贵历经家人离世，在苦难中依旧顽强生活。',3200,'福贵的一生',''
WHERE @seed_books AND NOT EXISTS (SELECT 1 FROM book WHERE id=12 AND title='活着');
INSERT INTO ebook_inventory.inventory(book_id,stock)
SELECT b.id,b.stock FROM book b
LEFT JOIN ebook_inventory.inventory i ON i.book_id=b.id
WHERE i.book_id IS NULL;
INSERT IGNORE INTO projection_migration VALUES ('books-v1');
COMMIT;
