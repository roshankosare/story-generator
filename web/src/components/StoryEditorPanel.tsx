import { useRef, useState } from 'react';
import { Cpu, Send, Square } from 'lucide-react';
import { storyApi } from '../api/storyApi';
import type { Story, StoryStatus, StreamDoneEvent } from '../types/story';

interface StoryEditorPanelProps {
  story: Story;
  onStoryFieldChange: <K extends keyof Story>(field: K, value: Story[K]) => void;
  onStoryUpdated: () => Promise<void>;
  onError: (msg: string) => void;
}

export function StoryEditorPanel({
  story,
  onStoryFieldChange,
  onStoryUpdated,
  onError,
}: StoryEditorPanelProps) {
  const [prompt, setPrompt] = useState('');
  const [instructions, setInstructions] = useState('');
  const [useRag, setUseRag] = useState(true);
  const [appendToStory, setAppendToStory] = useState(true);
  const [temperature, setTemperature] = useState(0.8);
  const [maxTokens, setMaxTokens] = useState(1200);
  const [topK, setTopK] = useState(6);

  const [streaming, setStreaming] = useState(false);
  const [streamedBuffer, setStreamedBuffer] = useState('');
  const [lastBudgetStats, setLastBudgetStats] = useState<StreamDoneEvent | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const handleStream = async () => {
    setStreaming(true);
    setStreamedBuffer('');
    const controller = new AbortController();
    abortRef.current = controller;

    try {
      await storyApi.streamStory(
        story.id,
        {
          prompt: prompt.trim() || undefined,
          instructions: instructions.trim() || undefined,
          useRag,
          topK,
          temperature,
          maxTokens,
          appendToStory,
        },
        {
          onToken: (token) => setStreamedBuffer((prev) => prev + token),
          onDone: async (doneEvent) => {
            setLastBudgetStats(doneEvent);
            if (doneEvent.saved) {
              setStreamedBuffer('');
              setPrompt('');
              await onStoryUpdated();
            }
          },
          onError: (msg) => onError(msg),
        },
        controller.signal,
      );
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        onError((err as Error).message);
      }
    } finally {
      setStreaming(false);
      abortRef.current = null;
    }
  };

  const handleStop = () => {
    abortRef.current?.abort();
    setStreaming(false);
  };

  return (
    <>
      <div className="studio-scroll">
        <div className="studio-container">
          <div className="metadata-strip">
            <div className="field-group">
              <label className="field-label">Genre</label>
              <input
                className="input"
                value={story.genre ?? ''}
                placeholder="Fantasy, Sci-Fi..."
                onChange={(e) => onStoryFieldChange('genre', e.target.value)}
              />
            </div>
            <div className="field-group">
              <label className="field-label">Tone</label>
              <input
                className="input"
                value={story.tone ?? ''}
                placeholder="Dark, Lyrical..."
                onChange={(e) => onStoryFieldChange('tone', e.target.value)}
              />
            </div>
            <div className="field-group">
              <label className="field-label">Writing Style</label>
              <input
                className="input"
                value={story.writingStyle ?? ''}
                placeholder="Third-person limited"
                onChange={(e) => onStoryFieldChange('writingStyle', e.target.value)}
              />
            </div>
            <div className="field-group">
              <label className="field-label">Status</label>
              <select
                className="select"
                value={story.status}
                onChange={(e) => onStoryFieldChange('status', e.target.value as StoryStatus)}
              >
                <option value="DRAFT">Draft</option>
                <option value="IN_PROGRESS">In Progress</option>
                <option value="COMPLETED">Completed</option>
              </select>
            </div>
          </div>

          <div className="card">
            <div className="field-group">
              <label className="field-label">Premise</label>
              <textarea
                className="textarea"
                rows={2}
                value={story.premise ?? ''}
                placeholder="High-level premise of the story..."
                onChange={(e) => onStoryFieldChange('premise', e.target.value)}
              />
            </div>
          </div>

          <div className="manuscript-card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
              <span className="field-label">Manuscript</span>
              <span className="badge">{story.wordCount ?? 0} words</span>
            </div>

            <textarea
              className="manuscript-textarea"
              placeholder="Your story prose appears here as you write or stream from llama.cpp..."
              value={story.content ?? ''}
              onChange={(e) => onStoryFieldChange('content', e.target.value)}
            />

            {(streaming || streamedBuffer) && (
              <div className="stream-preview">
                <div className="field-label" style={{ marginBottom: 8 }}>
                  {streaming ? 'Streaming from llama.cpp...' : 'Last Streamed Output (not appended)'}
                </div>
                {streamedBuffer}
                {streaming && <span className="streaming-cursor" />}
              </div>
            )}
          </div>
        </div>
      </div>

      <div className="composer-dock">
        <div className="composer-inner">
          <div className="composer-prompt-row">
            <textarea
              className="composer-prompt-input"
              placeholder="What do you want to write next? (RAG retrieves matching plot beats, characters, lore & earlier scenes within your 8K budget)"
              value={prompt}
              onChange={(e) => setPrompt(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && (e.ctrlKey || e.metaKey) && !streaming) {
                  e.preventDefault();
                  void handleStream();
                }
              }}
            />
            {streaming ? (
              <button className="btn btn-danger" style={{ height: 54, padding: '0 18px' }} onClick={handleStop}>
                <Square size={15} />
                Stop
              </button>
            ) : (
              <button className="btn btn-primary" style={{ height: 54, padding: '0 18px' }} onClick={handleStream}>
                <Send size={15} />
                Stream
              </button>
            )}
          </div>

          <div className="composer-controls">
            <div className="control-cluster">
              <label className="toggle-label">
                <input type="checkbox" checked={useRag} onChange={(e) => setUseRag(e.target.checked)} />
                Use RAG
              </label>

              <label className="toggle-label">
                <input
                  type="checkbox"
                  checked={appendToStory}
                  onChange={(e) => setAppendToStory(e.target.checked)}
                />
                Append to story
              </label>

              <label className="toggle-label">
                Temp
                <input
                  type="number"
                  step="0.1"
                  min="0"
                  max="1.5"
                  className="compact-number"
                  value={temperature}
                  onChange={(e) => setTemperature(Number(e.target.value))}
                />
              </label>

              <label className="toggle-label">
                Max Out
                <input
                  type="number"
                  step="128"
                  min="128"
                  max="4096"
                  className="compact-number"
                  value={maxTokens}
                  onChange={(e) => setMaxTokens(Number(e.target.value) || 1024)}
                />
              </label>

              {useRag && (
                <label className="toggle-label">
                  Top-K
                  <input
                    type="number"
                    min="1"
                    max="15"
                    className="compact-number"
                    value={topK}
                    onChange={(e) => setTopK(Number(e.target.value) || 6)}
                  />
                </label>
              )}
            </div>

            <div className="control-cluster">
              <input
                className="input"
                style={{ width: 200, padding: '5px 9px', fontSize: 12.5 }}
                placeholder="Optional style instructions..."
                value={instructions}
                onChange={(e) => setInstructions(e.target.value)}
              />
              {lastBudgetStats && (
                <span className="badge badge-success" title="8K Context Window Usage">
                  <Cpu size={12} />
                  {lastBudgetStats.inputTokensEstimated} in + {lastBudgetStats.outputTokensBudget} out •{' '}
                  {lastBudgetStats.ragChunksUsed} RAG chunks
                </span>
              )}
            </div>
          </div>
        </div>
      </div>
    </>
  );
}
