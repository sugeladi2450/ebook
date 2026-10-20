import {
  ApartmentOutlined,
  BookOutlined,
  DatabaseOutlined,
  RobotOutlined,
  SafetyCertificateOutlined,
  SendOutlined,
} from "@ant-design/icons";
import { Alert, Button, Input, Tag } from "antd";
import { useEffect, useMemo, useState } from "react";
import usePageTitle from "../../hooks/usePageTitle";
import {
  getShoppingAgentKnowledgeStatus,
  sendShoppingAgentMessage,
} from "../../services/agent/shoppingAgentApiService";

const { TextArea } = Input;

const EXAMPLE_QUESTION =
  "我想要一本关于 Java 编程的书，另外如果买了不喜欢，拆了塑封还能退吗？";

const WELCOME_MESSAGE = {
  id: "agent-welcome",
  role: "assistant",
  content:
    "你好！我可以根据书店真实目录推荐图书，也可以从退换货与会员政策知识库中检索答案。",
  steps: [],
  state: "READY",
};

function formatJson(value) {
  return JSON.stringify(value, null, 2);
}

function ReActStep({ step }) {
  const successful = step.status === "SUCCESS";

  return (
    <section className="agent-step">
      <div className="agent-step__heading">
        <span className="agent-step__number">步骤 {step.iteration}</span>
        <Tag color={successful ? "success" : "error"}>
          {successful ? "执行成功" : "执行失败"}
        </Tag>
      </div>
      <div className="agent-step__stage agent-step__stage--thought">
        <strong>Thought</strong>
        <span>{step.thought}</span>
      </div>
      <div className="agent-step__connector" aria-hidden="true">↓</div>
      <div className="agent-step__stage agent-step__stage--action">
        <strong>Action</strong>
        <code>{step.action}</code>
        <details>
          <summary>查看工具参数</summary>
          <pre>{formatJson(step.actionInput)}</pre>
        </details>
      </div>
      <div className="agent-step__connector" aria-hidden="true">↓</div>
      <div className="agent-step__stage agent-step__stage--observation">
        <strong>Observation</strong>
        <details open>
          <summary>查看工具返回结果</summary>
          <pre>{formatJson(step.observation)}</pre>
        </details>
      </div>
    </section>
  );
}

function KnowledgeCard({ status }) {
  const ready = status?.status === "READY";

  return (
    <aside className="agent-knowledge">
      <div className="agent-knowledge__icon" aria-hidden="true">
        <DatabaseOutlined />
      </div>
      <div>
        <div className="agent-knowledge__title">
          RAG 政策知识库
          <Tag color={ready ? "success" : "warning"}>
            {ready ? "已就绪" : "连接中"}
          </Tag>
        </div>
        <div className="agent-knowledge__facts">
          <span>文档：{status?.document ?? "knowledge/store-policy.txt"}</span>
          <span>分块：{status?.chunkCount ?? "--"}</span>
          <span>Embedding：{status?.embeddingDimension ?? "--"} 维</span>
        </div>
      </div>
    </aside>
  );
}

export default function ShoppingAgentPage({ siteName }) {
  const [messages, setMessages] = useState([WELCOME_MESSAGE]);
  const [draft, setDraft] = useState("");
  const [sending, setSending] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [knowledgeStatus, setKnowledgeStatus] = useState(null);

  usePageTitle(`${siteName} - 导购 Agent`);

  useEffect(() => {
    let active = true;
    getShoppingAgentKnowledgeStatus()
      .then((status) => {
        if (active) {
          setKnowledgeStatus(status);
        }
      })
      .catch(() => {
        if (active) {
          setKnowledgeStatus({ status: "NOT_READY" });
        }
      });
    return () => {
      active = false;
    };
  }, []);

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

    setMessages((current) => [
      ...current,
      {
        id: `agent-user-${Date.now()}`,
        role: "user",
        content: question,
        steps: [],
      },
    ]);
    setDraft("");
    setErrorMessage("");
    setSending(true);

    try {
      const response = await sendShoppingAgentMessage(question);
      setMessages((current) => [
        ...current,
        {
          id: `agent-reply-${Date.now()}`,
          role: "assistant",
          content: response.reply,
          steps: response.steps ?? [],
          state: response.state,
          iterations: response.iterations,
        },
      ]);
    } catch (error) {
      setErrorMessage(error.message || "导购 Agent 请求失败，请稍后重试");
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
    <section className="agent-page" aria-label="书店导购 Agent">
      <header className="agent-page__header">
        <div className="agent-page__icon" aria-hidden="true">
          <RobotOutlined />
        </div>
        <div className="agent-page__intro">
          <div className="agent-page__eyebrow">ReAct + RAG</div>
          <h1>书店导购 Agent</h1>
          <p>
            基于真实书目进行推荐，并使用向量检索准确回答退换货和会员政策。
          </p>
        </div>
        <div className="agent-page__badges">
          <Tag icon={<BookOutlined />} color="blue">书目检索</Tag>
          <Tag icon={<SafetyCertificateOutlined />} color="purple">政策 RAG</Tag>
          <Tag icon={<ApartmentOutlined />} color="cyan">ReAct 状态循环</Tag>
        </div>
      </header>

      <KnowledgeCard status={knowledgeStatus} />

      <div className="agent-demo">
        <div>
          <strong>复杂交互演示</strong>
          <span>先推荐图书，再检索“拆塑封后能否退货”的政策依据</span>
        </div>
        <Button onClick={useExample}>填入评分示例</Button>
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

      <div className="agent-chat" aria-live="polite">
        {messages.map((message) => (
          <article
            className={`agent-message agent-message--${message.role}`}
            key={message.id}
          >
            <div className="agent-message__role">
              {message.role === "user" ? "你" : "导购 Agent"}
            </div>
            <div className="agent-message__body">
              {message.steps?.length > 0 ? (
                <div className="agent-react-log">
                  <div className="agent-react-log__title">
                    <ApartmentOutlined />
                    ReAct 执行日志
                    <Tag color="success">
                      {message.state} · {message.iterations} 步
                    </Tag>
                  </div>
                  {message.steps.map((step) => (
                    <ReActStep key={`${message.id}-${step.iteration}`} step={step} />
                  ))}
                </div>
              ) : null}
              <div className="agent-message__answer">{message.content}</div>
            </div>
          </article>
        ))}

        {sending ? (
          <article className="agent-message agent-message--assistant">
            <div className="agent-message__role">导购 Agent</div>
            <div className="agent-message__body agent-message__loading">
              正在执行 Thought → Action → Observation 循环…
            </div>
          </article>
        ) : null}
      </div>

      <form className="agent-composer" onSubmit={submitMessage}>
        <TextArea
          aria-label="向导购 Agent 提问"
          autoSize={{ minRows: 2, maxRows: 6 }}
          maxLength={1000}
          placeholder="例如：推荐一本 Java 编程书，拆了塑封还能退吗？"
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={handleKeyDown}
        />
        <div className="agent-composer__footer">
          <span>Enter 发送，Shift + Enter 换行</span>
          <Button
            htmlType="submit"
            icon={<SendOutlined />}
            loading={sending}
            type="primary"
            disabled={!canSend}
          >
            运行 Agent
          </Button>
        </div>
      </form>
    </section>
  );
}
