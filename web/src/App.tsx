import { useCallback, useEffect, useState } from 'react';
import {
  BookText,
  Database,
  FilePlus2,
  Map,
  Moon,
  Save,
  Sparkles,
  Sun,
  X,
} from 'lucide-react';
import { storyApi } from './api/storyApi';
import { IdeaPlotModal } from './components/IdeaPlotModal';
import { PlotBiblePanel } from './components/PlotBiblePanel';
import { RagInspectorPanel } from './components/RagInspectorPanel';
import { Sidebar } from './components/Sidebar';
import { StoryEditorPanel } from './components/StoryEditorPanel';
import type { Plot, Story, StorySummary } from './types/story';

type WorkspaceTab = 'write' | 'plot' | 'rag';

export function App() {
  const [stories, setStories] = useState<StorySummary[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [activeStory, setActiveStory] = useState<Story | null>(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [activeTab, setActiveTab] = useState<WorkspaceTab>('write');
  const [showIdeaModal, setShowIdeaModal] = useState(false);
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [dark, setDark] = useState(false);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
  }, [dark]);

  const loadStories = useCallback(async (selectId?: number) => {
    try {
      const list = await storyApi.listStories();
      setStories(list);
      if (selectId !== undefined) {
        setSelectedId(selectId);
      } else if (list.length > 0 && selectedId === null) {
        setSelectedId(list[0].id);
      }
    } catch (err) {
      setError((err as Error).message);
    }
  }, [selectedId]);

  const loadSelectedStory = useCallback(async (id: number) => {
    try {
      const full = await storyApi.getStory(id);
      setActiveStory(full);
      setDirty(false);
    } catch (err) {
      setError((err as Error).message);
    }
  }, []);

  useEffect(() => {
    void loadStories();
  }, []);

  useEffect(() => {
    if (selectedId != null) {
      void loadSelectedStory(selectedId);
    } else {
      setActiveStory(null);
      setDirty(false);
    }
  }, [selectedId, loadSelectedStory]);

  const handleCreateBlank = async () => {
    setError(null);
    try {
      const created = await storyApi.createStory({
        title: 'Untitled Story',
        genre: 'Fiction',
        writingStyle: 'Third-person limited',
        status: 'DRAFT',
      });
      await loadStories(created.id);
      setActiveTab('plot');
    } catch (err) {
      setError((err as Error).message);
    }
  };

  const handleDeleteStory = async (id: number) => {
    setError(null);
    try {
      await storyApi.deleteStory(id);
      const remaining = stories.filter((s) => s.id !== id);
      setStories(remaining);
      if (selectedId === id) {
        setSelectedId(remaining.length > 0 ? remaining[0].id : null);
      }
    } catch (err) {
      setError((err as Error).message);
    }
  };

  const handleStoryFieldChange = <K extends keyof Story>(field: K, value: Story[K]) => {
    setActiveStory((prev) => (prev ? { ...prev, [field]: value } : prev));
    setDirty(true);
  };

  const handleSaveStory = async () => {
    if (!activeStory) return;
    setSaving(true);
    setError(null);
    try {
      const updated = await storyApi.updateStory(activeStory.id, {
        title: activeStory.title.trim() || 'Untitled Story',
        premise: activeStory.premise ?? undefined,
        genre: activeStory.genre ?? undefined,
        tone: activeStory.tone ?? undefined,
        writingStyle: activeStory.writingStyle ?? undefined,
        targetAudience: activeStory.targetAudience ?? undefined,
        content: activeStory.content ?? '',
        status: activeStory.status,
      });
      setActiveStory(updated);
      setDirty(false);
      await loadStories(updated.id);
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setSaving(false);
    }
  };

  const handlePlotSaved = async (updatedPlot: Plot) => {
    setActiveStory((prev) => (prev ? { ...prev, plot: updatedPlot } : prev));
    await loadStories(activeStory?.id);
  };

  return (
    <div className="app-shell">
      <Sidebar
        stories={stories}
        selectedId={selectedId}
        searchQuery={searchQuery}
        onSearchChange={setSearchQuery}
        onSelectStory={(id) => {
          setError(null);
          setSelectedId(id);
        }}
        onOpenIdeaModal={() => setShowIdeaModal(true)}
        onCreateBlank={handleCreateBlank}
        onDeleteStory={handleDeleteStory}
      />

      <main className="main-area">
        {error && (
          <div style={{ padding: '12px 24px 0' }}>
            <div className="alert-error">
              <span>{error}</span>
              <button
                style={{ background: 'none', border: 'none', cursor: 'pointer', color: 'inherit' }}
                onClick={() => setError(null)}
              >
                <X size={15} />
              </button>
            </div>
          </div>
        )}

        {activeStory ? (
          <>
            <header className="topbar">
              <div className="topbar-left">
                <input
                  className="title-input"
                  value={activeStory.title}
                  onChange={(e) => handleStoryFieldChange('title', e.target.value)}
                />
                {dirty && <span className="badge badge-accent">Unsaved</span>}
              </div>

              <div className="topbar-right">
                <button
                  className="btn btn-primary"
                  onClick={handleSaveStory}
                  disabled={saving || !dirty}
                >
                  <Save size={14} />
                  {saving ? 'Saving...' : 'Save Story'}
                </button>
                <button
                  className="btn btn-icon"
                  onClick={() => setDark((d) => !d)}
                  title="Toggle color theme"
                >
                  {dark ? <Sun size={16} /> : <Moon size={16} />}
                </button>
              </div>
            </header>

            <nav className="tabs-bar">
              <button
                className={`tab-btn ${activeTab === 'write' ? 'active' : ''}`}
                onClick={() => setActiveTab('write')}
              >
                <BookText size={15} />
                Write &amp; Stream
              </button>
              <button
                className={`tab-btn ${activeTab === 'plot' ? 'active' : ''}`}
                onClick={() => setActiveTab('plot')}
              >
                <Map size={15} />
                Plot &amp; World Bible
              </button>
              <button
                className={`tab-btn ${activeTab === 'rag' ? 'active' : ''}`}
                onClick={() => setActiveTab('rag')}
              >
                <Database size={15} />
                RAG Inspector
              </button>
            </nav>

            {activeTab === 'write' && (
              <StoryEditorPanel
                story={activeStory}
                onStoryFieldChange={handleStoryFieldChange}
                onStoryUpdated={async () => {
                  await loadSelectedStory(activeStory.id);
                  await loadStories(activeStory.id);
                }}
                onError={setError}
              />
            )}

            {activeTab === 'plot' && (
              <PlotBiblePanel
                storyId={activeStory.id}
                plot={activeStory.plot}
                onPlotSaved={handlePlotSaved}
                onError={setError}
              />
            )}

            {activeTab === 'rag' && (
              <RagInspectorPanel storyId={activeStory.id} onError={setError} />
            )}
          </>
        ) : (
          <div className="empty-state">
            <div className="empty-card">
              <div className="brand-mark" style={{ width: 48, height: 48, margin: '0 auto', borderRadius: 14 }}>
                <Sparkles size={24} />
              </div>
              <h1>Write Stories with Local AI &amp; 8K RAG</h1>
              <p>
                Turn a quick idea into a structured plot with characters and world lore, then stream
                your story in real time from your local <code>llama.cpp</code> server.
              </p>
              <div style={{ display: 'flex', justifyContent: 'center', gap: 10 }}>
                <button className="btn btn-primary" onClick={() => setShowIdeaModal(true)}>
                  <Sparkles size={15} />
                  Generate Plot from Idea
                </button>
                <button className="btn" onClick={handleCreateBlank}>
                  <FilePlus2 size={15} />
                  New Blank Story
                </button>
                <button
                  className="btn btn-icon"
                  onClick={() => setDark((d) => !d)}
                  title="Toggle color theme"
                >
                  {dark ? <Sun size={16} /> : <Moon size={16} />}
                </button>
              </div>
            </div>
          </div>
        )}
      </main>

      {showIdeaModal && (
        <IdeaPlotModal
          onClose={() => setShowIdeaModal(false)}
          onStoryCreated={async (newId) => {
            setShowIdeaModal(false);
            await loadStories(newId);
            setActiveTab('write');
          }}
        />
      )}
    </div>
  );
}

export default App;
