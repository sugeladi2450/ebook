import { requestJson } from "../apiClient";

export function sendAssistantMessage(message) {
  return requestJson("/api/assistant/chat", {
    method: "POST",
    body: JSON.stringify({ message }),
  });
}
