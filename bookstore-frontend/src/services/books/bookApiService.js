import { buildBookFromApi, buildBooksFromApi } from "./bookDataService";
import { requestJson } from "../apiClient";

/**
 * 获取所有图书（不分页）
 */
export async function fetchBooks() {
  const result = await requestJson("/api/books?page=1&size=100");
  // 后端返回结构 { data: { items, totalItems, ... }, slow, thread }
  const pageData = result.data ?? result;
  const books = Array.isArray(pageData) ? pageData : (pageData.items ?? []);
  return buildBooksFromApi(books);
}

/**
 * 分页获取图书列表（支持分类过滤和关键词搜索）
 */
export async function fetchBooksPaged(page = 1, size = 10, category = "", keyword = "") {
  const params = new URLSearchParams();
  params.set("page", String(page));
  params.set("size", String(size));
  if (category) params.set("category", category);
  if (keyword) params.set("keyword", keyword);
  return requestJson(`/api/books?${params.toString()}`);
}

/**
 * 根据 ID 获取单本图书详情
 */
export async function fetchBookById(bookId) {
  const book = await requestJson(`/api/books/${encodeURIComponent(bookId)}`);
  return buildBookFromApi(book);
}
