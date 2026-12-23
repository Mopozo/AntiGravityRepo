export function SkygenIslandArt({ size = 148 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 128 128"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      style={{ shapeRendering: 'crispEdges' }}
    >
      {/* Ambient purple/green void glow */}
      <circle cx="64" cy="64" r="56" fill="url(#skygenGlow)" />

      {/* Floating sparkles / void particles */}
      <rect x="18" y="26" width="4" height="4" fill="#4ade80" />
      <rect x="104" y="22" width="4" height="4" fill="#c084fc" />
      <rect x="24" y="88" width="4" height="4" fill="#a855f7" />
      <rect x="98" y="82" width="4" height="4" fill="#22c55e" />

      {/* Bottom tapered obsidian/purple island rock */}
      <rect x="44" y="82" width="40" height="10" fill="#2e1065" />
      <rect x="52" y="92" width="24" height="10" fill="#1e1b4b" />
      <rect x="58" y="102" width="12" height="8" fill="#171333" />

      {/* Mid stone + amethyst ore veins */}
      <rect x="28" y="68" width="72" height="14" fill="#3b0764" />
      <rect x="34" y="72" width="10" height="6" fill="#a855f7" />
      <rect x="76" y="70" width="12" height="6" fill="#9333ea" />
      <rect x="56" y="74" width="10" height="6" fill="#22c55e" />

      {/* Emerald-infused Skyblock grass top */}
      <rect x="24" y="56" width="80" height="12" fill="#16a34a" />
      <rect x="24" y="56" width="80" height="5" fill="#4ade80" />
      <rect x="32" y="64" width="8" height="6" fill="#22c55e" />
      <rect x="60" y="64" width="12" height="7" fill="#22c55e" />
      <rect x="86" y="64" width="8" height="5" fill="#16a34a" />

      {/* Skygen Emerald & Amethyst Generator Core on top of island */}
      <rect x="52" y="34" width="24" height="22" fill="#581c87" />
      <rect x="54" y="36" width="20" height="18" fill="#7e22ce" />
      <rect x="58" y="38" width="12" height="14" fill="#22c55e" />
      <rect x="60" y="40" width="8" height="8" fill="#86efac" />
      {/* Generator pedestal */}
      <rect x="48" y="52" width="32" height="4" fill="#c084fc" />

      {/* Floating mini block cube left */}
      <rect x="14" y="48" width="10" height="10" fill="#7e22ce" />
      <rect x="14" y="48" width="10" height="4" fill="#c084fc" />

      {/* Floating mini emerald block right */}
      <rect x="104" y="44" width="10" height="10" fill="#16a34a" />
      <rect x="104" y="44" width="10" height="4" fill="#4ade80" />

      <defs>
        <radialGradient id="skygenGlow" cx="0" cy="0" r="1" gradientUnits="userSpaceOnUse" gradientTransform="translate(64 64) rotate(90) scale(56)">
          <stop stopColor="#9333ea" stopOpacity="0.45" />
          <stop offset="0.6" stopColor="#22c55e" stopOpacity="0.16" />
          <stop offset="1" stopColor="#090712" stopOpacity="0" />
        </radialGradient>
      </defs>
    </svg>
  );
}

export function MinecraftBlockIcon({
  variant = 'emerald',
  size = 28,
}: {
  variant?: 'emerald' | 'amethyst' | 'generator' | 'island';
  size?: number;
}) {
  const palettes = {
    emerald: { top: '#86efac', left: '#22c55e', right: '#15803d', core: '#bbf7d0' },
    amethyst: { top: '#e9d5ff', left: '#a855f7', right: '#6b21a8', core: '#f3e8ff' },
    generator: { top: '#4ade80', left: '#9333ea', right: '#3b0764', core: '#86efac' },
    island: { top: '#4ade80', left: '#7e22ce', right: '#2e1065', core: '#22c55e' },
  }[variant];

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 32 32"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      style={{ shapeRendering: 'crispEdges', flexShrink: 0 }}
    >
      {/* Top face */}
      <polygon points="16,3 29,9 16,15 3,9" fill={palettes.top} />
      {/* Left face */}
      <polygon points="3,9 16,15 16,29 3,23" fill={palettes.left} />
      {/* Right face */}
      <polygon points="29,9 16,15 16,29 29,23" fill={palettes.right} />
      {/* Pixel highlight core */}
      <rect x="13" y="7" width="6" height="3" fill={palettes.core} opacity="0.85" />
    </svg>
  );
}
