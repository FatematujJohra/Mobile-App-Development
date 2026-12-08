import "dotenv/config";
import express from "express";
import rateLimit from "express-rate-limit";
import helmet from "helmet";

const apiKey = process.env.GEMINI_API_KEY;
if (!apiKey) {
  throw new Error("GEMINI_API_KEY is required. Set it in backend/.env.");
}

const app = express();
const port = Number.parseInt(process.env.PORT ?? "3000", 10);
const model = process.env.GEMINI_MODEL ?? "gemini-2.5-flash";

app.disable("x-powered-by");
app.use(helmet());
app.use(express.json({ limit: "32kb" }));

app.get("/health", (_request, response) => {
  response.json({ status: "ok", provider: "gemini", model });
});

app.post(
  "/api/chat",
  rateLimit({
    windowMs: 60_000,
    limit: 20,
    standardHeaders: "draft-8",
    legacyHeaders: false,
  }),
  async (request, response) => {
    const messages = request.body?.messages;
    if (
      !Array.isArray(messages) ||
      messages.length === 0 ||
      messages.length > 20
    ) {
      return response.status(400).json({
        error: "Send between 1 and 20 chat messages.",
      });
    }

    const isValid = messages.every(
      (message) =>
        message !== null &&
        typeof message === "object" &&
        ["user", "assistant"].includes(message.role) &&
        typeof message.content === "string" &&
        message.content.trim().length > 0 &&
        message.content.length <= 2000,
    );
    if (!isValid || messages.at(-1)?.role !== "user") {
      return response.status(400).json({
        error: "Messages must contain valid user and assistant text.",
      });
    }

    try {
      const geminiMessages = messages.map(({ role, content }) => ({
        role: role === "assistant" ? "model" : "user",
        parts: [{ text: content.trim() }],
      }));

      const geminiResponse = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`,
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": apiKey,
          },
          body: JSON.stringify({
            systemInstruction: {
              parts: [{
                text:
                  "You are a helpful nutrition and healthy-eating assistant. " +
                  "Give practical, balanced information. Do not diagnose conditions, " +
                  "prescribe treatment, or replace advice from a qualified clinician. " +
                  "Encourage users with medical concerns to consult a professional.",
              }],
            },
            contents: geminiMessages,
            generationConfig: { maxOutputTokens: 700 },
          }),
          signal: AbortSignal.timeout(75_000),
        },
      );

      const responseBody = await geminiResponse.json().catch(() => null);
      if (!geminiResponse.ok) {
        const statusCode = geminiResponse.status;
        const providerMessage = responseBody?.error?.message ?? "No provider details";
        console.error(`Gemini API request failed (HTTP ${statusCode}):`, providerMessage);
        const errorMessage = statusCode === 429
          ? "Gemini quota or rate limit reached. Check the API key's Google AI Studio quota."
          : statusCode === 401 || statusCode === 403
            ? "Gemini API key is invalid or does not have API access. Check the key and project settings."
            : statusCode === 400 || statusCode === 404
              ? "Gemini rejected the request or model. Check GEMINI_MODEL and API availability."
              : `Gemini service returned HTTP ${statusCode}. Check the backend console for details.`;
        return response.status(502).json({
          error: errorMessage,
        });
      }

      const reply = responseBody?.candidates?.[0]?.content?.parts
        ?.map((part) => part.text ?? "")
        .join("")
        .trim();
      if (!reply) {
        return response.status(502).json({
          error: "The AI service returned an empty response.",
        });
      }

      return response.json({ reply });
    } catch (error) {
      console.error("Gemini chat request failed:", error);
      return response.status(502).json({
        error: error?.name === "TimeoutError" || error?.name === "AbortError"
          ? "Gemini timed out. Please try again."
          : "The backend could not reach Gemini. Check the backend network connection and console.",
      });
    }
  },
);

app.use((error, _request, response, _next) => {
  if (error?.type === "entity.too.large") {
    return response.status(413).json({ error: "Request body is too large." });
  }
  if (error instanceof SyntaxError && "body" in error) {
    return response.status(400).json({ error: "Request body must be valid JSON." });
  }

  console.error("Backend request failed:", error);
  return response.status(500).json({ error: "Unexpected backend error." });
});

app.listen(port, () => {
  console.log(`AI chat backend listening on port ${port}`);
});
