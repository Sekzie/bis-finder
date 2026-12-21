package com.bisfinder.calc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Recommends how to spend one full special attack bar at the start of a kill. Every plan that fits in the bar
 * (defence-lowering specs, damage specs and mixes) is scored by its average time to kill: each defence spec can
 * hit or miss, so every outcome is followed with its probability, and the rest of the kill uses your main setup
 * against the Defence that outcome leaves.
 */
public final class SpecPlanner
{
	private static final double SECONDS_PER_TICK = 0.6;
	/** Damage specs considered for the rest of the bar (the strongest per full bar). */
	private static final int DAMAGE_OPTIONS = 4;
	private static final int MAX_SPECS = 4;
	/** Outcomes less likely than this are dropped. */
	private static final double MIN_PROBABILITY = 1e-6;
	/** A plan must save at least this many seconds to be recommended over no spec. */
	private static final double MIN_SAVING = 0.5;
	/** The fastest plans are scored again with your gear re-picked for the Defence each outcome leaves. */
	private static final int RESCORE = 3;
	/** At most this many extra gear searches, only for outcomes at least this likely. */
	private static final int MAX_REGEARS = 8;
	private static final double MIN_REGEAR_CHANCE = 0.02;

	/** What a special attack does to the monster's Defence. */
	enum Kind
	{
		DAMAGE, DWH, ELDER_MAUL, BGS, ARCLIGHT, EMBERLIGHT, ACCURSED;

		boolean lowersDefence()
		{
			return this != DAMAGE;
		}
	}

	/** One way to spend the bar: the specs in the order used, and the average kill time. */
	public static final class Plan
	{
		public final List<Optimizer.SpecOption> specs;
		public final int cost;
		/** Average time to kill (seconds), specs included. */
		public final double ttk;
		/** Chance each spec lands (deals damage), averaged over what happened before it. */
		public final double[] landChance;
		/** Weapons to switch to once defence specs land (best plan only; empty if your weapon stays best). */
		public final List<Switch> switches = new ArrayList<>();
		/** How the fight can stand once the specs are done. */
		private final List<State> ends;

		Plan(List<Optimizer.SpecOption> specs, int cost, double ttk, double[] landChance, List<State> ends)
		{
			this.specs = specs;
			this.cost = cost;
			this.ttk = ttk;
			this.landChance = landChance;
			this.ends = ends;
		}

		/** "Elder maul ×2, then Burning claws". */
		public String describe()
		{
			List<String> parts = new ArrayList<>();
			for (int i = 0; i < specs.size(); )
			{
				int j = i;
				while (j < specs.size() && specs.get(j) == specs.get(i))
				{
					j++;
				}
				String name = specs.get(i).weapon.displayName;
				parts.add(j - i > 1 ? name + " \u00d7" + (j - i) : name);
				i = j;
			}
			return String.join(", then ", parts);
		}
	}

	/** "If Elder maul lands (91%): switch to Abyssal bludgeon (8.16 DPS)". */
	public static final class Switch
	{
		/** Which specs landed, e.g. "Elder maul" or "Elder maul ×2". */
		public final String landed;
		/** Total of the specs counted in {@link #landed}. */
		public final int count;
		/** Chance the specs land this way. */
		public final double chance;
		public final Gear weapon;
		public final double dps;

		Switch(String landed, int count, double chance, Gear weapon, double dps)
		{
			this.landed = landed;
			this.count = count;
			this.chance = chance;
			this.weapon = weapon;
			this.dps = dps;
		}
	}

	/** The result for one combat style. */
	public static final class Recommendation
	{
		/** The fastest plan, or null when no spec speeds the kill up. */
		public final Plan best;
		/** Runner-up plans (fastest first, at most two), each using weapons not listed above it. */
		public final List<Plan> others;
		/** Average time to kill with no special attacks. */
		public final double noSpecTtk;
		/** Defence specs in none of the plans shown, with their chance to land on the first try. */
		public final Map<Optimizer.SpecOption, Double> skipped;

		Recommendation(Plan best, List<Plan> others, double noSpecTtk, Map<Optimizer.SpecOption, Double> skipped)
		{
			this.best = best;
			this.others = others;
			this.noSpecTtk = noSpecTtk;
			this.skipped = skipped;
		}
	}

	private final Loadout main;
	private final PlayerSetup p;
	private final Target t;
	private final Map<String, DpsCalc.Eval> specEvals = new HashMap<>();
	/** Seconds per attack and expected attacks-to-kill by HP for the main setup, per Defence state. */
	private final Map<String, double[]> mainKill = new HashMap<>();
	private final Map<String, Double> mainSpeed = new HashMap<>();
	private final Map<String, Double> mainDps = new HashMap<>();
	private final Map<Optimizer.SpecOption, Integer> index = new HashMap<>();
	/** Re-picks your gear for a lowered Defence (null: keep the main setup). */
	private final Function<Target.Reductions, Loadout> regear;
	private final Map<String, Loadout> regeared = new HashMap<>();
	private final String startKey;
	/** Set while re-scoring the top plans with re-picked gear. */
	private boolean adapt;

	private SpecPlanner(Loadout main, PlayerSetup p, Target t, Function<Target.Reductions, Loadout> regear)
	{
		this.main = main;
		this.p = p;
		this.t = t;
		this.regear = regear;
		this.startKey = t.reductions().key();
	}

	/**
	 * The best use of the special attack bar against this target with the given main setup.
	 * @param options the spec weapons you own for this style (with the main armour)
	 * @param energy  special energy (%) left after the reductions already entered in the panel
	 * @param regear  the setup you'd use once specs have lowered the Defence (null: keep the main setup)
	 * @return null if no spec weapon fits in the energy left
	 */
	public static Recommendation recommend(Loadout main, PlayerSetup p, Target t, List<Optimizer.SpecOption> options, int energy,
		Function<Target.Reductions, Loadout> regear)
	{
		if (options == null || options.isEmpty() || energy <= 0 || t.hp <= 0)
		{
			return null;
		}
		return new SpecPlanner(main, p, t, regear).run(options, energy);
	}

	static Kind kind(Gear weapon, Target t)
	{
		String n = weapon.name();
		if (n.startsWith("Dragon warhammer"))
		{
			return Kind.DWH;
		}
		if (n.startsWith("Elder maul"))
		{
			return Kind.ELDER_MAUL;
		}
		if (n.startsWith("Bandos godsword"))
		{
			return Kind.BGS;
		}
		if (n.equals("Arclight"))
		{
			return Kind.ARCLIGHT;
		}
		if (n.equals("Emberlight"))
		{
			return Kind.EMBERLIGHT;
		}
		if (n.startsWith("Accursed sceptre") && !t.reductions().accursed)
		{
			return Kind.ACCURSED;
		}
		return Kind.DAMAGE;
	}

	/** Elder maul (35%) before DWH (30%) before the Accursed sceptre (15%), then the flat drains. */
	private static int order(Kind k)
	{
		switch (k)
		{
			case ELDER_MAUL:
				return 0;
			case DWH:
				return 1;
			case ACCURSED:
				return 2;
			default:
				return 3;
		}
	}

	private Recommendation run(List<Optimizer.SpecOption> options, int energy)
	{
		List<Optimizer.SpecOption> reducers = new ArrayList<>();
		List<Optimizer.SpecOption> damage = new ArrayList<>();
		for (Optimizer.SpecOption o : options)
		{
			if (o.cost > energy)
			{
				continue;
			}
			index.put(o, index.size());
			(kind(o.weapon, t).lowersDefence() ? reducers : damage).add(o);
		}
		if (index.isEmpty())
		{
			return null;
		}
		// percentage drains first (biggest first), flat drains after, so each spec lowers Defence the most
		reducers.sort(Comparator.comparingInt(o -> order(kind(o.weapon, t))));
		damage.sort(Comparator.comparingDouble((Optimizer.SpecOption o) -> -o.perFullBar()));
		if (damage.size() > DAMAGE_OPTIONS)
		{
			damage = damage.subList(0, DAMAGE_OPTIONS);
		}

		Target.Reductions start = t.reductions();
		double noSpec = remainingTime(start, t.hp, 1);

		List<List<Optimizer.SpecOption>> sequences = new ArrayList<>();
		for (List<Optimizer.SpecOption> lower : multisets(reducers, energy))
		{
			int left = energy - cost(lower);
			for (List<Optimizer.SpecOption> hit : multisets(damage, left))
			{
				if (lower.size() + hit.size() == 0 || lower.size() + hit.size() > MAX_SPECS)
				{
					continue;
				}
				List<Optimizer.SpecOption> seq = new ArrayList<>(lower);
				seq.addAll(hit);
				sequences.add(seq);
			}
		}

		List<Plan> plans = new ArrayList<>();
		for (List<Optimizer.SpecOption> seq : sequences)
		{
			plans.add(evaluate(seq, start));
		}
		plans.sort(Comparator.comparingDouble(pl -> pl.ttk));
		if (regear != null)
		{
			// once a defence spec lands you'd swap to whatever is best at the lower Defence: score the top plans that way
			adapt = true;
			for (int i = 0; i < Math.min(RESCORE, plans.size()); i++)
			{
				plans.set(i, evaluate(plans.get(i).specs, start));
			}
			plans.sort(Comparator.comparingDouble(pl -> pl.ttk));
		}

		Plan best = !plans.isEmpty() && plans.get(0).ttk < noSpec - MIN_SAVING ? plans.get(0) : null;
		// runner-ups use other weapons than the best plan and each other, so no weapon is listed twice
		Set<Optimizer.SpecOption> shown = new HashSet<>();
		if (best != null)
		{
			shown.addAll(best.specs);
		}
		List<Plan> others = new ArrayList<>();
		for (Plan pl : plans)
		{
			if (others.size() == 2 || pl.ttk >= noSpec - MIN_SAVING)
			{
				break;
			}
			if (Collections.disjoint(pl.specs, shown))
			{
				others.add(pl);
				shown.addAll(pl.specs);
			}
		}
		if (best != null)
		{
			addSwitches(best, start);
		}
		Map<Optimizer.SpecOption, Double> skipped = new LinkedHashMap<>();
		for (Optimizer.SpecOption o : reducers)
		{
			if (!shown.contains(o))
			{
				skipped.put(o, landChance(specEval(o, start)));
			}
		}
		return new Recommendation(best, others, noSpec, skipped);
	}

	/** Every multiset of options (in list order, repeats allowed) costing at most {@code energy}, the empty one included. */
	private static List<List<Optimizer.SpecOption>> multisets(List<Optimizer.SpecOption> options, int energy)
	{
		List<List<Optimizer.SpecOption>> out = new ArrayList<>();
		build(options, 0, energy, new ArrayList<>(), out);
		return out;
	}

	private static void build(List<Optimizer.SpecOption> options, int from, int energy, List<Optimizer.SpecOption> cur,
		List<List<Optimizer.SpecOption>> out)
	{
		out.add(new ArrayList<>(cur));
		if (cur.size() == MAX_SPECS)
		{
			return;
		}
		for (int i = from; i < options.size(); i++)
		{
			Optimizer.SpecOption o = options.get(i);
			if (o.cost <= energy)
			{
				cur.add(o);
				build(options, i, energy - o.cost, cur, out);
				cur.remove(cur.size() - 1);
			}
		}
	}

	private static int cost(List<Optimizer.SpecOption> specs)
	{
		int c = 0;
		for (Optimizer.SpecOption o : specs)
		{
			c += o.cost;
		}
		return c;
	}

	/** One possible course of the fight so far. */
	private static final class State
	{
		final Target.Reductions r;
		final double hpLeft;
		final double seconds;
		final double prob;

		State(Target.Reductions r, double hpLeft, double seconds, double prob)
		{
			this.r = r;
			this.hpLeft = hpLeft;
			this.seconds = seconds;
			this.prob = prob;
		}
	}

	private Plan evaluate(List<Optimizer.SpecOption> seq, Target.Reductions start)
	{
		List<State> states = Collections.singletonList(new State(start, t.hp, 0, 1));
		double[] land = new double[seq.size()];
		boolean tekton = t.name.startsWith("Tekton");
		for (int i = 0; i < seq.size(); i++)
		{
			Optimizer.SpecOption o = seq.get(i);
			Kind kind = kind(o.weapon, t);
			List<State> next = new ArrayList<>();
			for (State s : states)
			{
				if (s.hpLeft <= 0)
				{
					next.add(s); // already dead: the rest of the bar isn't used
					continue;
				}
				DpsCalc.Eval e = specEval(o, s.r);
				double hit = landChance(e);
				double seconds = s.seconds + e.speed * SECONDS_PER_TICK;
				double dmg = e.expected + burn(o, e);
				land[i] += s.prob * hit;
				if (!kind.lowersDefence() || hit <= 0)
				{
					next.add(new State(s.r, s.hpLeft - dmg, seconds, s.prob));
					continue;
				}
				// miss (or a 0): no drain, except on Tekton
				Target.Reductions miss = s.r;
				if (tekton && (kind == Kind.DWH || kind == Kind.ELDER_MAUL))
				{
					miss = s.r.copy();
					miss.tektonMisses++;
				}
				else if (tekton && kind == Kind.BGS)
				{
					miss = s.r.copy();
					miss.bgsDamage += 10;
				}
				add(next, new State(miss, s.hpLeft, seconds, s.prob * (1 - hit)));
				if (kind == Kind.BGS)
				{
					// the drain equals the damage dealt: follow a few damage ranges
					for (double[] bucket : bgsBuckets(e))
					{
						Target.Reductions r = s.r.copy();
						r.bgsDamage += (int) Math.round(bucket[1]);
						add(next, new State(r, s.hpLeft - bucket[1], seconds, s.prob * bucket[0]));
					}
				}
				else
				{
					Target.Reductions r = s.r.copy();
					switch (kind)
					{
						case DWH:
							r.dwh++;
							break;
						case ELDER_MAUL:
							r.elderMaul++;
							break;
						case ARCLIGHT:
							r.arclight++;
							break;
						case EMBERLIGHT:
							r.emberlight++;
							break;
						default:
							r.accursed = true;
							break;
					}
					add(next, new State(r, s.hpLeft - dmg / hit, seconds, s.prob * hit));
				}
			}
			states = next;
		}
		double ttk = 0;
		for (State s : states)
		{
			ttk += s.prob * (s.seconds + (s.hpLeft <= 0 ? 0 : remainingTime(s.r, s.hpLeft, s.prob)));
		}
		return new Plan(seq, cost(seq), ttk, land, states);
	}

	private static void add(List<State> states, State s)
	{
		if (s.prob >= MIN_PROBABILITY)
		{
			states.add(s);
		}
	}

	/** Chance a spec deals damage (what DWH and Elder maul need to lower Defence). */
	private static double landChance(DpsCalc.Eval e)
	{
		return e.damagePmf != null && e.damagePmf.length > 0 ? 1 - e.damagePmf[0] : e.accuracy;
	}

	/**
	 * Burning claws' burn: each of the three hitsplats can burn (15%, 30% or 45% depending on which accuracy roll
	 * landed) for 10 damage over 24 seconds (OSRS Wiki). Not part of the wiki calculator's spec damage.
	 */
	private static double burn(Optimizer.SpecOption o, DpsCalc.Eval e)
	{
		if (!o.weapon.name().equals("Burning claws"))
		{
			return 0;
		}
		double acc = e.accuracy;
		double total = 0;
		double[] chance = {0.15, 0.30, 0.45};
		for (int roll = 0; roll < 3; roll++)
		{
			total += Math.pow(1 - acc, roll) * acc * 3 * chance[roll] * 10;
		}
		return total;
	}

	/** BGS hits split into up to four equally likely damage ranges: {probability, average damage}. */
	private static List<double[]> bgsBuckets(DpsCalc.Eval e)
	{
		List<double[]> out = new ArrayList<>();
		double[] pmf = e.damagePmf;
		if (pmf == null || pmf.length < 2)
		{
			out.add(new double[]{e.accuracy, e.accuracy > 0 ? e.expected / e.accuracy : 0});
			return out;
		}
		double hit = 1 - pmf[0];
		double target = hit / 4;
		double mass = 0;
		double sum = 0;
		for (int d = 1; d < pmf.length; d++)
		{
			mass += pmf[d];
			sum += pmf[d] * d;
			if (mass >= target - 1e-12 || d == pmf.length - 1)
			{
				if (mass > 0)
				{
					out.add(new double[]{mass, sum / mass});
				}
				mass = 0;
				sum = 0;
			}
		}
		return out;
	}

	private DpsCalc.Eval specEval(Optimizer.SpecOption o, Target.Reductions r)
	{
		String key = index.get(o) + "|" + r.key();
		DpsCalc.Eval e = specEvals.get(key);
		if (e == null)
		{
			e = DpsCalc.evaluate(o.loadout, p, t.withReductions(r), true, true);
			specEvals.put(key, e);
		}
		return e;
	}

	/** The setup used once the specs leave these reductions: re-picked while re-scoring, else the main one. */
	private Loadout setupFor(Target.Reductions r, double chance)
	{
		String key = r.key();
		if (!adapt || regear == null || key.equals(startKey))
		{
			return main;
		}
		Loadout l = regeared.get(key);
		if (l == null && regeared.size() < MAX_REGEARS && chance >= MIN_REGEAR_CHANCE)
		{
			l = regear.apply(r);
			if (l == null)
			{
				l = main;
			}
			regeared.put(key, l);
		}
		return l == null ? main : l;
	}

	/** Average seconds to deal {@code hp} damage against the Defence these reductions leave, with the setup used then. */
	private double remainingTime(Target.Reductions r, double hp, double chance)
	{
		Loadout setup = setupFor(r, chance);
		String key = r.key() + (setup == main ? "|main" : "|regear");
		if (!mainSpeed.containsKey(key))
		{
			DpsCalc.Eval e = DpsCalc.evaluate(setup, p, t.withReductions(r), false, true);
			mainSpeed.put(key, e.speed * SECONDS_PER_TICK);
			mainDps.put(key, e.dps);
			mainKill.put(key, DpsCalc.hitsToKill(e, t.hp));
		}
		double dps = mainDps.get(key);
		if (dps <= 0)
		{
			return 1e9; // this setup can't damage it
		}
		double[] htk = mainKill.get(key);
		if (htk == null)
		{
			return hp / dps;
		}
		double h = Math.min(t.hp, hp);
		int lo = (int) Math.floor(h);
		int hi = Math.min(t.hp, lo + 1);
		double attacks = htk[lo] + (htk[hi] - htk[lo]) * (h - lo);
		return attacks * mainSpeed.get(key);
	}

	/** Lists the outcomes of the best plan where a different weapon becomes best, most likely first (at most three). */
	private void addSwitches(Plan plan, Target.Reductions start)
	{
		if (!adapt || main.weapon() == null)
		{
			return;
		}
		Map<String, Switch> byOutcome = new LinkedHashMap<>();
		for (State s : plan.ends)
		{
			Loadout setup = regeared.get(s.r.key());
			if (setup == null || setup == main || setup.weapon() == null
				|| setup.weapon().name().equals(main.weapon().name()))
			{
				continue;
			}
			List<String> parts = new ArrayList<>();
			int count = landed(parts, "Elder maul", s.r.elderMaul - start.elderMaul)
				+ landed(parts, "Dragon warhammer", s.r.dwh - start.dwh)
				+ landed(parts, "Arclight", s.r.arclight - start.arclight)
				+ landed(parts, "Emberlight", s.r.emberlight - start.emberlight)
				+ landed(parts, "Accursed sceptre", s.r.accursed && !start.accursed ? 1 : 0);
			int bgs = s.r.bgsDamage - start.bgsDamage;
			if (bgs > 0)
			{
				parts.add("BGS (-" + bgs + " Defence)");
				count++;
			}
			if (parts.isEmpty())
			{
				continue;
			}
			String landed = String.join(" + ", parts);
			Switch prev = byOutcome.get(landed + setup.weapon().name());
			double chance = s.prob + (prev == null ? 0 : prev.chance);
			double dps = mainDps.getOrDefault(s.r.key() + "|regear", 0.0);
			byOutcome.put(landed + setup.weapon().name(), new Switch(landed, count, chance, setup.weapon(), dps));
		}
		List<Switch> list = new ArrayList<>(byOutcome.values());
		list.sort(Comparator.comparingDouble((Switch w) -> -w.chance));
		plan.switches.addAll(list.subList(0, Math.min(3, list.size())));
	}

	private static int landed(List<String> parts, String name, int n)
	{
		if (n > 0)
		{
			parts.add(n > 1 ? name + " \u00d7" + n : name);
		}
		return n;
	}
}
