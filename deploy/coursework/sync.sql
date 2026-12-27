USE ebook_orders;
-- Changes are recorded atomically with MySQL writes, including Seata compensating SQL.
-- A newer revision survives acknowledgement of an older batch.
CREATE TABLE IF NOT EXISTS catalog_change (
  book_id BIGINT PRIMARY KEY,
  revision CHAR(36) NOT NULL,
  changed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);
CREATE TABLE IF NOT EXISTS purchase_change (
  item_id BIGINT PRIMARY KEY,
  revision CHAR(36) NOT NULL
);
CREATE TRIGGER IF NOT EXISTS book_insert_sync AFTER INSERT ON book FOR EACH ROW
  REPLACE INTO catalog_change(book_id,revision) VALUES(NEW.id,UUID());
CREATE TRIGGER IF NOT EXISTS book_update_sync AFTER UPDATE ON book FOR EACH ROW
  REPLACE INTO catalog_change(book_id,revision) VALUES(NEW.id,UUID());
CREATE TRIGGER IF NOT EXISTS book_delete_sync AFTER DELETE ON book FOR EACH ROW
  REPLACE INTO catalog_change(book_id,revision) VALUES(OLD.id,UUID());
CREATE TRIGGER IF NOT EXISTS purchase_insert_sync AFTER INSERT ON order_item FOR EACH ROW
  REPLACE INTO purchase_change VALUES(NEW.id,UUID());

-- Backfill existing orders once; later inserts are captured by the trigger.
CREATE TABLE IF NOT EXISTS projection_migration (name VARCHAR(64) PRIMARY KEY);
START TRANSACTION;
INSERT IGNORE INTO purchase_change
  SELECT id, UUID() FROM order_item
  WHERE NOT EXISTS (SELECT 1 FROM projection_migration WHERE name='purchases-v1');
INSERT IGNORE INTO projection_migration VALUES ('purchases-v1');
COMMIT;
