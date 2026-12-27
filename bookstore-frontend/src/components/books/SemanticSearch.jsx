import { useState } from "react";
import { Link } from "react-router-dom";
import { requestJson } from "../../services/apiClient";
import "./SemanticSearch.css";

export default function SemanticSearch() {
  const [results, setResults] = useState([]);
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);

  async function search(event) {
    event.preventDefault();
    const params = new URLSearchParams(new FormData(event.currentTarget));
    if (!params.get("q").trim()) return;
    if (!params.get("maxPrice")) params.delete("maxPrice");
    setBusy(true);
    setResults([]);
    setMessage("正在检索…");
    try {
      const hits = await requestJson("/api/books/semantic-search?" + params);
      setResults(hits);
      setMessage(hits.length ? "" : "没有符合条件的书，请放宽筛选条件。");
    } catch {
      setMessage("语义检索暂不可用，请稍后再试。");
    } finally {
      setBusy(false);
    }
  }

  return <section className="semantic" aria-label="AI 语义搜书">
    <h2>AI 语义搜书</h2>
    <form onSubmit={search}>
      <input name="q" aria-label="阅读需求" placeholder="描述你想读的内容，不必记住书名" required maxLength={300}/>
      <select name="category" aria-label="分类">
        <option value="">全部分类</option>
        {["计算机","科幻","文学","小说","经济学","心理学"].map(c => <option key={c}>{c}</option>)}
      </select>
      <input name="maxPrice" type="number" min="0" max="10000000" step="0.01" placeholder="最高价（元）" aria-label="最高价"/>
      <button disabled={busy}>灵感找书</button>
    </form>
    {message && <p role="status">{message}</p>}
    <div className="semantic-hits">
      {results.map(hit => <Link key={hit.book_id} to={`/books/${hit.book_id}`}>
        <small>{hit.category} · 余弦相似度 {Number(hit.distance).toFixed(4)}</small>
        <strong>{hit.title}</strong>
        <span>{hit.intro}</span>
        <b>¥{(hit.price / 100).toFixed(2)}</b>
      </Link>)}
    </div>
  </section>;
}
