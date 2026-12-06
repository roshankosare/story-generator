export type StoryStatus = 'DRAFT' | 'IN_PROGRESS' | 'COMPLETED';

export interface Plot {
  id: number | null;
  summary: string | null;
  centralConflict: string | null;
  incitingIncident: string | null;
  risingAction: string | null;
  climax: string | null;
  fallingAction: string | null;
  resolution: string | null;
  themes: string | null;
  characters: string | null;
  worldDetails: string | null;
  plotBeats: string | null;
  updatedAt: string | null;
}

export interface PlotRequest {
  summary: string;
  centralConflict: string;
  incitingIncident: string;
  risingAction: string;
  climax: string;
  fallingAction: string;
  resolution: string;
  themes: string;
  characters: string;
  worldDetails: string;
  plotBeats: string;
}

export interface StorySummary {
  id: number;
  title: string;
  premise: string | null;
  genre: string | null;
  tone: string | null;
  wordCount: number | null;
  status: StoryStatus;
  hasPlot: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Story {
  id: number;
  title: string;
  premise: string | null;
  genre: string | null;
  tone: string | null;
  writingStyle: string | null;
  targetAudience: string | null;
  content: string | null;
  wordCount: number | null;
  status: StoryStatus;
  plot: Plot | null;
  createdAt: string;
  updatedAt: string;
}

export interface StoryUpsertRequest {
  title: string;
  premise?: string;
  genre?: string;
  tone?: string;
  writingStyle?: string;
  targetAudience?: string;
  content?: string;
  status?: StoryStatus;
}

export interface GeneratePlotFromIdeaRequest {
  idea: string;
  title?: string;
  genre?: string;
  tone?: string;
  writingStyle?: string;
  targetAudience?: string;
  targetChapters?: number;
  temperature?: number;
  maxTokens?: number;
  saveStory?: boolean;
}

export interface GeneratedPlotFromIdeaResponse {
  storyId: number | null;
  title: string;
  premise: string | null;
  genre: string | null;
  tone: string | null;
  writingStyle: string | null;
  targetAudience: string | null;
  plot: Plot;
}

export interface GenerateStoryRequest {
  prompt?: string;
  instructions?: string;
  useRag?: boolean;
  topK?: number;
  temperature?: number;
  maxTokens?: number;
  appendToStory?: boolean;
}

export interface StreamDoneEvent {
  storyId: number | null;
  saved: boolean;
  wordCount: number | null;
  inputTokensEstimated: number;
  outputTokensBudget: number;
  ragChunksUsed: number;
}

export interface RagDocument {
  id: string;
  content: string;
  metadata: Record<string, unknown>;
  score: number | null;
}

export interface RagReindexResponse {
  storyId: number;
  indexedDocuments: number;
}
