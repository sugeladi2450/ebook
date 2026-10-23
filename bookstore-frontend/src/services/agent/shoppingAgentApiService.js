import { requestJson } from "../apiClient";

export function sendShoppingAgentMessage(message) {
  return requestJson("/api/shopping-agent/chat", {
    method: "POST",
    body: JSON.stringify({ message }),
  });
}

export function getShoppingAgentKnowledgeStatus() {
  return requestJson("/api/shopping-agent/knowledge/status");
}
