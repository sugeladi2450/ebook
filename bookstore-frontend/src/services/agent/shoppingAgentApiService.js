import { requestJson } from "../apiClient";

export function sendShoppingAgentMessage(message) {
  return requestJson("/api/v1/shopping-agent/chat", {
    method: "POST",
    body: JSON.stringify({ message }),
  });
}

export function getShoppingAgentKnowledgeStatus() {
  return requestJson("/api/v1/shopping-agent/knowledge/status");
}
