package com.bisfinder.calc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Recommends how to spend one full special attack bar at the start of a kill. Every plan that fits in the bar and in
 * the player's Max specs (defence-lowering specs, damage specs and mixes) is scored by its average time to kill: each
 * defence spec can hit or miss, so every outcome is followed with its probability, and the rest of the kill uses the
 * main setup against the Defence that outcome leaves. Spec weapons are used with the main setup's armour.
 */
public final class SpecPlanner
{
	private static final double SECONDS_PER_TICK = 0.6;
	/** Damage specs considered for the rest of the bar (the strongest per full bar). */
	private static final int DAMAGE_OPTIONS = 4;
	/** The most specs a plan can use (four 25% specs fill the bar). */
	public static final int MAX_SPECS = 4;
	/** Outcomes less likely than this are dropped. */
	private static final double MIN_PROBABILITY = 1e-6;
	/** A plan must save at least this many seconds to be recommended over no spec. */
	private static final double MIN_SAVING = 0.5;
	/** Likely outcomes are collected from this many of the fastest plans. */
	private static final int OUTCOME_PLANS = 3;
	/** At most this many outcomes, each at least this likely. */
	private static final int MAX_OUTCOMES = 3;
	private static final double MIN_OUTCOME_CHANCE = 0.05;
	/** Plans this close (seconds) are as good as each other. */
	public static final double NEAR_TIE = 0.5;
	/** On a near tie, the plan without this weapon comes first: the lead is too small to go out and get one. */
	private static final String TIE_LOSER = "Crimson kisten";

	/** What a special attack does to the monster's Defence. */
	enum Kind
	{
		DAMAGE, DWH, ELDER_MAUL, BGS, ARCLIGHT, EMBERLIGHT, ACCURSED;

		/** True for every spec except plain damage specs. */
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
		/** Chance each spec lands (deals damage), averaged over the fights still going when it's used. */
		public final double[] landChance;
		/** DPS of the main setup once every defence spec in the plan has landed (0 if the plan has none). */
		public double afterDps;
		/** What the main setup deals after each way the defence specs can land (best plan only, most likely first). */
		public final List<Outcome> outcomes = new ArrayList<>();
		/** The time each spec saves, in order (best plan only). */
		public final List<Step> steps = new ArrayList<>();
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

	/** One spec of the plan and the kill time it saves on average, its chance to miss included. */
	public static final class Step
	{
		public final Optimizer.SpecOption spec;
		/** Seconds saved, compared with stopping after the specs before it. */
		public final double saves;
		/** True when this counts on the plan's earlier defence specs having landed. */
		public final boolean afterLanding;

		Step(Optimizer.SpecOption spec, double saves, boolean afterLanding)
		{
			this.spec = spec;
			this.saves = saves;
			this.afterLanding = afterLanding;
		}
	}

	/** A defence spec in none of the plans shown. */
	public static final class Skipped
	{
		public final Optimizer.SpecOption spec;
		/** Chance to land on the first try. */
		public final double lands;
		/** Seconds saved by using it as often as helps, on its own (negative when it only costs time). */
		public final double saves;

		Skipped(Optimizer.SpecOption spec, double lands, double saves)
		{
			this.spec = spec;
			this.lands = lands;
			this.saves = saves;
		}
	}

	/** The main setup's DPS after some of the plan's defence specs landed: "If Elder maul lands (87%): 8.16 DPS". */
	public static final class Outcome
	{
		/** Which specs landed, e.g. "Elder maul", "Elder maul \u00d72" or "BGS". */
		public final String landed;
		/** True when more than one spec landed, for "land" vs "lands". */
		public final boolean several;
		/** True when a BGS is involved: its drain depends on the damage, so the DPS is a range. */
		public final boolean bgs;
		public final double chance;
		public final double minDps;
		public final double maxDps;
		public final double avgDps;

		Outcome(String landed, boolean several, boolean bgs, double chance, double minDps, double maxDps, double avgDps)
		{
			this.landed = landed;
			this.several = several;
			this.bgs = bgs;
			this.chance = chance;
			this.minDps = minDps;
			this.maxDps = maxDps;
			this.avgDps = avgDps;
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
		/** Defence specs in none of the plans shown. */
		public final List<Skipped> skipped;
		/** The Defence the fastest plans most likely leave (most likely first), for picking gear around them. */
		final List<Target.Reductions> outcomes;

		Recommendation(Plan best, List<Plan> others, double noSpecTtk, List<Skipped> skipped,
			List<Target.Reductions> outcomes)
		{
			this.best = best;
			this.others = others;
			this.noSpecTtk = noSpecTtk;
			this.skipped = skipped;
			this.outcomes = outcomes;
		}

		/** Seconds this plan saves on an average kill. */
		public double saves(Plan plan)
		{
			return noSpecTtk - plan.ttk;
		}

		/** Average kill time with the best plan, or with no spec if none helps. */
		public double ttk()
		{
			return best != null ? best.ttk : noSpecTtk;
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
	/** A small number per spec option, for the {@link #specEvals} cache keys. */
	private final Map<Optimizer.SpecOption, Integer> index = new HashMap<>();
	/** The most specs a plan may use (the player's limit, at most {@link #MAX_SPECS}). */
	private final int maxSpecs;

	/** A planner for one main setup and target; use {@link #recommend}. */
	private SpecPlanner(Loadout main, PlayerSetup p, Target t, int maxSpecs)
	{
		this.main = main;
		this.p = p;
		this.t = t;
		this.maxSpecs = Math.min(MAX_SPECS, maxSpecs);
	}

	/**
	 * The best use of the special attack bar against this target with the given main setup.
	 * @param options the spec weapons you own for this style (with the main armour)
	 * @param energy   special energy (%) left after the reductions already entered in the panel
	 * @param maxSpecs the most specs to use this kill (after the ones entered in the panel)
	 * @return null if no spec weapon fits in the energy left, or no specs are allowed
	 */
	public static Recommendation recommend(Loadout main, PlayerSetup p, Target t, List<Optimizer.SpecOption> options, int energy,
		int maxSpecs)
	{
		if (options == null || options.isEmpty() || energy <= 0 || maxSpecs <= 0 || t.hp <= 0)
		{
			return null;
		}
		return new SpecPlanner(main, p, t, maxSpecs).run(options, energy);
	}

	/** What this weapon's spec does to Defence (an Accursed sceptre counts once, if not already entered). */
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

	/**
	 * Builds every plan (defence specs first, then up to {@link #DAMAGE_OPTIONS} damage specs to fill the bar), scores
	 * them, and picks the best plan, two runner-ups using other weapons, and the defence specs not worth using.
	 */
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
		double noSpec = remainingTime(start, t.hp);

		List<List<Optimizer.SpecOption>> sequences = new ArrayList<>();
		for (List<Optimizer.SpecOption> lower : multisets(reducers, energy))
		{
			int left = energy - cost(lower);
			for (List<Optimizer.SpecOption> hit : multisets(damage, left))
			{
				if (lower.size() + hit.size() == 0 || lower.size() + hit.size() > maxSpecs)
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
		settleTie(plans);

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
			addOutcomes(best, start);
			addSteps(best, start);
		}
		List<Skipped> skipped = new ArrayList<>();
		for (Optimizer.SpecOption o : reducers)
		{
			if (!shown.contains(o))
			{
				double alone = plans.stream().filter(pl -> pl.specs.stream().allMatch(s -> s == o)).mapToDouble(pl -> pl.ttk)
					.min().orElse(noSpec);
				skipped.add(new Skipped(o, landChance(specEval(o, start)), noSpec - alone));
			}
		}
		return new Recommendation(best, others, noSpec, skipped, outcomes(plans, start));
	}

	/** Moves the fastest plan without a {@link #TIE_LOSER} to the front when it's a near tie with one that needs it. */
	private static void settleTie(List<Plan> plans)
	{
		if (plans.isEmpty() || !uses(plans.get(0), TIE_LOSER))
		{
			return;
		}
		for (int i = 1; i < plans.size() && plans.get(i).ttk <= plans.get(0).ttk + NEAR_TIE; i++)
		{
			if (!uses(plans.get(i), TIE_LOSER))
			{
				plans.add(0, plans.remove(i));
				return;
			}
		}
	}

	/** Whether the plan specs with this weapon. */
	private static boolean uses(Plan plan, String weapon)
	{
		return plan.specs.stream().anyMatch(o -> o.weapon.name().equals(weapon));
	}

	/**
	 * Works out what each spec of the plan adds: the average kill time if you stop before it, less the time if you stop
	 * after it. Later specs start from the fights where every defence spec before them landed.
	 */
	private void addSteps(Plan plan, Target.Reductions start)
	{
		List<State> states = Collections.singletonList(new State(start, t.hp, 0, 1, false));
		boolean afterLanding = false;
		for (Optimizer.SpecOption o : plan.specs)
		{
			List<State> next = advance(states, o, new double[1]);
			plan.steps.add(new Step(o, averageTime(states) - averageTime(next), afterLanding));
			if (kind(o.weapon, t).lowersDefence())
			{
				next.removeIf(s -> s.missed);
				afterLanding = true;
			}
			if (next.isEmpty())
			{
				return;
			}
			states = next;
		}
	}

	/** Average time to the kill over these states (weighted by their chance), finishing with the main setup. */
	private double averageTime(List<State> states)
	{
		double total = 0;
		double chance = 0;
		for (State s : states)
		{
			total += s.prob * (s.seconds + (s.hpLeft <= 0 ? 0 : remainingTime(s.r, s.hpLeft)));
			chance += s.prob;
		}
		return total / chance;
	}

	/** The Defence states the fastest plans most likely end in, other than the starting one. */
	private static List<Target.Reductions> outcomes(List<Plan> plans, Target.Reductions start)
	{
		Map<String, Target.Reductions> byKey = new HashMap<>();
		Map<String, Double> chance = new HashMap<>();
		int counted = Math.min(OUTCOME_PLANS, plans.size());
		for (int i = 0; i < counted; i++)
		{
			for (State s : plans.get(i).ends)
			{
				String key = s.r.key();
				if (!key.equals(start.key()))
				{
					byKey.putIfAbsent(key, s.r);
					chance.merge(key, s.prob / counted, Double::sum);
				}
			}
		}
		List<String> keys = new ArrayList<>(byKey.keySet());
		keys.removeIf(k -> chance.get(k) < MIN_OUTCOME_CHANCE);
		keys.sort(Comparator.comparingDouble(k -> -chance.get(k)));
		List<Target.Reductions> out = new ArrayList<>();
		for (String k : keys.subList(0, Math.min(MAX_OUTCOMES, keys.size())))
		{
			out.add(byKey.get(k));
		}
		return out;
	}

	/**
	 * Every multiset of options (in list order, repeats allowed) costing at most {@code energy} and using at most
	 * {@link #maxSpecs} specs, the empty one included.
	 */
	private List<List<Optimizer.SpecOption>> multisets(List<Optimizer.SpecOption> options, int energy)
	{
		List<List<Optimizer.SpecOption>> out = new ArrayList<>();
		build(options, 0, energy, new ArrayList<>(), out);
		return out;
	}

	/** Depth-first step of {@link #multisets}: adds {@code cur}, then every way to extend it from {@code from} on. */
	private void build(List<Optimizer.SpecOption> options, int from, int energy, List<Optimizer.SpecOption> cur,
		List<List<Optimizer.SpecOption>> out)
	{
		out.add(new ArrayList<>(cur));
		if (cur.size() >= maxSpecs)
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

	/** Total special energy (%) of these specs. */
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
		/** True when the last defence spec missed. */
		final boolean missed;

		State(Target.Reductions r, double hpLeft, double seconds, double prob, boolean missed)
		{
			this.missed = missed;
			this.r = r;
			this.hpLeft = hpLeft;
			this.seconds = seconds;
			this.prob = prob;
		}
	}

	/**
	 * Plays the specs in order, splitting the fight into hit / miss outcomes for defence specs (and damage ranges for
	 * BGS), then adds the main setup's average time to finish each outcome off.
	 */
	private Plan evaluate(List<Optimizer.SpecOption> seq, Target.Reductions start)
	{
		List<State> states = Collections.singletonList(new State(start, t.hp, 0, 1, false));
		double[] land = new double[seq.size()];
		for (int i = 0; i < seq.size(); i++)
		{
			double[] landed = new double[1];
			states = advance(states, seq.get(i), landed);
			land[i] = landed[0];
		}
		double ttk = 0;
		for (State s : states)
		{
			ttk += s.prob * (s.seconds + (s.hpLeft <= 0 ? 0 : remainingTime(s.r, s.hpLeft)));
		}
		return new Plan(seq, cost(seq), ttk, land, states);
	}

	/** Every way the fight can stand after one more spec. Stores its chance to land in {@code landed[0]}. */
	private List<State> advance(List<State> states, Optimizer.SpecOption o, double[] landed)
	{
		boolean tekton = t.name.startsWith("Tekton");
		Kind kind = kind(o.weapon, t);
		List<State> next = new ArrayList<>();
		double alive = 0;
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
			double dmg = e.expected + DpsCalc.specBurn(o.weapon.name(), e, t);
			alive += s.prob;
			landed[0] += s.prob * hit;
			if (!kind.lowersDefence() || hit <= 0)
			{
				next.add(new State(s.r, s.hpLeft - dmg, seconds, s.prob, kind.lowersDefence()));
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
			add(next, new State(miss, s.hpLeft, seconds, s.prob * (1 - hit), true));
			if (kind == Kind.BGS)
			{
				// the drain equals the damage dealt: follow a few damage ranges
				for (double[] bucket : bgsBuckets(e))
				{
					Target.Reductions r = s.r.copy();
					r.bgsDamage += (int) Math.round(bucket[1]);
					add(next, new State(r, s.hpLeft - bucket[1], seconds, s.prob * bucket[0], false));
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
				add(next, new State(r, s.hpLeft - dmg / hit, seconds, s.prob * hit, false));
			}
		}
		landed[0] = alive > 0 ? landed[0] / alive : 0;
		return next;
	}

	/** Adds an outcome unless it's too unlikely to matter ({@link #MIN_PROBABILITY}). */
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

	/** The spec's damage and accuracy against the Defence these reductions leave (cached). */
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

	/** The main setup's DPS against the Defence these reductions leave. */
	private double dpsAt(Target.Reductions r)
	{
		remainingTime(r, 1); // fills the caches for this Defence
		return mainDps.get(r.key());
	}

	/**
	 * Groups the plan's end states by which defence specs landed, with the main setup's DPS for each (a range for
	 * BGS, whose drain depends on the damage), and the DPS once every defence spec in the plan has landed.
	 */
	private void addOutcomes(Plan plan, Target.Reductions start)
	{
		int[] planned = new int[Kind.values().length];
		for (Optimizer.SpecOption o : plan.specs)
		{
			planned[kind(o.weapon, t).ordinal()]++;
		}
		planned[Kind.DAMAGE.ordinal()] = 0;
		planned[Kind.BGS.ordinal()] = Math.min(1, planned[Kind.BGS.ordinal()]); // outcomes only say whether a BGS hit
		if (Arrays.stream(planned).sum() == 0)
		{
			return;
		}
		Map<String, double[]> groups = new LinkedHashMap<>(); // chance, dps sum, min, max
		Map<String, int[]> landedBy = new HashMap<>();
		for (State s : plan.ends)
		{
			int[] landed = new int[Kind.values().length];
			landed[Kind.ELDER_MAUL.ordinal()] = s.r.elderMaul - start.elderMaul;
			landed[Kind.DWH.ordinal()] = s.r.dwh - start.dwh;
			landed[Kind.ARCLIGHT.ordinal()] = s.r.arclight - start.arclight;
			landed[Kind.EMBERLIGHT.ordinal()] = s.r.emberlight - start.emberlight;
			landed[Kind.ACCURSED.ordinal()] = s.r.accursed && !start.accursed ? 1 : 0;
			// a missed BGS on Tekton still drains 10, but that's not a landed spec
			landed[Kind.BGS.ordinal()] = s.r.bgsDamage - start.bgsDamage > (t.name.startsWith("Tekton") ? 10 : 0) ? 1 : 0;
			if (Arrays.stream(landed).sum() == 0)
			{
				continue;
			}
			String key = Arrays.toString(landed);
			landedBy.put(key, landed);
			double dps = dpsAt(s.r);
			double[] g = groups.computeIfAbsent(key, k -> new double[]{0, 0, Double.MAX_VALUE, 0});
			g[0] += s.prob;
			g[1] += s.prob * dps;
			g[2] = Math.min(g[2], dps);
			g[3] = Math.max(g[3], dps);
		}
		List<Outcome> list = new ArrayList<>();
		String all = Arrays.toString(planned);
		for (Map.Entry<String, double[]> e : groups.entrySet())
		{
			int[] landed = landedBy.get(e.getKey());
			double[] g = e.getValue();
			List<String> parts = new ArrayList<>();
			int count = landedPart(parts, "Elder maul", landed[Kind.ELDER_MAUL.ordinal()])
				+ landedPart(parts, "Dragon warhammer", landed[Kind.DWH.ordinal()])
				+ landedPart(parts, "Arclight", landed[Kind.ARCLIGHT.ordinal()])
				+ landedPart(parts, "Emberlight", landed[Kind.EMBERLIGHT.ordinal()])
				+ landedPart(parts, "Accursed sceptre", landed[Kind.ACCURSED.ordinal()])
				+ landedPart(parts, "BGS", landed[Kind.BGS.ordinal()]);
			boolean bgs = landed[Kind.BGS.ordinal()] > 0;
			list.add(new Outcome(String.join(" + ", parts), count > 1, bgs, g[0], g[2], g[3], g[1] / g[0]));
			if (e.getKey().equals(all))
			{
				plan.afterDps = g[1] / g[0];
			}
		}
		list.sort(Comparator.comparingDouble((Outcome o) -> -o.chance));
		plan.outcomes.addAll(list.subList(0, Math.min(3, list.size())));
	}

	/** Adds "Elder maul" or "Elder maul ×2" to {@code parts} when {@code n} of them landed; returns {@code n}. */
	private static int landedPart(List<String> parts, String name, int n)
	{
		if (n > 0)
		{
			parts.add(n > 1 ? name + " \u00d7" + n : name);
		}
		return n;
	}

	/** Average seconds for the main setup to deal {@code hp} damage against the Defence these reductions leave. */
	private double remainingTime(Target.Reductions r, double hp)
	{
		String key = r.key();
		if (!mainSpeed.containsKey(key))
		{
			Target at = t.withReductions(r);
			DpsCalc.Eval e = DpsCalc.evaluate(main, p, at, false, true);
			mainSpeed.put(key, e.speed * SECONDS_PER_TICK);
			mainDps.put(key, e.dps);
			// the same exact method as the results table's Avg. TTK, so "with no spec" always matches it
			mainKill.put(key, DpsCalc.hitsToKill(main, p, at, e));
		}
		double dps = mainDps.get(key);
		if (dps <= 0)
		{
			return 1e9; // the main setup can't damage it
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
}
