-- 建立独立库存库，以图书 ID 标识库存记录，并约束库存不能为负。
CREATE DATABASE IF NOT EXISTS ebook_inventory DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE ebook_inventory;
CREATE TABLE inventory (
 book_id bigint NOT NULL PRIMARY KEY,
 stock int NOT NULL,
 CONSTRAINT ck_inventory_stock CHECK(stock>=0)
) ENGINE=InnoDB;
INSERT INTO inventory(book_id,stock) SELECT id,stock FROM ebook_orders.book;

-- 库存分支的 AT 回滚数据表，Seata 用它恢复发生异常前的库存。
CREATE TABLE undo_log (
 branch_id bigint NOT NULL,
 xid varchar(128) NOT NULL,
 context varchar(128) NOT NULL,
 rollback_info longblob NOT NULL,
 log_status int NOT NULL,
 log_created datetime(6) NOT NULL,
 log_modified datetime(6) NOT NULL,
 UNIQUE KEY ux_undo_log(xid,branch_id)
) ENGINE=InnoDB;
