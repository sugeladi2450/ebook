import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { requestJson } from "../../services/apiClient";
import { getCurrentUser } from "../../services/auth/authService";
import "./FriendRecommendations.css";

export default function FriendRecommendations() {
  const username = getCurrentUser()?.username;
  const [result, setResult] = useState(null);

  useEffect(() => {
    if (!username) return;
    const controller = new AbortController();
    requestJson("/api/recommend/books", { signal: controller.signal })
      .then((books) => setResult({ username, books }))
      .catch(() => {
        if (!controller.signal.aborted) setResult({ username, error: true });
      });
    return () => controller.abort();
  }, [username]);

  if (!username) return null;
  const current = result?.username === username ? result : null;

  return (
    <section className="friend-reads" aria-labelledby="friend-reads-heading">
      <h2 id="friend-reads-heading">好友在读</h2>
      {!current && <p role="status">正在加载好友推荐…</p>}
      {current?.error && <p role="status">暂时无法加载好友推荐。</p>}
      {current?.books?.length === 0 && <p>暂无好友购书推荐。</p>}
      {current?.books?.length > 0 && (
        <ul className="friend-reads__list">
          {current.books.map(({ bookId, title, friendPurchaseCount }) => (
            <li key={bookId}>
              <Link to={`/books/${bookId}`} className="friend-reads__link">
                <span>{title}</span>
                <span className="friend-reads__count">{friendPurchaseCount} 位好友购买</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
