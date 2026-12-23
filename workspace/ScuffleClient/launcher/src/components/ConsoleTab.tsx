import { useEffect, useRef } from 'react';
import { Terminal, ExternalLink, Trash2, Square } from 'lucide-react';
import type { McInstance } from '../types';

interface Props {
  instances: McInstance[];
  activeInstanceId: string;
  onSelectInstance: (id: string) => void;
  logsByInstance: Record<string, string[]>;
  runningIds: string[];
  onClearLogs: (id: string) => void;
  onPopOut?: (id: string, name: string) => void;
  onStopInstance: (id: string) => void;
  standalone?: boolean;
}

export function ConsoleTab({
  instances,
  activeInstanceId,
  onSelectInstance,
  logsByInstance,
  runningIds,
  onClearLogs,
  onPopOut,
  onStopInstance,
  standalone = false,
}: Props) {
  const bottomRef = useRef<HTMLDivElement | null>(null);
  const selected = instances.find((i) => i.id === activeInstanceId) ?? instances[0];
  const currentId = selected?.id ?? activeInstanceId;
  const lines = logsByInstance[currentId] ?? [];
  const isRunning = runningIds.includes(currentId);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [lines.length]);

  return (
    <div
      className="stack"
      style={{
        height: standalone ? '100vh' : 'calc(100vh - 102px)',
        padding: standalone ? 16 : 0,
        background: standalone ? 'var(--bg-primary)' : undefined,
      }}
    >
      <div className="row-between">
        <div className="row">
          <Terminal size={18} color="#4ade80" />
          <div>
            <h2>Client Console</h2>
            <span className="muted">Live Minecraft JVM & ScuffleClient output</span>
          </div>
        </div>

        <div className="row">
          {!standalone && instances.length > 0 && (
            <select value={currentId} onChange={(e) => onSelectInstance(e.target.value)}>
              {instances.map((i) => (
                <option key={i.id} value={i.id}>
                  {i.name} {runningIds.includes(i.id) ? '(Running)' : ''}
                </option>
              ))}
            </select>
          )}

          {isRunning && (
            <button className="btn btn-danger" onClick={() => onStopInstance(currentId)}>
              <Square size={14} /> Stop
            </button>
          )}

          <button className="btn" onClick={() => onClearLogs(currentId)}>
            <Trash2 size={14} /> Clear
          </button>

          {!standalone && onPopOut && selected && (
            <button
              className="btn btn-purple"
              onClick={() => onPopOut(selected.id, selected.name)}
            >
              <ExternalLink size={14} /> Pop Out Window
            </button>
          )}
        </div>
      </div>

      <div
        className="card"
        style={{
          flex: 1,
          minHeight: 0,
          overflowY: 'auto',
          background: '#06040b',
          fontFamily: "'Cascadia Code', 'Consolas', monospace",
          fontSize: 12,
          lineHeight: 1.5,
          padding: 14,
          userSelect: 'text',
        }}
      >
        {lines.length === 0 ? (
          <div className="muted">
            No console output yet. Launch a profile to watch real-time Minecraft logs here.
          </div>
        ) : (
          lines.map((line, idx) => (
            <div
              key={idx}
              style={{
                color:
                  line.includes('ERROR') || line.includes('Exception')
                    ? '#c084fc'
                    : line.includes('[ScuffleLauncher]')
                    ? '#4ade80'
                    : '#e2e8f0',
                whiteSpace: 'pre-wrap',
                wordBreak: 'break-word',
              }}
            >
              {line}
            </div>
          ))
        )}
        <div ref={bottomRef} />
      </div>
    </div>
  );
}
