import { requestJson } from "../apiClient";

function normalizeBookPayload(values) {
  return {
    title: values.title?.trim(),
    author: values.author?.trim(),
    cover: values.cover?.trim() || null,
    isbn: values.isbn?.trim() || null,
    stock: values.stock == null ? undefined : Number(values.stock),
    description: values.description?.trim() || undefined,
    price: Number(values.price ?? 0),
    tag: values.tag?.trim() || null,
  };
}

/**
 * 获取所有图书（管理员用）
 */
export function fetchAdminBooks(keyword = "") {
  const params = new URLSearchParams();
  if (keyword) params.set("keyword", keyword);
  const query = params.toString();
  return requestJson(`/api/books/admin${query ? `?${query}` : ""}`);
}

/**
 * 添加新书
 */
export function createAdminBook(values) {
  return requestJson("/api/books", {
    method: "POST",
    body: JSON.stringify(normalizeBookPayload(values)),
  });
}

/**
 * 更新图书信息
 */
export function updateAdminBook(bookId, values) {
  return requestJson(`/api/books/${encodeURIComponent(bookId)}`, {
    method: "PUT",
    body: JSON.stringify(normalizeBookPayload(values)),
  });
}

/**
 * 删除图书
 */
export function deleteAdminBook(bookId) {
  return requestJson(`/api/books/${encodeURIComponent(bookId)}`, {
    method: "DELETE",
  });
}

/**
 * 更新库存
 */
export function updateAdminBookStock(bookId, stock) {
  return requestJson(`/api/books/${encodeURIComponent(bookId)}/stock`, {
    method: "PATCH",
    body: JSON.stringify({ stock: Number(stock) }),
  });
}
