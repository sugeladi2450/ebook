export const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080"
).replace(/\/$/, "");

export async function requestJson(path, options = {}) {
  // 自动从 localStorage 读 token，加到请求头里
  const token = window.localStorage.getItem("bookstore.token");
  const headers = {
    "Content-Type": "application/json",
    ...(options.headers ?? {}),
  };
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    mode: "cors",
    headers,
    ...options,
  });

  if (!response.ok) {
    // 401 未授权：清除登录状态并跳回登录页
    if (response.status === 401) {
      window.localStorage.removeItem("bookstore.token");
      window.localStorage.removeItem("bookstore.currentUser");
      window.location.assign("/login");
      throw new Error("登录已过期，请重新登录");
    }

    let message = `Request failed with status ${response.status}`;
    try {
      const text = await response.text();
      if (text) {
        try {
          const errorBody = JSON.parse(text);
          const details = errorBody.details ? Object.values(errorBody.details) : [];
          message = details[0] ?? errorBody.message ?? message;
        } catch {
          message = text;
        }
      }
    } catch {
    }
    throw new Error(message);
  }

  if (response.status === 204) {
    return null;
  }

  return response.json();
}
