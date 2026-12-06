import { useState } from 'react';
import { Database, RefreshCw, Search } from 'lucide-react';
import { storyApi } from '../api/storyApi';
import type { RagDocument } from '../types/story';

interface RagInspectorPanelProps {
  storyId: number;
  onError: (msg: string) => void;
}

export function RagInspectorPanel({ storyId, onError }: RagInspectorPanelProps) {
  const [query, setQuery] = useState('');
  const [topK, setTopK] = useState(6);
  const [results, setResults] = useState<RagDocument[]>([]);
  const [searching, setSearching] = useState(false);
  const [reindexing, setReindexing] = useState(false);
  const [indexedCount, setIndexedCount] = useState<number | null>(null);

  const handleSearch = async () => {
    if (!query.trim()) return;
    setSearching(true);
    try {
      const docs = await storyApi.searchRag(storyId, query.trim(), topK);
      setResults(docs);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setSearching(false);
    }
  };

  const handleReindex = async () => {
    setReindexing(true);
    try {
      const res = await storyApi.reindexRag(storyId);
      setIndexedCount(res.indexedDocuments);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setReindexing(false);
    }
  };

  return (
    <div className="studio-scroll">
      <div className="studio-container">
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">RAG Vector Memory Inspector</h3>
              <p style={{ margin: '4px 0 0', fontSize: 13, color: 'var(--text-secondary)' }}>
                Preview which plot, character, lore, and prose chunks will be retrieved for your next scene.
              </p>
            </div>
            <button className="btn" onClick={handleReindex} disabled={reindexing}>
              <RefreshCw size={14} />
              {reindexing ? 'Reindexing...' : 'Reindex Story Vectors'}
            </button>
          </div>

          {indexedCount !== null && (
            <div className="badge badge-success" style={{ marginBottom: 14 }}>
              <Database size={12} />
              Indexed {indexedCount} chunks into vector store
            </div>
          )}

          <div style={{ display: 'flex', gap: 10 }}>
            <input
              className="input"
              placeholder="Query vector store (e.g. 'Lyra astrolabe prophecy')..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') void handleSearch();
              }}
            />
            <input
              type="number"
              min={1}
              max={15}
              className="compact-number"
              style={{ height: 36 }}
              value={topK}
              onChange={(e) => setTopK(Number(e.target.value) || 6)}
            />
            <button className="btn btn-primary" onClick={handleSearch} disabled={searching}>
              <Search size={14} />
              {searching ? 'Searching...' : 'Search'}
            </button>
          </div>
        </div>

        {results.map((doc) => {
          const section = String(doc.metadata?.section ?? 'CHUNK');
          const scorePct = doc.score != null ? Math.round(doc.score * 100) : null;
          return (
            <div key={doc.id} className="rag-chunk-card">
              <div className="rag-chunk-top">
                <span className="badge badge-accent">{section}</span>
                {scorePct !== null && <span className="badge">Similarity: {scorePct}%</span>}
              </div>
              <div className="rag-chunk-text">{doc.content}</div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
