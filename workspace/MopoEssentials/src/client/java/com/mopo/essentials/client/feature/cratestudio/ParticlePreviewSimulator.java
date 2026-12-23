package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectLayerData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lightweight bounded 3D particle simulator for Crate Studio live previews.
 * Mirrors all 20 server {@code EffectPlayer} shapes and provides server p/s cost estimates.
 */
public final class ParticlePreviewSimulator {
	public static final int MAX_PARTICLES = 260;

	public static final class SimParticle {
		public double x, y, z;
		public double vx, vy, vz;
		public int age;
		public int maxAge;
		public float size;
		public int startRgb;
		public int endRgb;
		public boolean diamondShape;

		void reset(double x, double y, double z, double vx, double vy, double vz,
				   int maxAge, float size, int startRgb, int endRgb, boolean diamondShape) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
			this.age = 0;
			this.maxAge = Math.max(4, maxAge);
			this.size = size;
			this.startRgb = startRgb & 0x00FFFFFF;
			this.endRgb = endRgb & 0x00FFFFFF;
			this.diamondShape = diamondShape;
		}
	}

	private final List<SimParticle> active = new ArrayList<>(MAX_PARTICLES);
	private final List<SimParticle> pool = new ArrayList<>(MAX_PARTICLES);
	private final List<SimParticle> readOnlyView = Collections.unmodifiableList(active);

	public void clear() {
		pool.addAll(active);
		active.clear();
	}

	public int activeCount() {
		return active.size();
	}

	public List<SimParticle> particles() {
		return readOnlyView;
	}

	public void stepTick() {
		for (int i = active.size() - 1; i >= 0; i--) {
			SimParticle p = active.get(i);
			p.age++;
			if (p.age >= p.maxAge) {
				int last = active.size() - 1;
				active.set(i, active.get(last));
				active.remove(last);
				if (pool.size() < MAX_PARTICLES) pool.add(p);
				continue;
			}
			p.x += p.vx;
			p.y += p.vy;
			p.z += p.vz;
			p.vx *= 0.94;
			p.vz *= 0.94;
		}
	}

	public void emitEffectTick(EffectData effect, int tick, int soloLayerIndex) {
		if (effect == null || effect.layers == null) return;
		for (int i = 0; i < effect.layers.size(); i++) {
			if (soloLayerIndex >= 0 && i != soloLayerIndex) continue;
			EffectLayerData layer = effect.layers.get(i);
			if (layer == null) continue;
			int interval = Math.max(1, layer.intervalTicks);
			if (tick != 0 && (tick % interval) != 0) continue;
			emitLayer(layer, tick);
		}
	}

	public void emitEffectBurst(EffectData effect) {
		if (effect == null || effect.layers == null) return;
		for (EffectLayerData layer : effect.layers) {
			if (layer == null) continue;
			emitLayer(layer, 0);
		}
	}

	private void emitLayer(EffectLayerData layer, int tick) {
		double t = tick * 0.12;
		int count = Math.max(1, Math.min(48, layer.count));
		double r = layer.radius;
		double h = layer.height;
		double cy = layer.yOffset;
		String shape = layer.shape == null ? "RING" : layer.shape.toUpperCase(Locale.ROOT);
		String particle = layer.particle == null ? "DUST" : layer.particle.toUpperCase(Locale.ROOT);

		int startRgb = resolveStartColor(particle, layer.colorHex);
		int endRgb = resolveEndColor(particle, layer.colorHex, layer.colorEndHex, startRgb);
		float baseSize = resolveSize(particle, layer.dustSize);
		boolean diamond = isDiamondParticle(particle);
		double baseRise = resolveBaseRise(particle);
		int life = resolveLifetime(particle, layer.intervalTicks);
		double spd = Math.max(0.0, layer.speed);
		ThreadLocalRandom rng = ThreadLocalRandom.current();

		switch (shape) {
			case "RING", "HALO" -> {
				for (int i = 0; i < count; i++) {
					double angle = (Math.PI * 2.0 * i / count) + t;
					spawn(Math.cos(angle) * r, cy, Math.sin(angle) * r,
							0, baseRise + spd * 0.15, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "HELIX" -> {
				for (int i = 0; i < count; i++) {
					double prog = (double) i / count;
					double angle = prog * Math.PI * 4.0 + t;
					spawn(Math.cos(angle) * r, cy + prog * h, Math.sin(angle) * r,
							0, baseRise + spd * 0.12, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "DOUBLE_HELIX" -> {
				int half = Math.max(1, count / 2);
				for (int i = 0; i < half; i++) {
					double prog = (double) i / half;
					double angle = prog * Math.PI * 4.0 + t;
					double y = cy + prog * h;
					spawn(Math.cos(angle) * r, y, Math.sin(angle) * r,
							0, baseRise, 0, life, baseSize, startRgb, endRgb, diamond);
					spawn(Math.cos(angle + Math.PI) * r, y, Math.sin(angle + Math.PI) * r,
							0, baseRise, 0, life, baseSize, endRgb, startRgb, diamond);
				}
			}
			case "SPIRAL" -> {
				for (int i = 0; i < count; i++) {
					double prog = (double) i / count;
					double sr = r * prog;
					double angle = prog * Math.PI * 6.0 + t * 1.4;
					spawn(Math.cos(angle) * sr, cy + prog * h, Math.sin(angle) * sr,
							0, baseRise, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "VORTEX" -> {
				for (int i = 0; i < count; i++) {
					double prog = (double) i / count;
					double vr = r * (1.0 - prog * 0.72);
					double angle = prog * Math.PI * 5.0 - t * 1.6;
					spawn(Math.cos(angle) * vr, cy + prog * h, Math.sin(angle) * vr,
							0, baseRise + 0.008, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "SPHERE" -> {
				double golden = Math.PI * (3.0 - Math.sqrt(5.0));
				for (int i = 0; i < count; i++) {
					double y = 1.0 - (i / (double) Math.max(1, count - 1)) * 2.0;
					double rad = Math.sqrt(Math.max(0.0, 1.0 - y * y));
					double theta = golden * i + t;
					spawn(Math.cos(theta) * rad * r, cy + y * r, Math.sin(theta) * rad * r,
							0, baseRise, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "BEAM" -> {
				double spread = r * 0.25;
				for (int i = 0; i < count; i++) {
					double prog = (double) i / count;
					double ox = (rng.nextDouble() - 0.5) * spread;
					double oz = (rng.nextDouble() - 0.5) * spread;
					spawn(ox, cy + prog * h, oz,
							0, Math.max(0.015, baseRise + spd * 0.2), 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "FOUNTAIN" -> {
				for (int i = 0; i < count; i++) {
					double angle = (Math.PI * 2.0 * i / count) + t * 0.6;
					double dx = Math.cos(angle) * r * 0.055;
					double dz = Math.sin(angle) * r * 0.055;
					spawn(dx * 1.8, cy, dz * 1.8,
							dx, Math.max(0.04, h * 0.045), dz, life + 6, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "BURST" -> {
				for (int i = 0; i < count; i++) {
					double ox = (rng.nextDouble() - 0.5) * r * 0.14;
					double oy = (rng.nextDouble() - 0.5) * h * 0.14;
					double oz = (rng.nextDouble() - 0.5) * r * 0.14;
					spawn(ox, cy + oy, oz, ox * 1.1, oy * 1.1 + baseRise, oz * 1.1,
							life + 6, baseSize * 1.08f, startRgb, endRgb, diamond);
				}
			}
			case "STAR" -> {
				int points = 10;
				double outerR = r;
				double innerR = r * 0.42;
				double[] vx = new double[points];
				double[] vz = new double[points];
				for (int i = 0; i < points; i++) {
					double a = (Math.PI * 2.0 * i / points) + t * 0.7;
					double rad = (i % 2 == 0) ? outerR : innerR;
					vx[i] = Math.cos(a) * rad;
					vz[i] = Math.sin(a) * rad;
				}
				for (int i = 0; i < count; i++) {
					double pos = ((double) i / count) * points;
					int seg = ((int) Math.floor(pos)) % points;
					int next = (seg + 1) % points;
					double frac = pos - Math.floor(pos);
					spawn(vx[seg] + (vx[next] - vx[seg]) * frac, cy, vz[seg] + (vz[next] - vz[seg]) * frac,
							0, baseRise, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "SHOCKWAVE" -> {
				double sr = r * (((tick % 24) + 1) / 24.0);
				for (int i = 0; i < count; i++) {
					double angle = (Math.PI * 2.0 * i / count);
					double vx = Math.cos(angle) * 0.035;
					double vz = Math.sin(angle) * 0.035;
					spawn(Math.cos(angle) * sr, cy, Math.sin(angle) * sr,
							vx, baseRise, vz, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "TORNADO" -> {
				for (int i = 0; i < count; i++) {
					double prog = (double) i / count;
					double vr = r * (0.22 + prog * 1.15);
					double angle = prog * Math.PI * 8.0 + t * 2.2;
					spawn(Math.cos(angle) * vr, cy + prog * h, Math.sin(angle) * vr,
							0, baseRise + 0.01, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "PILLARS" -> {
				int perPillar = Math.max(1, count / 4);
				for (int q = 0; q < 4; q++) {
					double angle = q * (Math.PI / 2.0) + t * 0.35;
					double px = Math.cos(angle) * r;
					double pz = Math.sin(angle) * r;
					for (int i = 0; i < perPillar; i++) {
						double prog = perPillar == 1 ? 0.5 : (double) i / (perPillar - 1);
						spawn(px, cy + prog * h, pz,
								0, baseRise + 0.008, 0, life, baseSize, startRgb, endRgb, diamond);
					}
				}
			}
			case "ORBIT_RINGS" -> {
				int half = Math.max(1, count / 2);
				double tilt = Math.toRadians(40.0);
				double cosT = Math.cos(tilt);
				double sinT = Math.sin(tilt);
				for (int i = 0; i < half; i++) {
					double a1 = (Math.PI * 2.0 * i / half) + t * 1.2;
					double ox1 = Math.cos(a1) * r;
					double oz1 = Math.sin(a1) * r;
					spawn(ox1, cy + oz1 * sinT, oz1 * cosT, 0, 0, 0, life, baseSize, startRgb, endRgb, diamond);

					double a2 = (Math.PI * 2.0 * i / half) - t * 1.2;
					double ox2 = Math.cos(a2) * r;
					double oz2 = Math.sin(a2) * r;
					spawn(ox2, cy - oz2 * sinT, oz2 * cosT, 0, 0, 0, life, baseSize, endRgb, startRgb, diamond);
				}
			}
			case "RUNE_CIRCLE" -> {
				int outerCount = Math.max(4, (count * 2) / 3);
				int innerCount = Math.max(4, count - outerCount);
				for (int i = 0; i < outerCount; i++) {
					double angle = (Math.PI * 2.0 * i / outerCount) + t * 0.5;
					spawn(Math.cos(angle) * r, cy, Math.sin(angle) * r,
							0, baseRise * 0.4, 0, life, baseSize, startRgb, endRgb, diamond);
				}
				double ir = r * 0.78;
				double[] sqX = new double[4];
				double[] sqZ = new double[4];
				for (int q = 0; q < 4; q++) {
					double a = q * (Math.PI / 2.0) - t * 0.7;
					sqX[q] = Math.cos(a) * ir;
					sqZ[q] = Math.sin(a) * ir;
				}
				for (int i = 0; i < innerCount; i++) {
					double pos = ((double) i / innerCount) * 4.0;
					int seg = ((int) Math.floor(pos)) % 4;
					int next = (seg + 1) % 4;
					double frac = pos - Math.floor(pos);
					spawn(sqX[seg] + (sqX[next] - sqX[seg]) * frac, cy, sqZ[seg] + (sqZ[next] - sqZ[seg]) * frac,
							0, baseRise * 0.4, 0, life, baseSize, endRgb, startRgb, diamond);
				}
			}
			case "GALAXY" -> {
				for (int i = 0; i < count; i++) {
					int arm = i % 3;
					double prog = (double) i / count;
					double gr = r * prog;
					double angle = arm * (Math.PI * 2.0 / 3.0) + prog * 3.8 + t * 0.8;
					double wy = Math.sin(prog * Math.PI * 2.0 + t) * h * 0.12;
					spawn(Math.cos(angle) * gr, cy + wy, Math.sin(angle) * gr,
							0, baseRise * 0.3, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "RAIN" -> {
				for (int i = 0; i < count; i++) {
					double a = rng.nextDouble() * Math.PI * 2.0;
					double dr = Math.sqrt(rng.nextDouble()) * r;
					spawn(Math.cos(a) * dr, cy + h, Math.sin(a) * dr,
							(rng.nextDouble() - 0.5) * 0.015, -0.055 - spd * 0.18, (rng.nextDouble() - 0.5) * 0.015,
							life + 14, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "HEART_WAVE" -> {
				double cosR = Math.cos(t * 0.5);
				double sinR = Math.sin(t * 0.5);
				double scale = r / 16.0;
				for (int i = 0; i < count; i++) {
					double a = (Math.PI * 2.0 * i / count);
					double hx = 16.0 * Math.pow(Math.sin(a), 3);
					double hz = 13.0 * Math.cos(a) - 5.0 * Math.cos(2.0 * a) - 2.0 * Math.cos(3.0 * a) - Math.cos(4.0 * a);
					double rx = (hx * cosR - hz * sinR) * scale;
					double rz = (hx * sinR + hz * cosR) * scale;
					spawn(rx, cy, rz, 0, baseRise, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			case "CROWN" -> {
				for (int i = 0; i < count; i++) {
					double angle = (Math.PI * 2.0 * i / count) + t * 0.8;
					double wy = Math.abs(Math.sin(angle * 3.0)) * h * 0.45;
					spawn(Math.cos(angle) * r, cy + wy, Math.sin(angle) * r,
							0, baseRise * 0.5, 0, life, baseSize, startRgb, endRgb, diamond);
				}
			}
			default -> spawn(0, cy, 0, (rng.nextDouble() - 0.5) * 0.04, 0.02, (rng.nextDouble() - 0.5) * 0.04,
					life, baseSize, startRgb, endRgb, diamond);
		}
	}

	private void spawn(double x, double y, double z, double vx, double vy, double vz,
					   int maxAge, float size, int startRgb, int endRgb, boolean diamond) {
		SimParticle p;
		if (active.size() >= MAX_PARTICLES) {
			p = active.remove(0);
		} else if (!pool.isEmpty()) {
			p = pool.remove(pool.size() - 1);
		} else {
			p = new SimParticle();
		}
		p.reset(x, y, z, vx, vy, vz, maxAge, size, startRgb, endRgb, diamond);
		active.add(p);
	}

	public static double estimateParticlesPerSecond(EffectData effect) {
		if (effect == null || effect.layers == null) return 0.0;
		double total = 0.0;
		for (EffectLayerData l : effect.layers) {
			if (l == null) continue;
			int cnt = Math.max(1, Math.min(48, l.count));
			int interval = Math.max(1, l.intervalTicks);
			total += cnt * (20.0 / interval);
		}
		return total;
	}

	public static String performanceLabel(double pps) {
		if (pps <= 100.0) return "LOW";
		if (pps <= 220.0) return "MED";
		return "HIGH";
	}

	public static int performanceColor(double pps) {
		if (pps <= 100.0) return 0xFF4ADE80;
		if (pps <= 220.0) return 0xFFFFD166;
		return 0xFFF87171;
	}

	private static int resolveStartColor(String particle, String hex) {
		return switch (particle) {
			case "FLAME", "SMALL_FLAME", "LAVA" -> 0xFF6B2B;
			case "SOUL_FIRE_FLAME" -> 0x38BDF8;
			case "COPPER_FIRE_FLAME" -> 0x34D399;
			case "END_ROD" -> 0xFFFBEB;
			case "SNOWFLAKE" -> 0xE0F2FE;
			case "CHERRY_LEAVES" -> 0xF9A8D4;
			case "TOTEM_OF_UNDYING" -> 0xFACC15;
			case "WITCH", "PORTAL", "REVERSE_PORTAL", "DRAGON_BREATH" -> 0xC084FC;
			case "ELECTRIC_SPARK" -> 0x7DD3FC;
			case "HEART" -> 0xFB7185;
			case "HAPPY_VILLAGER" -> 0x4ADE80;
			case "SCULK_SOUL", "SOUL" -> 0x22D3EE;
			case "BUBBLE_POP", "NAUTILUS" -> 0x38BDF8;
			case "FIREWORK", "GLOW" -> 0xFEF08A;
			case "WAX_ON" -> 0xFBBF24;
			case "CRIT", "ENCHANTED_HIT" -> 0xFDE047;
			case "CLOUD", "GUST" -> 0xE2E8F0;
			default -> parseHexRgb(hex, 0xFFD166);
		};
	}

	private static int resolveEndColor(String particle, String startHex, String endHex, int startRgb) {
		if ("DUST_COLOR_TRANSITION".equals(particle)) {
			return parseHexRgb(endHex, startRgb);
		}
		return switch (particle) {
			case "FLAME", "SMALL_FLAME" -> 0xFACC15;
			case "TOTEM_OF_UNDYING" -> 0x4ADE80;
			case "PORTAL", "REVERSE_PORTAL" -> 0x6366F1;
			case "FIREWORK" -> parseHexRgb(endHex, 0xFF6B6B);
			case "SNOWFLAKE" -> 0x7DD3FC;
			case "DUST" -> parseHexRgb(startHex, startRgb);
			default -> startRgb;
		};
	}

	private static float resolveSize(String particle, float dustSize) {
		float ds = Math.max(0.25f, Math.min(2.0f, dustSize));
		return switch (particle) {
			case "DUST", "DUST_COLOR_TRANSITION" -> ds;
			case "END_ROD", "ELECTRIC_SPARK", "CRIT", "ENCHANTED_HIT" -> 0.55f;
			case "CHERRY_LEAVES", "SNOWFLAKE" -> 0.72f;
			case "FLAME", "SOUL_FIRE_FLAME", "COPPER_FIRE_FLAME" -> 0.78f;
			case "FIREWORK", "TOTEM_OF_UNDYING" -> 0.74f;
			case "CLOUD", "GUST" -> 0.95f;
			default -> 0.65f;
		};
	}

	private static boolean isDiamondParticle(String particle) {
		return switch (particle) {
			case "END_ROD", "FIREWORK", "ELECTRIC_SPARK", "ENCHANT", "TOTEM_OF_UNDYING", "WAX_ON", "CRIT", "ENCHANTED_HIT", "GLOW" -> true;
			default -> false;
		};
	}

	private static double resolveBaseRise(String particle) {
		return switch (particle) {
			case "FLAME", "SOUL_FIRE_FLAME", "COPPER_FIRE_FLAME", "SMALL_FLAME" -> 0.018;
			case "SNOWFLAKE", "CHERRY_LEAVES" -> -0.012;
			case "BUBBLE_POP", "SCULK_SOUL", "SOUL", "END_ROD" -> 0.01;
			default -> 0.0;
		};
	}

	private static int resolveLifetime(String particle, int intervalTicks) {
		int base = Math.max(10, Math.min(24, intervalTicks + 10));
		return switch (particle) {
			case "SNOWFLAKE", "CHERRY_LEAVES" -> base + 8;
			case "FIREWORK", "TOTEM_OF_UNDYING" -> base + 4;
			default -> base;
		};
	}

	private static int parseHexRgb(String hex, int fallback) {
		if (hex == null || hex.isBlank()) return fallback;
		String clean = hex.trim().replace("#", "");
		if (clean.length() != 6) return fallback;
		try {
			return Integer.parseInt(clean, 16) & 0x00FFFFFF;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
