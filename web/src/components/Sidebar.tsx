import { BookOpen, FilePlus2, Search, Sparkles, Trash2 } from 'lucide-react';
import type { StorySummary } from '../types/story';

interface SidebarProps {
  stories: StorySummary[];
  selectedId: number | null;
  searchQuery: string;
  onSearchChange: (q: string) => void;
  onSelectStory: (id: number) => void;
  onOpenIdeaModal: () => void;
  onCreateBlank: () => void;
  onDeleteStory: (id: number) => void;
}

export function Sidebar({
  stories,
  selectedId,
  searchQuery,
  onSearchChange,
  onSelectStory,
  onOpenIdeaModal,
  onCreateBlank,
  onDeleteStory,
}: SidebarProps) {
  const filtered = stories.filter((s) => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return true;
    return (
      s.title.toLowerCase().includes(q) ||
      (s.genre ?? '').toLowerCase().includes(q) ||
      (s.premise ?? '').toLowerCase().includes(q)
    );
  });

  return (
    <aside className="sidebar">
      <div className="sidebar-header">
        <div className="brand-row">
          <div className="brand-logo">
            <div className="brand-mark">
              <BookOpen size={17} />
            </div>
            <span>StoryForge</span>
          </div>
          <span className="badge badge-accent">8K RAG</span>
        </div>

        <div className="sidebar-actions">
          <button className="btn btn-primary" onClick={onOpenIdeaModal}>
            <Sparkles size={15} />
            From Idea
          </button>
          <button className="btn" onClick={onCreateBlank} title="New blank story">
            <FilePlus2 size={15} />
            Blank
          </button>
        </div>

        <div className="search-box">
          <Search size={14} />
          <input
            type="text"
            placeholder="Filter stories..."
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
          />
        </div>
      </div>

      <div className="story-list">
        {filtered.length === 0 ? (
          <div style={{ padding: '20px 10px', textAlign: 'center', fontSize: 13, color: 'var(--text-muted)' }}>
            {stories.length === 0 ? 'No stories yet. Start from an idea!' : 'No matching stories.'}
          </div>
        ) : (
          filtered.map((story) => (
            <div
              key={story.id}
              className={`story-item ${story.id === selectedId ? 'active' : ''}`}
              onClick={() => onSelectStory(story.id)}
              role="button"
              tabIndex={0}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') onSelectStory(story.id);
              }}
            >
              <div style={{ minWidth: 0, flex: 1 }}>
                <div className="story-item-title">{story.title}</div>
                <div className="story-item-meta">
                  {story.genre && <span>{story.genre}</span>}
                  <span>{story.wordCount ?? 0} words</span>
                  {story.hasPlot && <span>• Plot</span>}
                </div>
              </div>
              <button
                className="story-item-delete"
                title="Delete story"
                onClick={(e) => {
                  e.stopPropagation();
                  onDeleteStory(story.id);
                }}
              >
                <Trash2 size={14} />
              </button>
            </div>
          ))
        )}
      </div>

      <div className="sidebar-footer">
        <span>llama.cpp + Spring AI</span>
        <span>8,192 ctx</span>
      </div>
    </aside>
  );
}
