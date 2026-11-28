USE ebook_orders;
-- Snapshot-only report avoids joining users and book.
SELECT o.id,o.created_at,o.user_nickname,i.book_title,i.price,i.number,
       i.price*i.number AS subtotal_in_cents
FROM order_tbl o JOIN order_item i ON i.order_id=o.id
ORDER BY o.id DESC,i.id;
