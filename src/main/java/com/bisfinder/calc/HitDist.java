package com.bisfinder.calc;

import java.util.Arrays;

/**
 * Probability distribution of one hitsplat's damage, split into accurate and inaccurate hits
 * (some effects only apply to accurate hits). Index = damage.
 */
final class HitDist
{
	double[] acc;
	double[] miss;

	private HitDist(int size)
	{
		acc = new double[size];
		miss = new double[size];
	}

	/** No damage at all. */
	static HitDist zero()
	{
		HitDist d = new HitDist(1);
		d.miss[0] = 1.0;
		return d;
	}

	/** Accuracy {@code p}, damage uniform in [min, max] when accurate, 0 when not. */
	static HitDist linear(double p, int min, int max)
	{
		min = Math.max(0, min);
		max = Math.max(min, max);
		HitDist d = new HitDist(max + 1);
		double each = p / (max - min + 1);
		for (int i = min; i <= max; i++)
		{
			d.acc[i] += each;
		}
		d.miss[0] += 1 - p;
		return d;
	}

	/** A single accurate hit of exactly {@code dmg} with probability {@code p}. */
	static HitDist single(double p, int dmg)
	{
		HitDist d = new HitDist(Math.max(0, dmg) + 1);
		d.acc[Math.max(0, dmg)] = p;
		d.miss[0] = 1 - p;
		return d;
	}

	/** A miss that still does {@code dmg} damage (0 for most). */
	static HitDist missed(int dmg)
	{
		HitDist d = new HitDist(dmg + 1);
		d.miss[dmg] = 1.0;
		return d;
	}

	/** A total whose chance of each amount of damage is known. */
	static HitDist of(double[] damage)
	{
		HitDist d = new HitDist(damage.length);
		d.acc = damage;
		return d;
	}

	/** The chance of each total of two amounts of damage. */
	static double[] add(double[] a, double[] b)
	{
		double[] out = new double[a.length + b.length - 1];
		for (int i = 0; i < a.length; i++)
		{
			for (int k = 0; a[i] > 0 && k < b.length; k++)
			{
				out[i + k] += a[i] * b[k];
			}
		}
		return out;
	}

	/** The chance of each amount of damage, landed or not. */
	double[] damage()
	{
		double[] out = acc.clone();
		for (int i = 0; i < out.length; i++)
		{
			out[i] += miss[i];
		}
		return out;
	}

	/** The chance of each total of this hit and a second one: {@code landed} if this one lands, {@code missed} if it doesn't. */
	double[] followedBy(HitDist landed, HitDist missed)
	{
		double[] a = add(acc, landed.damage());
		double[] b = add(miss, missed.damage());
		double[] out = Arrays.copyOf(a, Math.max(a.length, b.length));
		for (int i = 0; i < b.length; i++)
		{
			out[i] += b[i];
		}
		return out;
	}

	/** A change to a hit's damage, e.g. halving it or subtracting flat armour. */
	interface DamageMap
	{
		/** Returns the new damage for a hit of {@code dmg}. */
		int apply(int dmg);
	}

	/** Applies a deterministic damage change; {@code accurateOnly} leaves misses untouched. */
	HitDist map(DamageMap f, boolean accurateOnly)
	{
		int maxOut = 0;
		int n = acc.length;
		int[] outAcc = new int[n];
		int[] outMiss = new int[n];
		for (int i = 0; i < n; i++)
		{
			outAcc[i] = Math.max(0, f.apply(i));
			outMiss[i] = accurateOnly ? i : Math.max(0, f.apply(i));
			maxOut = Math.max(maxOut, Math.max(outAcc[i], outMiss[i]));
		}
		HitDist d = new HitDist(maxOut + 1);
		for (int i = 0; i < n; i++)
		{
			d.acc[outAcc[i]] += acc[i];
			d.miss[outMiss[i]] += miss[i];
		}
		return d;
	}

	/** Weighted mix of distributions; weights should sum to 1. */
	static HitDist mix(double[] weights, HitDist... dists)
	{
		int size = 1;
		for (HitDist h : dists)
		{
			size = Math.max(size, h.acc.length);
		}
		HitDist d = new HitDist(size);
		for (int k = 0; k < dists.length; k++)
		{
			for (int i = 0; i < dists[k].acc.length; i++)
			{
				d.acc[i] += weights[k] * dists[k].acc[i];
				d.miss[i] += weights[k] * dists[k].miss[i];
			}
		}
		return d;
	}

	/** Replaces a hit with {@code effect}: with chance {@code onHit} when it lands and {@code onMiss} when it doesn't. */
	HitDist withProc(double onHit, double onMiss, HitDist effect)
	{
		double procMass = 0;
		HitDist d = new HitDist(Math.max(acc.length, effect.acc.length));
		for (int i = 0; i < acc.length; i++)
		{
			procMass += acc[i] * onHit + miss[i] * onMiss;
			d.acc[i] += acc[i] * (1 - onHit);
			d.miss[i] += miss[i] * (1 - onMiss);
		}
		for (int i = 0; i < effect.acc.length; i++)
		{
			d.acc[i] += procMass * (effect.acc[i] + effect.miss[i]);
		}
		return d;
	}

	/** Adds {@code bonus} damage: with chance {@code onHit} when the hit lands and {@code onMiss} when it doesn't. */
	HitDist withBonusProc(double onHit, double onMiss, int bonus)
	{
		HitDist d = new HitDist(acc.length + bonus);
		for (int i = 0; i < acc.length; i++)
		{
			d.acc[i] += acc[i] * (1 - onHit);
			d.acc[i + bonus] += acc[i] * onHit;
			d.miss[i] += miss[i] * (1 - onMiss);
			d.miss[i + bonus] += miss[i] * onMiss;
		}
		return d;
	}

	/** The same hits given that the hit lands (no misses); unchanged if it never can. */
	HitDist accurateOnly()
	{
		double p = accuracy();
		if (p <= 0)
		{
			return this;
		}
		HitDist d = new HitDist(acc.length);
		for (int i = 0; i < acc.length; i++)
		{
			d.acc[i] = acc[i] / p;
		}
		return d;
	}

	/**
	 * Each hit becomes min(hit, r) or max(hit, r) for r uniform in [offset, offset + range] (wiki calculator's
	 * linearMin / linearMax transformers).
	 */
	HitDist linearLimit(int range, int offset, boolean takeMax, boolean accurateOnly)
	{
		int size = Math.max(acc.length, offset + range + 1);
		HitDist d = new HitDist(size);
		double each = 1.0 / (range + 1);
		for (int i = 0; i < acc.length; i++)
		{
			for (int r = offset; r <= offset + range; r++)
			{
				int out = takeMax ? Math.max(i, r) : Math.min(i, r);
				d.acc[out] += acc[i] * each;
				if (accurateOnly)
				{
					continue;
				}
				d.miss[out] += miss[i] * each;
			}
			if (accurateOnly)
			{
				d.miss[i] += miss[i];
			}
		}
		return d;
	}

	/**
	 * Damage times numerator / divisor, but a hit at or above {@code minimum} never drops below it
	 * (wiki calculator's multiplyTransformer).
	 */
	HitDist multiply(int numerator, int divisor, int minimum)
	{
		return map(dmg ->
		{
			int out = numerator * dmg / divisor;
			if (minimum != 0)
			{
				out = dmg >= minimum ? Math.max(minimum, out) : Math.max(dmg, out);
			}
			return out;
		}, false);
	}

	/** Accurate hits that rolled 0 are shown as 1. */
	HitDist raiseAccurateZero()
	{
		int size = Math.max(2, acc.length);
		HitDist d = new HitDist(size);
		d.acc = Arrays.copyOf(acc, size);
		d.miss = Arrays.copyOf(miss, size);
		d.acc[1] += d.acc[0];
		d.acc[0] = 0;
		return d;
	}

	/** Scales the whole distribution's probability (used for conditional hits). */
	HitDist scale(double p)
	{
		HitDist d = copy();
		for (int i = 0; i < d.acc.length; i++)
		{
			d.acc[i] *= p;
			d.miss[i] *= p;
		}
		d.miss[0] += 1 - p;
		return d;
	}

	/** Chance the hitsplat is an accurate hit. */
	double accuracy()
	{
		double s = 0;
		for (double v : acc)
		{
			s += v;
		}
		return s;
	}

	/** Average damage. */
	double expected()
	{
		double e = 0;
		for (int i = 0; i < acc.length; i++)
		{
			e += i * (acc[i] + miss[i]);
		}
		return e;
	}

	/** Highest damage with any chance. */
	int max()
	{
		for (int i = acc.length - 1; i >= 0; i--)
		{
			if (acc[i] > 1e-12 || miss[i] > 1e-12)
			{
				return i;
			}
		}
		return 0;
	}

	/** An independent copy. */
	private HitDist copy()
	{
		HitDist d = new HitDist(acc.length);
		d.acc = acc.clone();
		d.miss = miss.clone();
		return d;
	}
}
