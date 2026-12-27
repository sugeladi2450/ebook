import { useEffect, useState } from "react";
import { Alert, Button, Input, Pagination, Rate, Spin, Tag, message } from "antd";
import { Link } from "react-router-dom";
import { requestJson } from "../../services/apiClient";
import { getCurrentUser } from "../../services/auth/authService";
import "./BookReviews.css";

export default function BookReviews({ bookId }) {
  const endpoint = "/api/reviews/" + bookId;
  const [page, setPage] = useState(1);
  const [version, refresh] = useState(0);
  const [data, setData] = useState(null);
  const [error, setError] = useState(false);
  const [rating, setRating] = useState(5);
  const [text, setText] = useState("");
  const [replyId, setReplyId] = useState(null);
  const [reply, setReply] = useState("");
  const [saving, setSaving] = useState(false);
  const signedIn = !!getCurrentUser();

  useEffect(() => {
    const controller = new AbortController();
    setError(false);
    requestJson(endpoint + "?page=" + page, { signal: controller.signal })
      .then(setData)
      .catch(() => { if (!controller.signal.aborted) setError(true); });
    return () => controller.abort();
  }, [endpoint, page, version]);

  async function send(id) {
    if (saving) return;
    setSaving(true);
    try {
      await requestJson(id ? endpoint + "/" + id + "/replies" : endpoint, {
        method: "POST",
        body: JSON.stringify(id ? { text: reply } : { text, rating }),
      });
      if (id) {
        setReply("");
        setReplyId(null);
      } else {
        setText("");
        setRating(5);
        setPage(1);
      }
      setData(null);
      refresh(v => v + 1);
    } catch (e) {
      message.error(e.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="book-reviews">
      <h2>读者书评</h2>
      {error ? <Alert type="warning" message="书评暂时无法加载"
        action={<Button onClick={() => refresh(v => v + 1)}>重试</Button>} /> :
        !data ? <Spin /> : <>
          <p>{data.reviewCount ? data.averageRating.toFixed(1) + " 分 · " + data.reviewCount +
            " 条书评 · " + data.totalReplies + " 条回复" : "暂无书评，来分享你的阅读感受吧。"}</p>
          {signedIn ? <div className="review-editor">
            <Rate allowClear={false} value={rating} onChange={setRating} />
            <Input.TextArea maxLength={1000} rows={3} placeholder="写下你的阅读感受"
              value={text} onChange={e => setText(e.target.value)} />
            <Button type="primary" disabled={!text.trim() || saving} onClick={() => send()}>发表书评</Button>
          </div> : <Link to="/login">登录后参与讨论</Link>}
          {data.items.map(item => <div className="review-row" key={item._id}>
            <strong>{item.reviewer} · {item.rating} 分 </strong>
            {item.verifiedPurchase && <Tag color="green">已购</Tag>}
            <p>{item.text}</p>
            {item.replies.map((r, i) => <div key={i} className="review-reply">
              <strong>{r.reviewer}</strong>　{r.text}
            </div>)}
            {signedIn && <Button type="link" disabled={saving} onClick={() => {
              setReplyId(replyId === item._id ? null : item._id);
              setReply("");
            }}>{replyId === item._id ? "取消" : "回复"}</Button>}
            {replyId === item._id && <div className="review-editor">
              <Input maxLength={500} placeholder="写回复" value={reply} onChange={e => setReply(e.target.value)} />
              <Button disabled={!reply.trim() || saving} onClick={() => send(item._id)}>发送回复</Button>
            </div>}
          </div>)}
          <Pagination hideOnSinglePage showSizeChanger={false} current={page} pageSize={10}
            total={data.reviewCount} onChange={n => { setData(null); setReplyId(null); setPage(n); }} />
        </>}
    </section>
  );
}
