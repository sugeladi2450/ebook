import { requestJson } from "../apiClient";

export function sendAssistantMessage(message) {
  return requestJson("/api/v1/assistant/chat", {
    method: "POST",
    body: JSON.stringify({ message }),
  });
}
