import { useRef, useState } from 'react';
import { Loader2, Sparkles, Square, X } from 'lucide-react';
import { storyApi } from '../api/storyApi';
import type { GeneratedPlotFromIdeaResponse } from '../types/story';

interface IdeaPlotModalProps {
  onClose: () => void;
  onStoryCreated: (storyId: number) => void;
}

export function IdeaPlotModal({ onClose, onStoryCreated }: IdeaPlotModalProps) {
  const [idea, setIdea] = useState('');
  const [title, setTitle] = useState('');
  const [genre, setGenre] = useState('');
  const [tone, setTone] = useState('');
  const [writingStyle, setWritingStyle] = useState('Third-person limited');
  const [targetChapters, setTargetChapters] = useState(5);
  const [streaming, setStreaming] = useState(false);
  const [generating, setGenerating] = useState(false);
  const [previewText, setPreviewText] = useState('');
  const [error, setError] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const handleStreamPreview = async () => {
    if (!idea.trim()) {
      setError('Please enter your basic story idea first.');
      return;
    }
    setError(null);
    setPreviewText('');
    setStreaming(true);
    const controller = new AbortController();
    abortRef.current = controller;

    try {
      await storyApi.streamPlotFromIdea(
        {
          idea: idea.trim(),
          title: title.trim() || undefined,
          genre: genre.trim() || undefined,
          tone: tone.trim() || undefined,
          writingStyle: writingStyle.trim() || undefined,
          targetChapters,
          saveStory: false,
        },
        {
          onToken: (token) => setPreviewText((prev) => prev + token),
          onError: (msg) => setError(msg),
        },
        controller.signal,
      );
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setError((err as Error).message);
      }
    } finally {
      setStreaming(false);
      abortRef.current = null;
    }
  };

  const handleStopStream = () => {
    abortRef.current?.abort();
    setStreaming(false);
  };

  const handleGenerateAndSave = async () => {
    if (!idea.trim()) {
      setError('Please enter your basic story idea first.');
      return;
    }
    setError(null);
    setGenerating(true);
    try {
      const res: GeneratedPlotFromIdeaResponse = await storyApi.generatePlotFromIdea({
        idea: idea.trim(),
        title: title.trim() || undefined,
        genre: genre.trim() || undefined,
        tone: tone.trim() || undefined,
        writingStyle: writingStyle.trim() || undefined,
        targetChapters,
        saveStory: true,
      });
      if (res.storyId != null) {
        onStoryCreated(res.storyId);
      }
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setGenerating(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <Sparkles size={18} color="var(--accent)" />
            <h2>Generate Plot from Basic Idea</h2>
          </div>
          <button className="btn btn-icon" onClick={onClose}>
            <X size={16} />
          </button>
        </div>

        {error && (
          <div className="alert-error">
            <span>{error}</span>
          </div>
        )}

        <div className="field-group">
          <label className="field-label">Your Basic Idea *</label>
          <textarea
            className="textarea"
            rows={3}
            placeholder="e.g. A clockmaker discovers human memories encoded inside antique brass gears..."
            value={idea}
            onChange={(e) => setIdea(e.target.value)}
          />
        </div>

        <div className="grid-2">
          <div className="field-group">
            <label className="field-label">Title (optional — AI can invent one)</label>
            <input
              className="input"
              placeholder="Leave blank to auto-title"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
            />
          </div>
          <div className="field-group">
            <label className="field-label">Genre</label>
            <input
              className="input"
              placeholder="Fantasy, Sci-Fi, Mystery..."
              value={genre}
              onChange={(e) => setGenre(e.target.value)}
            />
          </div>
          <div className="field-group">
            <label className="field-label">Tone</label>
            <input
              className="input"
              placeholder="Atmospheric, Dark, Hopeful..."
              value={tone}
              onChange={(e) => setTone(e.target.value)}
            />
          </div>
          <div className="field-group">
            <label className="field-label">Target Plot Beats</label>
            <input
              type="number"
              min={3}
              max={15}
              className="input"
              value={targetChapters}
              onChange={(e) => setTargetChapters(Number(e.target.value) || 5)}
            />
          </div>
        </div>

        <div className="field-group">
          <label className="field-label">Writing Style</label>
          <input
            className="input"
            value={writingStyle}
            onChange={(e) => setWritingStyle(e.target.value)}
          />
        </div>

        {(previewText || streaming) && (
          <div className="field-group">
            <label className="field-label">Live Plot Stream Preview</label>
            <div className="stream-box">
              {previewText}
              {streaming && <span className="streaming-cursor" />}
            </div>
          </div>
        )}

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 4 }}>
          {streaming ? (
            <button className="btn btn-danger" onClick={handleStopStream}>
              <Square size={14} />
              Stop Preview
            </button>
          ) : (
            <button className="btn" onClick={handleStreamPreview} disabled={generating}>
              <Sparkles size={14} />
              Stream Preview
            </button>
          )}

          <button
            className="btn btn-primary"
            onClick={handleGenerateAndSave}
            disabled={generating || streaming}
          >
            {generating ? <Loader2 size={14} className="spin" /> : <Sparkles size={14} />}
            {generating ? 'Creating Story & Plot...' : 'Generate & Save Story'}
          </button>
        </div>
      </div>
    </div>
  );
}
