import { API_BASE_URL, requestJson } from "../apiClient";
import { buildOrderFromApi, buildOrdersFromApi } from "./orderDataService";

function buildOrderQuery(params) {
  const searchParams = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== "") {
      searchParams.set(key, String(value));
    }
  });
  return searchParams.toString();
}

export async function fetchOrders(userId, filters = {}) {
  const query = buildOrderQuery({
    userId,
    startDate: filters.startDate,
    endDate: filters.endDate,
    bookName: filters.bookName,
  });
  const orders = await requestJson(`/api/orders?${query}`);
  return buildOrdersFromApi(orders);
}

export async function fetchAdminOrders(adminId, filters = {}) {
  const query = buildOrderQuery({
    adminId,
    startDate: filters.startDate,
    endDate: filters.endDate,
    bookName: filters.bookName,
  });
  const orders = await requestJson(`/api/admin/orders?${query}`);
  return buildOrdersFromApi(orders);
}

export async function checkoutCart(userId, cartItemIds = [], shippingAddressId) {
  const order = await requestJson("/api/orders", {
    method: "POST",
    body: JSON.stringify({ userId, cartItemIds, shippingAddressId }),
  });
  return buildOrderFromApi(await resolveQueuedOrder(order));
}

export async function directCheckout(userId, bookId, number = 1, shippingAddressId) {
  const order = await requestJson("/api/orders/direct", {
    method: "POST",
    body: JSON.stringify({ userId, bookId, number, shippingAddressId }),
  });
  return buildOrderFromApi(await resolveQueuedOrder(order));
}


async function resolveQueuedOrder(response) {
  if (response.status !== "QUEUED" || !response.streamUrl) return response;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 120000);
  try {
    const token = window.localStorage.getItem("bookstore.token");
    const stream = await fetch(`${API_BASE_URL}${response.streamUrl}`, {
      headers: { Authorization: `Bearer ${token}`, Accept: "text/event-stream" },
      signal: controller.signal,
    });
    if (!stream.ok) throw new Error(`订单状态连接失败 (${stream.status})`);
    const reader = stream.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true }).replace(/\r/g, "");
      let end;
      while ((end = buffer.indexOf("\n\n")) >= 0) {
        const event = buffer.slice(0, end); buffer = buffer.slice(end + 2);
        const data = event.split("\n").filter(line => line.startsWith("data:")).map(line => line.slice(5).trim()).join("\n");
        if (!data) continue;
        const result = JSON.parse(data);
        if (result.status === "SUCCEEDED") return result.order;
        if (result.status === "FAILED") throw new Error(result.error || "订单处理失败");
      }
    }
    throw new Error("订单状态连接已断开，请到订单页确认结果");
  } finally { clearTimeout(timeout); controller.abort(); }
}
