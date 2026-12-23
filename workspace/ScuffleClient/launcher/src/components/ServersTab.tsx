import { useState } from 'react';
import { Copy, Check, Play } from 'lucide-react';
import type { McAccount, McInstance } from '../types';
import { MinecraftBlockIcon, SkygenIslandArt } from './SkygenArt';

interface Props {
  instances: McInstance[];
  accounts: McAccount[];
  onLaunchInstance: (instance: McInstance) => Promise<void>;
}

export function ServersTab({ instances, accounts, onLaunchInstance }: Props) {
  const [copied, setCopied] = useState(false);

  const defaultInstance = instances[0];
  const defaultAccount = accounts.find((a) => a.id === defaultInstance?.accountId) ?? accounts[0];

  const copyIp = () => {
    void navigator.clipboard.writeText('Scufflemc.net');
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div className="stack" style={{ gap: 18 }}>
      <div className="row">
        <MinecraftBlockIcon variant="generator" size={28} />
        <div>
          <h2>Recommended Skygens Server</h2>
          <p className="muted">The official Skygens network built for ScuffleClient.</p>
        </div>
      </div>

      <div className="hero-banner" style={{ minHeight: 230 }}>
        <div className="hero-island-wrap">
          <SkygenIslandArt size={172} />
        </div>

        <div className="stack" style={{ gap: 6, maxWidth: '66%' }}>
          <div className="row">
            <span className="pill online">Official Recommended Server</span>
            <span className="pill in-game">Skygens Network</span>
          </div>
          <div className="hero-headline" style={{ maxWidth: '100%' }}>
            Scufflemc.net
          </div>
          <div className="hero-sub">
            Floating Sky Islands, Emerald & Amethyst Generators, Custom Upgrades, and Competitive PvP on Minecraft 26.3.
          </div>
        </div>

        <div className="hero-actions">
          <button className="launch-btn-lunar" onClick={copyIp}>
            {copied ? <Check size={17} /> : <Copy size={17} />}
            {copied ? 'COPIED IP: Scufflemc.net' : 'COPY IP: Scufflemc.net'}
          </button>

          {defaultInstance && defaultAccount && (
            <button
              className="btn btn-purple"
              style={{ padding: '12px 18px' }}
              onClick={() => onLaunchInstance(defaultInstance)}
            >
              <Play size={15} fill="currentColor" /> Launch Client ({defaultInstance.name})
            </button>
          )}
        </div>
      </div>

      <div className="news-grid">
        <div className="card stack">
          <div className="row">
            <MinecraftBlockIcon variant="emerald" size={26} />
            <strong>Emerald Generators</strong>
          </div>
          <p className="muted">Upgrade resource gens on your island and gear up fast for void raids.</p>
        </div>
        <div className="card stack">
          <div className="row">
            <MinecraftBlockIcon variant="amethyst" size={26} />
            <strong>Amethyst Void Tiers</strong>
          </div>
          <p className="muted">Unlock purple void crystal tiers, island boosts, and custom enchants.</p>
        </div>
        <div className="card stack">
          <div className="row">
            <MinecraftBlockIcon variant="island" size={26} />
            <strong>Sky Island Raids</strong>
          </div>
          <p className="muted">Team up with friends from your ScuffleClient Friends list on Scufflemc.net.</p>
        </div>
      </div>
    </div>
  );
}
