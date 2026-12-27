import assert from "node:assert/strict";

const base = process.env.GATEWAY_URL ?? "http://127.0.0.1:8088";
let token;
async function api(path, body) {
  const res = await fetch(base + "/api/" + path, {
    method: body ? "POST" : "GET",
    headers: { "Content-Type": "application/json", ...(token && {Authorization: "Bearer " + token}) },
    body: body && JSON.stringify(body),
    signal: AbortSignal.timeout(15000),
  });
  assert.equal(res.status, 200, path);
  return res.json();
}

const { data } = await api("books?page=1&size=10");
assert.ok(data.items.length);
const book = data.items[0];
const detail = await api("books/" + book.id);
assert.ok(Number.isInteger(detail.stock) && detail.stock >= 0);
assert.equal(detail.stock, book.stock);
const reviews = await api("reviews/" + book.id);
assert.ok(reviews.reviewCount >= reviews.items.length && reviews.totalReplies >= 0);
const session = await api("auth/login", {
  username: process.env.DEMO_USER ?? "coursework", password: process.env.DEMO_PASSWORD ?? "admin123"
});
token = session.token;
assert.ok(token);
const cart = await api("cart?userId=" + session.user.id);
for (const item of cart) {
  const row = data.items.find(b => b.id === item.book.id);
  if (row) assert.equal(row.stock, item.book.stock);
}
const friends = await api("recommend/books");
assert.ok(Array.isArray(friends));
assert.equal(new Set(friends.map(b => b.bookId)).size, friends.length);
const params = new URLSearchParams({q:"太空入侵", category:"科幻", maxPrice:"45", k:"3"});
const hits = await api("books/semantic-search?" + params);
assert.ok(hits.length > 0 && hits.length <= 3);
assert.ok(hits.every(b => b.category === "科幻" && b.price <= 4500 && Number.isFinite(b.distance)));
console.log({ stock: detail.stock, reviews: reviews.reviewCount, cart: cart.length,
  recommendations: friends.map(b => b.bookId), semantic: hits.map(b => b.title) });
