import type {
  GeneratedPlotFromIdeaResponse,
  GeneratePlotFromIdeaRequest,
  GenerateStoryRequest,
  Plot,
  PlotRequest,
  RagDocument,
  RagReindexResponse,
  Story,
  StorySummary,
  StoryUpsertRequest,
  StreamDoneEvent,
} from '../types/story';

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '';

async function requestJson<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
    ...init,
  });

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const body = await res.json();
      if (body?.message) {
        message = body.message;
      }
    } catch {
      // ignore non-JSON error body
    }
    throw new Error(message);
  }

  if (res.status === 204) {
    return undefined as T;
  }
  return res.json() as Promise<T>;
}

export interface SseCallbacks {
  onToken: (token: string) => void;
  onDone?: (event: StreamDoneEvent) => void;
  onError?: (message: string) => void;
}

async function consumeSsePost(
  path: string,
  payload: unknown,
  callbacks: SseCallbacks,
  signal?: AbortSignal,
): Promise<void> {
  const res = await fetch(`${API_BASE}${path}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
    },
    body: JSON.stringify(payload),
    signal,
  });

  if (!res.ok || !res.body) {
    let message = `Streaming request failed (${res.status})`;
    try {
      const errBody = await res.json();
      if (errBody?.message) message = errBody.message;
    } catch {
      // ignore
    }
    throw new Error(message);
  }

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  const dispatchFrame = (rawFrame: string) => {
    const lines = rawFrame.split(/\r?\n/);
    let eventName = 'message';
    const dataLines: string[] = [];

    for (const line of lines) {
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart());
      }
    }

    if (dataLines.length === 0) return;
    const rawData = dataLines.join('\n');

    try {
      const parsed = JSON.parse(rawData);
      if (eventName === 'token' && typeof parsed?.token === 'string') {
        callbacks.onToken(parsed.token);
      } else if (eventName === 'done') {
        callbacks.onDone?.(parsed as StreamDoneEvent);
      } else if (eventName === 'error') {
        callbacks.onError?.(parsed?.message ?? 'Streaming error');
      }
    } catch {
      if (eventName === 'token') {
        callbacks.onToken(rawData);
      }
    }
  };

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    let separatorIndex = buffer.search(/\r?\n\r?\n/);
    while (separatorIndex !== -1) {
      const frame = buffer.slice(0, separatorIndex);
      const match = buffer.slice(separatorIndex).match(/^\r?\n\r?\n/);
      buffer = buffer.slice(separatorIndex + (match ? match[0].length : 2));
      if (frame.trim()) {
        dispatchFrame(frame);
      }
      separatorIndex = buffer.search(/\r?\n\r?\n/);
    }
  }

  if (buffer.trim()) {
    dispatchFrame(buffer);
  }
}

export const storyApi = {
  listStories: () => requestJson<StorySummary[]>('/api/v1/stories'),

  getStory: (storyId: number) => requestJson<Story>(`/api/v1/stories/${storyId}`),

  createStory: (req: StoryUpsertRequest) =>
    requestJson<Story>('/api/v1/stories', {
      method: 'POST',
      body: JSON.stringify(req),
    }),

  updateStory: (storyId: number, req: StoryUpsertRequest) =>
    requestJson<Story>(`/api/v1/stories/${storyId}`, {
      method: 'PUT',
      body: JSON.stringify(req),
    }),

  deleteStory: (storyId: number) =>
    requestJson<void>(`/api/v1/stories/${storyId}`, { method: 'DELETE' }),

  upsertPlot: (storyId: number, req: PlotRequest) =>
    requestJson<Plot>(`/api/v1/stories/${storyId}/plot`, {
      method: 'PUT',
      body: JSON.stringify(req),
    }),

  generatePlotForStory: (storyId: number, targetChapters = 5, useRag = true) =>
    requestJson<Plot>(`/api/v1/stories/${storyId}/plot/generate`, {
      method: 'POST',
      body: JSON.stringify({ targetChapters, useRag }),
    }),

  generatePlotFromIdea: (req: GeneratePlotFromIdeaRequest) =>
    requestJson<GeneratedPlotFromIdeaResponse>('/api/v1/plots/generate', {
      method: 'POST',
      body: JSON.stringify(req),
    }),

  streamPlotFromIdea: (
    req: GeneratePlotFromIdeaRequest,
    callbacks: SseCallbacks,
    signal?: AbortSignal,
  ) => consumeSsePost('/api/v1/plots/generate/stream', req, callbacks, signal),

  streamStory: (
    storyId: number,
    req: GenerateStoryRequest,
    callbacks: SseCallbacks,
    signal?: AbortSignal,
  ) => consumeSsePost(`/api/v1/stories/${storyId}/generate/stream`, req, callbacks, signal),

  reindexRag: (storyId: number) =>
    requestJson<RagReindexResponse>(`/api/v1/stories/${storyId}/rag/reindex`, {
      method: 'POST',
    }),

  searchRag: (storyId: number, query: string, topK = 6) => {
    const params = new URLSearchParams({ query, topK: String(topK) });
    return requestJson<RagDocument[]>(`/api/v1/stories/${storyId}/rag/search?${params}`);
  },
};
