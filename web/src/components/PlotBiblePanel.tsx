import { useEffect, useState } from 'react';
import { Loader2, Save, Sparkles } from 'lucide-react';
import { storyApi } from '../api/storyApi';
import type { Plot, PlotRequest } from '../types/story';

interface PlotBiblePanelProps {
  storyId: number;
  plot: Plot | null;
  onPlotSaved: (updated: Plot) => void;
  onError: (msg: string) => void;
}

const emptyPlotForm: PlotRequest = {
  summary: '',
  centralConflict: '',
  incitingIncident: '',
  risingAction: '',
  climax: '',
  fallingAction: '',
  resolution: '',
  themes: '',
  characters: '',
  worldDetails: '',
  plotBeats: '',
};

function toForm(plot: Plot | null): PlotRequest {
  if (!plot) return emptyPlotForm;
  return {
    summary: plot.summary ?? '',
    centralConflict: plot.centralConflict ?? '',
    incitingIncident: plot.incitingIncident ?? '',
    risingAction: plot.risingAction ?? '',
    climax: plot.climax ?? '',
    fallingAction: plot.fallingAction ?? '',
    resolution: plot.resolution ?? '',
    themes: plot.themes ?? '',
    characters: plot.characters ?? '',
    worldDetails: plot.worldDetails ?? '',
    plotBeats: plot.plotBeats ?? '',
  };
}

export function PlotBiblePanel({ storyId, plot, onPlotSaved, onError }: PlotBiblePanelProps) {
  const [form, setForm] = useState<PlotRequest>(() => toForm(plot));
  const [saving, setSaving] = useState(false);
  const [generating, setGenerating] = useState(false);

  useEffect(() => {
    setForm(toForm(plot));
  }, [storyId, plot]);

  const setField = (key: keyof PlotRequest, value: string) => {
    setForm((prev) => ({ ...prev, [key]: value }));
  };

  const handleSave = async () => {
    setSaving(true);
    try {
      const saved = await storyApi.upsertPlot(storyId, form);
      onPlotSaved(saved);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setSaving(false);
    }
  };

  const handleAiGenerate = async () => {
    setGenerating(true);
    try {
      const generated = await storyApi.generatePlotForStory(storyId, 5, true);
      setForm(toForm(generated));
      onPlotSaved(generated);
    } catch (err) {
      onError((err as Error).message);
    } finally {
      setGenerating(false);
    }
  };

  return (
    <div className="studio-scroll">
      <div className="studio-container">
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Plot, Characters &amp; World Bible</h3>
              <p style={{ margin: '4px 0 0', fontSize: 13, color: 'var(--text-secondary)' }}>
                All details stored here are automatically chunked (~350 tokens) and indexed into RAG for 8K-budgeted retrieval.
              </p>
            </div>
            <div style={{ display: 'flex', gap: 8 }}>
              <button className="btn" onClick={handleAiGenerate} disabled={generating || saving}>
                {generating ? <Loader2 size={14} className="spin" /> : <Sparkles size={14} />}
                {generating ? 'Generating...' : 'AI Generate Plot'}
              </button>
              <button className="btn btn-primary" onClick={handleSave} disabled={saving || generating}>
                <Save size={14} />
                {saving ? 'Saving...' : 'Save Plot & Sync RAG'}
              </button>
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            <div className="field-group">
              <label className="field-label">Plot Summary</label>
              <textarea
                className="textarea"
                rows={3}
                value={form.summary}
                onChange={(e) => setField('summary', e.target.value)}
                placeholder="Overall story summary..."
              />
            </div>

            <div className="grid-2">
              <div className="field-group">
                <label className="field-label">Central Conflict</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.centralConflict}
                  onChange={(e) => setField('centralConflict', e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Themes</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.themes}
                  onChange={(e) => setField('themes', e.target.value)}
                />
              </div>
            </div>

            <div className="field-group">
              <label className="field-label">Characters (stored in Plot &amp; chunked for RAG)</label>
              <textarea
                className="textarea"
                rows={4}
                value={form.characters}
                onChange={(e) => setField('characters', e.target.value)}
                placeholder="Character names, roles, motivations, relationships..."
              />
            </div>

            <div className="field-group">
              <label className="field-label">World &amp; Lore Details (stored in Plot &amp; chunked for RAG)</label>
              <textarea
                className="textarea"
                rows={4}
                value={form.worldDetails}
                onChange={(e) => setField('worldDetails', e.target.value)}
                placeholder="Locations, magic/tech rules, factions, key artifacts..."
              />
            </div>

            <div className="field-group">
              <label className="field-label">Plot Beats / Scene Outline</label>
              <textarea
                className="textarea"
                rows={5}
                value={form.plotBeats}
                onChange={(e) => setField('plotBeats', e.target.value)}
                placeholder="1. Act I - ...&#10;2. Act II - ..."
              />
            </div>

            <div className="grid-2">
              <div className="field-group">
                <label className="field-label">Inciting Incident</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.incitingIncident}
                  onChange={(e) => setField('incitingIncident', e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Rising Action</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.risingAction}
                  onChange={(e) => setField('risingAction', e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Climax</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.climax}
                  onChange={(e) => setField('climax', e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Falling Action</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.fallingAction}
                  onChange={(e) => setField('fallingAction', e.target.value)}
                />
              </div>
              <div className="field-group">
                <label className="field-label">Resolution</label>
                <textarea
                  className="textarea"
                  rows={2}
                  value={form.resolution}
                  onChange={(e) => setField('resolution', e.target.value)}
                />
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
