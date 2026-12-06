# StoryForge — AI Story & Plot Generator

A full-stack AI fiction writing studio powered by **Spring Boot 4.2**, **Spring AI 2.1**, **React 19 + TypeScript**, **local `llama.cpp` servers**, and **8K-budgeted Retrieval-Augmented Generation (RAG)**.

Turn a one-line idea into a structured plot (narrative arc, characters, world lore, and scene beats), then write and stream story continuations in real time while RAG retrieves only the relevant context that fits inside an 8,192-token window.

---

## Features

- **Consolidated Domain Model (`Story` + `Plot`)**:
  - `Story` stores metadata (`title`, `premise`, `genre`, `tone`, `writingStyle`, `targetAudience`, `status`), the full manuscript `content`, and auto-computed `wordCount`.
  - `Plot` stores the narrative arc (`summary`, `centralConflict`, `incitingIncident`, `risingAction`, `climax`, `fallingAction`, `resolution`, `themes`) along with `characters`, `worldDetails`, and `plotBeats`.
- **Plot Generation from a Basic Idea**:
  - Generate structured JSON plots (with optional auto-save to a new `Story`) or stream a live plot preview from a short prompt.
- **8K Context-Budgeted RAG (`8,192` tokens)**:
  - Uses Spring AI `TokenTextSplitter` (`350`-token chunks) and `SimpleVectorStore` (persisted to `api/data/vector-store.json`) to index `OVERVIEW`, `PLOT_ARC`, `CHARACTERS`, `WORLD_LORE`, `PLOT_BEATS`, and `STORY_PROSE`.
  - Uses `JTokkitTokenCountEstimator` to fit system instructions, plot anchor, retrieved RAG chunks relevant to what you want to write next, recent story tail (`650` tokens), and reserved output tokens (`1536`) strictly within `8,192` tokens.
- **Real-Time SSE Streaming**:
  - Streams tokens from local `llama.cpp` via Server-Sent Events (`event: token`, `event: done`, `event: error`) for both `fetch`/`ReadableStream` (`POST`) and native `EventSource` (`GET`), with optional automatic append + RAG re-indexing.
- **Modern React Studio UI (`web/`)**:
  - Distraction-free serif manuscript editor, live streaming preview with abort support, 8K token budget readout, Plot & World Bible editor, RAG Inspector, Idea-to-Plot modal, and light/dark theme toggle.

---

## Project Structure

```text
story-generator/
├── api/                         # Spring Boot 4.2 + Spring AI 2.1 backend (port 8082)
│   ├── src/main/java/com/sg/api/
│   │   ├── config/              # AiConfig (RAG, VectorStore, TokenTextSplitter), SecurityConfig
│   │   ├── controller/          # StoryController, PlotController, StoryGenerationController
│   │   ├── dto/                 # Request/Response records
│   │   ├── entity/              # Story, Plot, StoryStatus
│   │   ├── exception/           # GlobalExceptionHandler, ResourceNotFoundException
│   │   ├── repository/          # StoryRepository, PlotRepository
│   │   └── service/             # StoryService, StoryRagService, StoryGenerationService, StoryMapper
│   └── src/main/resources/
│       └── application.properties
├── web/                         # React 19 + TypeScript + Vite frontend (port 5173)
│   ├── src/
│   │   ├── api/storyApi.ts      # REST + SSE client
│   │   ├── components/          # Sidebar, StoryEditorPanel, PlotBiblePanel, RagInspectorPanel, IdeaPlotModal
│   │   └── types/story.ts       # TypeScript API models
│   └── vite.config.ts           # Proxies /api -> http://localhost:8082
├── start.bat                    # Windows one-click launcher (API + Frontend)
└── stop.bat                     # Windows script to stop API (8082) & Frontend (5173)
```

---

## Prerequisites

- **Java 21+** (JDK)
- **Maven** (or use `api\mvnw.cmd`)
- **Node.js 20+** and **npm**
- **Local `llama.cpp` (`llama-server`)** running OpenAI-compatible endpoints

---

## Local `llama.cpp` Setup

By default, [application.properties](api/src/main/resources/application.properties) expects:

| Role | Default URL | Default Model | Notes |
| --- | --- | --- | --- |
| Chat / Plot LLM | `http://localhost:8080/v1` | `dolphin` | Recommended `--ctx-size 8192` |
| Embeddings (RAG) | `http://localhost:8081/v1` | `nomic-embed-text` | Started with `--embeddings` |

Example `llama-server` commands:

```powershell
# Terminal 1: Chat model on port 8080
llama-server -m path\to\dolphin.gguf --port 8080 --ctx-size 8192 -a dolphin

# Terminal 2: Embedding model on port 8081
llama-server -m path\to\nomic-embed-text.gguf --port 8081 --embeddings -a nomic-embed-text
```

You can override URLs, model names, or API keys via environment variables:

- `LLAMA_CPP_BASE_URL` (default `http://localhost:8080/v1`)
- `LLAMA_CPP_CHAT_MODEL` (default `dolphin`)
- `LLAMA_CPP_EMBEDDING_BASE_URL` (default `http://localhost:8081/v1`)
- `LLAMA_CPP_EMBEDDING_MODEL` (default `nomic-embed-text`)
- `LLAMA_CPP_API_KEY` (default `llama-cpp-local`)

---

## Quick Start (Windows)

Run both the Spring Boot API (`8082`) and React frontend (`5173`):

```powershell
.\start.bat
```

`start.bat` will:
1. Install `web\node_modules` automatically if missing.
2. Check if `llama.cpp` is reachable on ports `8080` and `8081`.
3. Open separate terminal windows for the API and Vite dev server.
4. Open `http://localhost:5173` in your browser once Vite is ready.

To stop both servers (without stopping `llama.cpp`):

```powershell
.\stop.bat
```

### Manual Start

```powershell
# 1. Start Spring Boot API (http://localhost:8082)
cd api
mvn -B spring-boot:run

# 2. Start React Frontend (http://localhost:5173)
cd web
npm install
npm run dev -- --port 5173
```

---

## 8K Context Budget & RAG Configuration

Configurable in [application.properties](api/src/main/resources/application.properties):

```properties
app.llm.context-window-tokens=8192
app.llm.default-max-output-tokens=1536
app.llm.safety-margin-tokens=256
app.llm.recent-story-tokens=650
app.llm.rag-budget-tokens=2500

app.rag.store-path=./data/vector-store.json
app.rag.chunk-size-tokens=350
app.rag.top-k=8
app.rag.similarity-threshold=0.50
```

- **Database**: Embedded H2 persisted to `./data/storydb` (H2 console available at `http://localhost:8082/h2-console`).
- **Timeouts**: `spring.mvc.async.request-timeout=300000`, `spring.ai.openai.timeout=5m`, `spring.ai.openai.chat.timeout=5m`, `spring.ai.openai.embedding.timeout=3m`.

---

## API Reference

### Stories & Plots (`StoryController`)
- `GET /api/v1/stories` — List all stories
- `POST /api/v1/stories` — Create a story
- `GET /api/v1/stories/{storyId}` — Get full story details and plot
- `PUT /api/v1/stories/{storyId}` — Update story metadata or manuscript content
- `DELETE /api/v1/stories/{storyId}` — Delete story and its RAG vectors
- `PUT /api/v1/stories/{storyId}/plot` — Save/update plot (`summary`, arc fields, `characters`, `worldDetails`, `plotBeats`) and sync RAG

### Plot from Idea (`PlotController`)
- `POST /api/v1/plots/generate` — Generate structured plot JSON from a basic `idea` (set `"saveStory": true` to persist as a new story + plot)
- `POST /api/v1/plots/generate/stream` — Stream plot generation via SSE
- `GET /api/v1/plots/generate/stream?idea=...` — Stream plot generation via SSE (`EventSource`)

### Story Generation & RAG (`StoryGenerationController`)
- `POST /api/v1/stories/{storyId}/generate/stream` — Stream story continuation via SSE (`useRag`, `appendToStory`, `topK`, `temperature`, `maxTokens`)
- `GET /api/v1/stories/{storyId}/generate/stream` — Stream story continuation via SSE (`EventSource`)
- `POST /api/v1/stories/{storyId}/plot/generate` — Generate/regenerate structured plot for an existing story
- `POST /api/v1/stories/{storyId}/rag/reindex` — Re-chunk and re-index story & plot into `SimpleVectorStore`
- `GET /api/v1/stories/{storyId}/rag/search?query=...&topK=6` — Inspect retrieved RAG chunks and similarity scores

#### SSE Event Format
- `event: token` -> `{"token": "..."}`
- `event: done` -> `{"storyId": 1, "saved": true, "wordCount": 142, "inputTokensEstimated": 685, "outputTokensBudget": 1200, "ragChunksUsed": 5}`
- `event: error` -> `{"message": "..."}`

---

## Testing & Build

```powershell
# Backend tests (in-memory H2 + mocked ChatModel/EmbeddingModel)
cd api
mvn -B test

# Frontend TypeScript check + production bundle
cd web
npm run build
```
