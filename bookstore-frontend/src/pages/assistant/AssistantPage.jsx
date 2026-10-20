import { RobotOutlined, SendOutlined, ToolOutlined } from "@ant-design/icons";
import { Alert, Button, Input, Tag } from "antd";
import { useMemo, useState } from "react";
import usePageTitle from "../../hooks/usePageTitle";
import { sendAssistantMessage } from "../../services/assistant/assistantApiService";

const { TextArea } = Input;

const EXAMPLE_QUESTION =
  "帮我查一下 ISBN 为 9787208194601 的书还有多少本，顺便看看别家卖多少钱";

const WELCOME_MESSAGE = {
  id: "welcome",
  role: "assistant",
  content: "你好！我可以查询本店实时库存，也可以查询模拟竞争对手价格。请告诉我 ISBN。",
  toolCalls: [],
};

function ToolTrace({ trace }) {
  const success = trace.status === "success";

  return (
    <details className="assistant-tool" open>
      <summary className="assistant-tool__summary">
        <ToolOutlined aria-hidden="true" />
        <span>Function Call</span>
        <code>{trace.name}</code>
        <Tag color={success ? "success" : "error"}>
          {success ? "执行成功" : "执行异常"}
        </Tag>
      </summary>
      <div className="assistant-tool__content">
        <div>
          <span className="assistant-tool__label">函数参数</span>
          <pre>{JSON.stringify(trace.arguments, null, 2)}</pre>
        </div>
        <div>
          <span className="assistant-tool__label">函数返回</span>
          <pre>{JSON.stringify(trace.result, null, 2)}</pre>
        </div>
      </div>
    </details>
  );
}

export default function AssistantPage({ siteName }) {
  const [messages, setMessages] = useState([WELCOME_MESSAGE]);
  const [draft, setDraft] = useState("");
  const [sending, setSending] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  usePageTitle(`${siteName} - 智能助手`);

  const canSend = useMemo(
    () => draft.trim().length > 0 && !sending,
    [draft, sending],
  );

  async function submitMessage(event) {
    event?.preventDefault();
    const question = draft.trim();
    if (!question || sending) {
      return;
    }

    const userMessage = {
      id: `user-${Date.now()}`,
      role: "user",
      content: question,
      toolCalls: [],
    };
    setMessages((current) => [...current, userMessage]);
    setDraft("");
    setErrorMessage("");
    setSending(true);

    try {
      const response = await sendAssistantMessage(question);
      setMessages((current) => [
        ...current,
        {
          id: `assistant-${Date.now()}`,
          role: "assistant",
          content: response.reply,
          toolCalls: response.toolCalls ?? [],
        },
      ]);
    } catch (error) {
      setErrorMessage(error.message || "智能助手请求失败，请稍后重试");
    } finally {
      setSending(false);
    }
  }

  function handleKeyDown(event) {
    if (event.key === "Enter" && !event.shiftKey) {
      event.preventDefault();
      submitMessage();
    }
  }

  function useExample() {
    setDraft(EXAMPLE_QUESTION);
    setErrorMessage("");
  }

  return (
    <section className="assistant-page" aria-label="书店智能助手">
      <header className="assistant-page__header">
        <div className="assistant-page__icon" aria-hidden="true">
          <RobotOutlined />
        </div>
        <div>
          <h1 className="assistant-page__title">书店智能助手</h1>
          <p className="assistant-page__subtitle">
            模型会按需调用库存查询和模拟竞品价格查询，并展示完整 Function Calling 轨迹。
          </p>
        </div>
      </header>

      <div className="assistant-demo-bar">
        <span>演示 ISBN：9787208194601</span>
        <Button type="link" onClick={useExample}>填入示例问题</Button>
        <span className="assistant-demo-bar__hint">异常演示：非法 ISBN 或 00000（模拟超时）</span>
      </div>

      {errorMessage ? (
        <Alert
          closable
          showIcon
          message="请求失败"
          description={errorMessage}
          type="error"
          onClose={() => setErrorMessage("")}
        />
      ) : null}

      <div className="assistant-chat" aria-live="polite">
        {messages.map((message) => (
          <article
            className={`assistant-message assistant-message--${message.role}`}
            key={message.id}
          >
            <div className="assistant-message__role">
              {message.role === "user" ? "你" : "AI 助手"}
            </div>
            <div className="assistant-message__body">
              {message.toolCalls.map((trace, index) => (
                <ToolTrace key={`${message.id}-${trace.name}-${index}`} trace={trace} />
              ))}
              <p>{message.content}</p>
            </div>
          </article>
        ))}

        {sending ? (
          <article className="assistant-message assistant-message--assistant">
            <div className="assistant-message__role">AI 助手</div>
            <div className="assistant-message__body assistant-message__loading">
              正在分析问题并调用工具…
            </div>
          </article>
        ) : null}
      </div>

      <form className="assistant-composer" onSubmit={submitMessage}>
        <TextArea
          aria-label="向智能助手提问"
          autoSize={{ minRows: 2, maxRows: 5 }}
          maxLength={1000}
          placeholder="例如：帮我查一下 ISBN 为 9787208194601 的书还有多少本，顺便看看别家卖多少钱"
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={handleKeyDown}
        />
        <div className="assistant-composer__footer">
          <span>Enter 发送，Shift + Enter 换行</span>
          <Button
            htmlType="submit"
            icon={<SendOutlined />}
            loading={sending}
            type="primary"
            disabled={!canSend}
          >
            发送
          </Button>
        </div>
      </form>
    </section>
  );
}
