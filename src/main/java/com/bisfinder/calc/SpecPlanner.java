package com.bisfinder.calc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/**
 * Recommends how to spend special attack energy over a kill. The energy you start with goes on an opening: every mix of
 * defence-lowering and damage specs that fits in it (and in the player's Max specs) is scored by its average time to
 * kill. Each defence spec can hit or miss, so every outcome is followed with its probability, and the rest of the kill
 * uses the main setup against the Defence that outcome leaves. On longer kills energy comes back (10% every 30 seconds,
 * or 15 with a Lightbearer), so later specs are added as soon as they can be paid for, valued by how likely the monster
 * is to still be alive and the HP it has left by then. Spec weapons are used with the main setup's armour.
 */
public final class SpecPlanner
{
	private static final double SECONDS_PER_TICK = 0.6;
	/** Damage specs with this many better ones (see {@link #better}) can't be the best plan or one of its two runners-up. */
	private static final int TOO_MANY_BETTER = 3;
	/** The most specs a plan can use in one kill. */
	public static final int MAX_SPECS = 10;
	/** A Defence drain no monster has anything left after. */
	private static final int NO_DEFENCE = 1000;
	/** Ticks for 10% of special energy to come back: 30 seconds, or 15 with a Lightbearer on (OSRS Wiki). */
	private static final int REGEN_TICKS = 50;
	private static final int LIGHTBEARER_REGEN_TICKS = 25;
	/** A later spec has to save this many seconds, and be reached in this share of kills, to be worth listing. */
	private static final double MIN_LATER_SAVING = 0.3;
	private static final double MIN_LATER_CHANCE = 0.2;
	/** Specs whose damage changes with the monster's HP (ruby bolts, Vardorvis) are worked out at this many HP levels. */
	private static final int HP_LEVELS = 40;
	/** HP points followed between specs (monsters with less HP use every HP). */
	private static final int HP_POINTS = 100;
	/** Defence states less likely than this are dropped between later specs. */
	private static final double MIN_LATER_STATE = 1e-3;
	/** The middles of 20 equally likely slices of a normal distribution: how damage over many attacks spreads. */
	private static final double[] SPREAD = {-1.960, -1.440, -1.150, -0.935, -0.755, -0.598, -0.454, -0.319, -0.189, -0.063,
		0.063, 0.189, 0.319, 0.454, 0.598, 0.755, 0.935, 1.150, 1.440, 1.960};
	/** Outcomes less likely than this are dropped. */
	private static final double MIN_PROBABILITY = 1e-6;
	/** A plan must save at least this many seconds to be recommended over no spec. */
	private static final double MIN_SAVING = 0.5;
	/** Likely outcomes are collected from this many of the fastest plans with different defence specs. */
	private static final int OUTCOME_PLANS = 3;
	/** At most this many outcomes, each at least this likely. */
	private static final int MAX_OUTCOMES = 5;
	private static final double MIN_OUTCOME_CHANCE = 0.05;
	/** Plans this close (seconds) are as good as each other. */
	public static final double NEAR_TIE = 0.5;
	/** The ring that makes special energy come back twice as fast. */
	static final String LIGHTBEARER = "Lightbearer";
	/** On a near tie, the plan without this weapon comes first: the lead is too small to go out and get one. */
	private static final String TIE_LOSER = "Crimson kisten";

	/** What a special attack does to the monster's Defence. */
	enum Kind
	{
		DAMAGE, DWH, ELDER_MAUL, BGS, ARCLIGHT, EMBERLIGHT, ACCURSED, RALOS, AYAK;

		/** True for every spec except plain damage specs (the Eye of Ayak lowers the Magic defence bonus). */
		boolean lowersDefence()
		{
			return this != DAMAGE;
		}
	}

	/** One way to spend the energy: the specs in the order used, and the average kill time. */
	public static final class Plan
	{
		/** Every spec in the order used: the opening, then the ones from energy that comes back. */
		public final List<Optimizer.SpecOption> specs;
		/** The specs used at the start of the kill, from the energy you start with. */
		public final List<Optimizer.SpecOption> opening;
		/** The specs used later in the kill, as energy comes back. */
		public final List<Step> later;
		/** Energy (%) the opening uses. */
		public final int cost;
		/** Average time to kill (seconds), specs included. */
		public final double ttk;
		/** Chance each spec lands (deals damage), averaged over the fights still going when it's used. */
		public final double[] landChance;
		/** DPS of the main setup once every defence spec in the opening has landed (0 if it has none). */
		public double afterDps;
		/** What the main setup deals after each way the opening can land (best plan only, most likely first). */
		public final List<Outcome> outcomes = new ArrayList<>();
		/** The time each opening spec saves, in order (best plan only). */
		public final List<Step> steps = new ArrayList<>();
		/** True when every spec is there for its damage, so when it's used in the kill makes no difference to its length. */
		public boolean damageOnly;
		/** How the fight can stand once the opening is done, and the energy left. */
		private final List<State> ends;
		private final Energy energy;

		/** An opening on its own. */
		private Plan(List<Optimizer.SpecOption> opening, double ttk, double[] landChance, List<State> ends, Energy energy)
		{
			this.specs = opening;
			this.opening = opening;
			this.later = Collections.emptyList();
			this.cost = SpecPlanner.cost(opening);
			this.ttk = ttk;
			this.landChance = landChance;
			this.ends = ends;
			this.energy = energy;
		}

		/** An opening followed by later specs. */
		private Plan(Plan start, List<Step> later)
		{
			this.opening = start.opening;
			this.later = later;
			this.specs = new ArrayList<>(start.opening);
			this.landChance = Arrays.copyOf(start.landChance, start.opening.size() + later.size());
			double saved = 0;
			for (Step s : later)
			{
				landChance[specs.size()] = s.lands;
				specs.add(s.spec);
				saved += s.saves;
			}
			this.cost = start.cost;
			this.ttk = start.ttk - saved;
			this.ends = start.ends;
			this.energy = start.energy;
		}

		/** The opening: "Elder maul ×2, then Burning claws". When nothing can be used at the start, the later specs. */
		public String describe()
		{
			List<Optimizer.SpecOption> shown = opening.isEmpty() ? specs : opening;
			List<String> parts = new ArrayList<>();
			for (int i = 0; i < shown.size(); )
			{
				int j = i;
				while (j < shown.size() && shown.get(j) == shown.get(i))
				{
					j++;
				}
				String name = shown.get(i).weapon.displayName;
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
		/**
		 * Seconds saved, compared with stopping after the specs before it. For a later spec this is over every kill, the
		 * ones that end before it can be used included.
		 */
		public final double saves;
		/** True when this counts on the plan's earlier defence specs having landed. */
		public final boolean afterLanding;
		/** Seconds into the kill when a later spec is used (0 in the opening). */
		public final double at;
		/** Share of kills still going by then (1 in the opening). */
		public final double chance;
		/** For a later spec, its chance to land. */
		final double lands;

		Step(Optimizer.SpecOption spec, double saves, boolean afterLanding)
		{
			this(spec, saves, afterLanding, 0, 1, 0);
		}

		private Step(Optimizer.SpecOption spec, double saves, boolean afterLanding, double at, double chance, double lands)
		{
			this.spec = spec;
			this.saves = saves;
			this.afterLanding = afterLanding;
			this.at = at;
			this.chance = chance;
			this.lands = lands;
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
		/** True when a BGS or Eye of Ayak is involved: their drain depends on the damage, so the DPS is a range. */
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

		/** Seconds each spec saves when they all do the same (one damage weapon, used at the start), or 0. */
		public double savesPerSpec(Plan plan)
		{
			boolean alike = plan.damageOnly && plan.later.isEmpty() && plan.opening.stream().allMatch(o -> o == plan.opening.get(0));
			return alike && !plan.opening.isEmpty() ? saves(plan) / plan.opening.size() : 0;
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
	/** The main setup's numbers per Defence state. */
	private final Map<String, MainSetup> mainAt = new HashMap<>();
	/** The ways each spec can go per Defence state, and what it saves from every HP point. */
	private final Map<String, List<Branch>> branches = new HashMap<>();
	private final Map<String, double[]> savings = new HashMap<>();
	/** A small number per spec option, for the {@link #specEvals} cache keys. */
	private final Map<Optimizer.SpecOption, Integer> index = new HashMap<>();
	/** The spec options whose damage depends on the monster's HP. */
	private final Set<Optimizer.SpecOption> hpDependent = new HashSet<>();
	/** The most specs a plan may use (the player's limit, at most {@link #MAX_SPECS}). */
	private final int maxSpecs;
	/** Ticks for 10% of energy to come back with the main setup's ring. */
	private final int regenTicks;
	/** HP points followed between specs, and the HP between them. */
	private final int points;
	private final double pointHp;

	/** A planner for one main setup and target; use {@link #recommend}. */
	private SpecPlanner(Loadout main, PlayerSetup p, Target t, int maxSpecs)
	{
		this.main = main;
		this.p = p;
		this.t = t;
		this.maxSpecs = Math.min(MAX_SPECS, maxSpecs);
		this.regenTicks = main.names().contains(LIGHTBEARER) ? LIGHTBEARER_REGEN_TICKS : REGEN_TICKS;
		this.points = Math.min(HP_POINTS, t.hp);
		this.pointHp = t.hp / (double) points;
	}

	/**
	 * The best use of special energy against this target with the given main setup.
	 * @param options the spec weapons you own for this style (with the main armour)
	 * @param energy   special energy (%) at the start, after the reductions already entered in the panel
	 * @param maxSpecs the most specs to use this kill (after the ones entered in the panel)
	 * @return null if you own no spec weapon for this style, or no specs are allowed
	 */
	public static Recommendation recommend(Loadout main, PlayerSetup p, Target t, List<Optimizer.SpecOption> options, int energy,
		int maxSpecs)
	{
		if (options == null || options.isEmpty() || maxSpecs <= 0 || t.hp <= 0)
		{
			return null;
		}
		return new SpecPlanner(main, p, t, maxSpecs).run(options, Math.max(0, Math.min(100, energy)));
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
		if (n.equals("Arclight") || n.equals("Darklight"))
		{
			return Kind.ARCLIGHT;
		}
		if (n.equals("Emberlight"))
		{
			return Kind.EMBERLIGHT;
		}
		if (n.equals("Tonalztics of Ralos"))
		{
			return Kind.RALOS;
		}
		if (n.equals("Eye of Ayak") && t.magicDefenceDrains())
		{
			return Kind.AYAK;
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
	 * Builds every opening (defence specs first, then damage specs to fill the energy), adds later specs to each, and picks
	 * the best plan, two runner-ups using other weapons, and the defence specs not worth using.
	 */
	private Recommendation run(List<Optimizer.SpecOption> options, int energy)
	{
		List<Optimizer.SpecOption> reducers = new ArrayList<>();
		List<Optimizer.SpecOption> damage = new ArrayList<>();
		for (Optimizer.SpecOption o : options)
		{
			index.put(o, index.size());
			if (DpsCalc.hpDependent(o.loadout, t))
			{
				hpDependent.add(o);
			}
			(kind(o.weapon, t).lowersDefence() ? reducers : damage).add(o);
		}
		// percentage drains first (biggest first), flat drains after, so each spec lowers Defence the most
		reducers.sort(Comparator.comparingInt(o -> order(kind(o.weapon, t))));
		// of weapons with the same effect (Arclight and Darklight), only the one that lands most often is worth using
		Target.Reductions start = t.reductions();
		reducers.removeIf(o -> reducers.stream().anyMatch(other -> other != o && kind(other.weapon, t) == kind(o.weapon, t)
			&& landChance(specEval(other, start, t.hp)) > landChance(specEval(o, start, t.hp))));
		damage.sort(Comparator.comparingDouble((Optimizer.SpecOption o) -> -o.perFullBar()));
		// the specs nothing beats are tried in every mix; the next best ones only on their own, as they can just be runners-up
		List<Optimizer.SpecOption> unbeaten = new ArrayList<>();
		List<Optimizer.SpecOption> runnersUp = new ArrayList<>();
		List<double[]> worth = worth(damage, start, reducers);
		for (int i = 0; i < damage.size(); i++)
		{
			int better = better(i, damage, worth);
			if (better < TOO_MANY_BETTER)
			{
				(better == 0 ? unbeaten : runnersUp).add(damage.get(i));
			}
		}

		double noSpec = main(start).time(t.hp);

		List<List<Optimizer.SpecOption>> sequences = new ArrayList<>();
		for (List<Optimizer.SpecOption> lower : multisets(reducers, energy))
		{
			int left = energy - cost(lower);
			List<List<Optimizer.SpecOption>> hits = multisets(unbeaten, left);
			for (Optimizer.SpecOption o : runnersUp)
			{
				multisets(Collections.singletonList(o), left).stream().filter(hit -> !hit.isEmpty()).forEach(hits::add);
			}
			for (List<Optimizer.SpecOption> hit : hits)
			{
				if (lower.size() + hit.size() > maxSpecs)
				{
					continue;
				}
				List<Optimizer.SpecOption> seq = new ArrayList<>(lower);
				seq.addAll(hit);
				sequences.add(seq);
			}
		}

		List<Optimizer.SpecOption> all = new ArrayList<>(reducers);
		all.addAll(unbeaten);
		List<Plan> plans = new ArrayList<>();
		for (List<Optimizer.SpecOption> seq : sequences)
		{
			addPlans(plans, evaluate(seq, start, energy), all, runnersUp);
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
		for (Plan pl : others)
		{
			pl.damageOnly = damageOnly(pl);
		}
		if (best != null)
		{
			best.damageOnly = damageOnly(best);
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
				skipped.add(new Skipped(o, landChance(specEval(o, start, t.hp)), noSpec - alone));
			}
		}
		return new Recommendation(best, others, noSpec, skipped, outcomes(plans, start));
	}

	/**
	 * What one use of each damage spec is worth: its damage and how little time it takes, against the Defence at the start and,
	 * if you have defence specs, once it's gone.
	 */
	private List<double[]> worth(List<Optimizer.SpecOption> damage, Target.Reductions start, List<Optimizer.SpecOption> reducers)
	{
		List<Target.Reductions> states = new ArrayList<>(Collections.singletonList(start));
		if (!reducers.isEmpty())
		{
			Target.Reductions gone = start.copy();
			gone.bgsDamage += NO_DEFENCE;
			states.add(gone);
		}
		List<double[]> out = new ArrayList<>();
		for (Optimizer.SpecOption o : damage)
		{
			out.add(states.stream().flatMapToDouble(r -> DoubleStream.of(
				branches(o, r, t.hp).stream().mapToDouble(b -> b.prob * b.damage).sum(), -ticks(o, specEval(o, r, t.hp)))).toArray());
		}
		return out;
	}

	/**
	 * How many of these specs are better than this one: they cost no more energy, take no longer and deal as much or more,
	 * whatever the monster's Defence. Specs whose damage changes with its HP can't be compared, and a {@link #TIE_LOSER} isn't counted.
	 */
	private int better(int i, List<Optimizer.SpecOption> damage, List<double[]> worth)
	{
		if (hpDependent.contains(damage.get(i)))
		{
			return 0;
		}
		int count = 0;
		for (int j = 0; j < damage.size(); j++)
		{
			Optimizer.SpecOption other = damage.get(j);
			if (j == i || other.cost > damage.get(i).cost || hpDependent.contains(other) || other.weapon.name().equals(TIE_LOSER))
			{
				continue;
			}
			boolean asGood = true;
			boolean same = other.cost == damage.get(i).cost;
			for (int s = 0; s < worth.get(i).length; s++)
			{
				asGood &= worth.get(j)[s] >= worth.get(i)[s];
				same &= worth.get(j)[s] == worth.get(i)[s];
			}
			// two that are exactly alike: the first counts as the better one
			if (asGood && (!same || j < i))
			{
				count++;
			}
		}
		return count;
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

	private boolean damageOnly(Plan plan)
	{
		return plan.specs.stream().noneMatch(o -> kind(o.weapon, t).lowersDefence());
	}

	/** Whether the plan specs with this weapon. */
	private static boolean uses(Plan plan, String weapon)
	{
		return plan.specs.stream().anyMatch(o -> o.weapon.name().equals(weapon));
	}

	/**
	 * Works out what each spec of the opening adds: the average kill time if you stop before it, less the time if you stop
	 * after it. Later specs start from the fights where every defence spec before them landed.
	 */
	private void addSteps(Plan plan, Target.Reductions start)
	{
		List<State> states = Collections.singletonList(new State(start, t.hp, 0, 1, false));
		boolean afterLanding = false;
		for (Optimizer.SpecOption o : plan.opening)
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
			total += s.prob * (s.seconds + main(s.r).time(s.hpLeft));
			chance += s.prob;
		}
		return total / chance;
	}

	/** The Defence states the fastest plans most likely end in, other than the starting one. */
	private List<Target.Reductions> outcomes(List<Plan> plans, Target.Reductions start)
	{
		Map<String, Target.Reductions> byKey = new HashMap<>();
		Map<String, Double> chance = new HashMap<>();
		// plans that only differ in their damage specs leave the same Defence: the fastest of them stands for all
		Map<List<Optimizer.SpecOption>, Plan> fastest = new LinkedHashMap<>();
		for (Plan plan : plans)
		{
			fastest.putIfAbsent(plan.opening.stream().filter(o -> kind(o.weapon, t).lowersDefence()).collect(Collectors.toList()), plan);
		}
		int counted = Math.min(OUTCOME_PLANS, fastest.size());
		for (Plan plan : fastest.values().stream().limit(counted).collect(Collectors.toList()))
		{
			for (State s : plan.ends)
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
	 * Plays an opening's specs in order, splitting the fight into hit / miss outcomes for defence specs (and damage ranges
	 * for BGS), then adds the main setup's average time to finish each outcome off.
	 */
	private Plan evaluate(List<Optimizer.SpecOption> seq, Target.Reductions start, int startEnergy)
	{
		List<State> states = Collections.singletonList(new State(start, t.hp, 0, 1, false));
		double[] land = new double[seq.size()];
		Energy energy = new Energy(startEnergy, regenTicks);
		for (int i = 0; i < seq.size(); i++)
		{
			double[] landed = new double[1];
			states = advance(states, seq.get(i), landed);
			land[i] = landed[0];
			energy.use(seq.get(i).cost, ticks(seq.get(i), seq.get(i).eval));
		}
		double ttk = 0;
		for (State s : states)
		{
			ttk += s.prob * (s.seconds + main(s.r).time(s.hpLeft));
		}
		return new Plan(seq, ttk, land, states, energy);
	}

	/** Every way the fight can stand after one more spec. Stores its chance to land in {@code landed[0]}. */
	private List<State> advance(List<State> states, Optimizer.SpecOption o, double[] landed)
	{
		List<State> next = new ArrayList<>();
		double alive = 0;
		for (State s : states)
		{
			if (s.hpLeft <= 0)
			{
				next.add(s); // already dead: the rest of the energy isn't used
				continue;
			}
			DpsCalc.Eval e = specEval(o, s.r, s.hpLeft);
			alive += s.prob;
			landed[0] += s.prob * landChance(e);
			for (Branch b : branches(o, s.r, s.hpLeft))
			{
				add(next, new State(b.r, s.hpLeft - b.damage, s.seconds + ticks(o, e) * SECONDS_PER_TICK, s.prob * b.prob, b.missed));
			}
		}
		landed[0] = alive > 0 ? landed[0] / alive : 0;
		return next;
	}

	/** Ticks a spec takes on average, with the boosted casts it can lead to. */
	private static double ticks(Optimizer.SpecOption o, DpsCalc.Eval e)
	{
		return e.speed + DpsCalc.extraCasts(o.weapon, e) * DpsCalc.ZORYA_CAST_TICKS;
	}

	/** One way a spec can go: its chance, the Defence it leaves and the damage it deals. */
	private static final class Branch
	{
		final double prob;
		final Target.Reductions r;
		/** Average damage. */
		final double damage;
		/** Chance of each amount of damage, if known, and what's added on top of it (a burn's average). */
		final double[] pmf;
		final double extra;
		/** True when a defence spec missed. */
		final boolean missed;
		/** The main setup against that Defence (looked up when it's first needed). */
		private MainSetup then;

		Branch(double prob, Target.Reductions r, double damage, double[] pmf, double extra, boolean missed)
		{
			this.prob = prob;
			this.r = r;
			this.damage = damage;
			this.pmf = pmf;
			this.extra = extra;
			this.missed = missed;
		}
	}

	/** Every way this spec can go at this HP, against the Defence these reductions leave (cached). */
	private List<Branch> branches(Optimizer.SpecOption o, Target.Reductions from, double hp)
	{
		String key = index.get(o) + "|" + from.key() + "|" + level(o, hp);
		List<Branch> out = branches.get(key);
		if (out != null)
		{
			return out;
		}
		out = new ArrayList<>();
		branches.put(key, out);
		boolean tekton = t.name.startsWith("Tekton");
		Kind kind = kind(o.weapon, t);
		DpsCalc.Eval e = specEval(o, from, hp);
		double hit = landChance(e);
		double burn = DpsCalc.specBurn(o.weapon.name(), e, t);
		if (DpsCalc.extraCasts(o.weapon, e) > 0 && e.damagePmf != null)
		{
			// a special that lands is followed by boosted casts with the same rolls: all of it as one amount of damage
			double[] landed = e.damagePmf.clone();
			landed[0] = Math.max(0, landed[0] - (1 - e.accuracy));
			double[] total = landed;
			for (int i = 0; i < DpsCalc.ZORYA_CASTS; i++)
			{
				total = HitDist.add(total, e.damagePmf);
			}
			total[0] += 1 - e.accuracy;
			out.add(new Branch(1, from, e.expected * (1 + DpsCalc.extraCasts(o.weapon, e)), total, 0, false));
			return out;
		}
		if (kind == Kind.RALOS && e.accuracy > 0)
		{
			// two hits, each lowering Defence when it lands: the second is likelier to land after the first
			Target.Reductions one = from.copy();
			one.ralos++;
			Target.Reductions two = one.copy();
			two.ralos++;
			double first = e.accuracy;
			double second = specEval(o, one, hp).accuracy;
			double both = first * second;
			double single = first * (1 - second) + (1 - first) * first;
			double each = e.expected / (2 * both + single);
			out.add(new Branch(1 - both - single, from, 0, null, 0, true));
			out.add(new Branch(single, one, each, null, 0, false));
			out.add(new Branch(both, two, 2 * each, null, 0, false));
			return out;
		}
		if (!kind.lowersDefence() || hit <= 0)
		{
			out.add(new Branch(1, from, e.expected + burn, e.damagePmf, burn, kind.lowersDefence()));
			return out;
		}
		// miss (or a 0): no drain, except on Tekton
		Target.Reductions miss = from;
		if (tekton && (kind == Kind.DWH || kind == Kind.ELDER_MAUL))
		{
			miss = from.copy();
			miss.tektonMisses++;
		}
		else if (tekton && kind == Kind.BGS)
		{
			miss = from.copy();
			miss.bgsDamage += 10;
		}
		out.add(new Branch(1 - hit, miss, 0, null, 0, true));
		if (kind == Kind.BGS || kind == Kind.AYAK)
		{
			// the drain equals the damage dealt: follow a few damage ranges
			for (double[] bucket : drainBuckets(e))
			{
				Target.Reductions r = from.copy();
				if (kind == Kind.BGS)
				{
					r.bgsDamage += (int) Math.round(bucket[1]);
				}
				else
				{
					r.ayak += (int) Math.round(bucket[1]);
				}
				out.add(new Branch(bucket[0], r, bucket[1], null, 0, false));
			}
			return out;
		}
		Target.Reductions r = from.copy();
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
		double[] landed = null;
		if (e.damagePmf != null && e.damagePmf.length > 1)
		{
			landed = e.damagePmf.clone();
			landed[0] = 0;
			for (int d = 1; d < landed.length; d++)
			{
				landed[d] /= hit;
			}
		}
		out.add(new Branch(hit, r, (e.expected + burn) / hit, landed, burn / hit, false));
		return out;
	}

	/** Special energy during the kill: 10% comes back every {@link #ticks}, counted from the start of the kill. */
	private static final class Energy
	{
		private final int ticks;
		private int left;
		/** Ticks since the kill started, and how often 10% has come back. */
		private double now;
		private int regens;

		Energy(int left, int ticks)
		{
			this.left = left;
			this.ticks = ticks;
		}

		Energy(Energy from)
		{
			this(from.left, from.ticks);
			now = from.now;
			regens = from.regens;
		}

		/** Moves on, adding the energy that comes back meanwhile. */
		void pass(double time)
		{
			now += time;
			while ((regens + 1) * ticks <= now + 1e-9)
			{
				regens++;
				left = Math.min(100, left + 10);
			}
		}

		/** Uses a spec that takes {@code speed} ticks. */
		void use(int cost, double speed)
		{
			left -= cost;
			pass(speed);
		}

		/** Ticks to wait until a spec of this cost can be used (0 when it can be used now). */
		double waitFor(int cost)
		{
			int have = left;
			int steps = regens;
			while (have < cost)
			{
				have += 10;
				steps++;
			}
			return have == left ? 0 : steps * ticks - now;
		}
	}

	/**
	 * Adds an opening as a plan, with later specs: from its own weapons (one weapon at a time when nothing can be used at
	 * the start), and from any weapon when that saves clearly more, since it's another weapon to bring.
	 */
	private void addPlans(List<Plan> plans, Plan opening, List<Optimizer.SpecOption> all, List<Optimizer.SpecOption> runnersUp)
	{
		List<List<Optimizer.SpecOption>> choices = new ArrayList<>();
		if (opening.opening.isEmpty())
		{
			all.forEach(o -> choices.add(Collections.singletonList(o)));
			runnersUp.forEach(o -> choices.add(Collections.singletonList(o)));
		}
		else
		{
			choices.add(new ArrayList<>(new LinkedHashSet<>(opening.opening)));
		}
		double fastest = Double.MAX_VALUE;
		for (List<Optimizer.SpecOption> weapons : choices)
		{
			Plan own = extend(opening, weapons);
			if (!own.specs.isEmpty())
			{
				plans.add(own);
				fastest = Math.min(fastest, own.ttk);
			}
		}
		Plan any = extend(opening, all);
		if (!any.specs.isEmpty() && any.ttk < fastest - NEAR_TIE)
		{
			plans.add(any);
		}
	}

	/**
	 * The opening with later specs added: each time, the weapon that saves the most kill time, used on the first attack
	 * once its energy is back. Stops when no spec helps, or too few kills last that long.
	 */
	private Plan extend(Plan opening, List<Optimizer.SpecOption> options)
	{
		MainSetup setup = main(t.reductions());
		if (setup.dps <= 0 || setup.speed <= 0)
		{
			return opening;
		}
		Energy energy = new Energy(opening.energy);
		Fights fights = new Fights();
		for (State s : opening.ends)
		{
			fights.add(s.r, s.hpLeft, s.prob);
		}
		List<Step> later = new ArrayList<>();
		while (opening.opening.size() + later.size() < maxSpecs)
		{
			Optimizer.SpecOption pick = null;
			double pickSaves = 0;
			int pickAttacks = 0;
			Map<Integer, Fights> after = new HashMap<>();
			for (Optimizer.SpecOption o : options)
			{
				int attacks = (int) Math.ceil(energy.waitFor(o.cost) / setup.speed - 1e-9);
				if (attacks == 0 && later.isEmpty())
				{
					continue; // it fits in the starting energy: that's another opening
				}
				Fights then = after.get(attacks);
				if (then == null)
				{
					then = fights.afterAttacks(attacks);
					after.put(attacks, then);
				}
				if (then.alive() < MIN_LATER_CHANCE)
				{
					continue;
				}
				double saves = then.saves(o);
				// a near tie goes to the other weapon, as in settleTie
				double lead = pick == null ? 0 : pick.weapon.name().equals(TIE_LOSER) ? -NEAR_TIE
					: o.weapon.name().equals(TIE_LOSER) ? NEAR_TIE : 0;
				if (saves >= MIN_LATER_SAVING && (pick == null || saves > pickSaves + lead))
				{
					pick = o;
					pickSaves = saves;
					pickAttacks = attacks;
				}
			}
			if (pick == null)
			{
				break;
			}
			fights = after.get(pickAttacks);
			energy.pass(pickAttacks * setup.speed);
			later.add(new Step(pick, pickSaves, false, energy.now * SECONDS_PER_TICK, fights.alive(), fights.lands(pick)));
			energy.use(pick.cost, ticks(pick, pick.eval));
			fights = fights.after(pick);
		}
		return later.isEmpty() ? opening : new Plan(opening, later);
	}

	/** The ways a spec can go against one Defence state, looked up again only when the HP makes a difference. */
	private final class ByHp
	{
		private final Optimizer.SpecOption o;
		private final Target.Reductions r;
		private int level = -1;
		private List<Branch> ways;

		ByHp(Optimizer.SpecOption o, Target.Reductions r)
		{
			this.o = o;
			this.r = r;
		}

		List<Branch> at(double hp)
		{
			int now = level(o, hp);
			if (now != level)
			{
				level = now;
				ways = branches(o, r, hp);
			}
			return ways;
		}
	}

	/** Seconds this spec saves when used at each HP point, against the Defence these reductions leave (cached). */
	private double[] savings(Optimizer.SpecOption o, Target.Reductions r)
	{
		String key = index.get(o) + "|" + r.key();
		double[] out = savings.get(key);
		if (out == null)
		{
			out = new double[points + 1];
			MainSetup now = main(r);
			double seconds = ticks(o, specEval(o, r, t.hp)) * SECONDS_PER_TICK;
			ByHp ways = new ByHp(o, r);
			for (int i = 1; i <= points; i++)
			{
				double hp = i * pointHp;
				double left = 0;
				for (Branch b : ways.at(hp))
				{
					if (b.then == null)
					{
						b.then = main(b.r);
					}
					if (b.pmf == null)
					{
						left += b.prob * b.then.time(hp - b.damage);
						continue;
					}
					for (int d = 0; d < b.pmf.length && d + b.extra < hp; d++)
					{
						if (b.pmf[d] > 0)
						{
							left += b.prob * b.pmf[d] * b.then.time(hp - d - b.extra);
						}
					}
				}
				out[i] = now.time(hp) - seconds - left;
			}
			savings.put(key, out);
		}
		return out;
	}

	/** Every way the fight can stand at one moment: the chance of each HP point, per Defence state. Dead isn't kept. */
	private final class Fights
	{
		private final Map<String, double[]> chance = new LinkedHashMap<>();
		private final Map<String, Target.Reductions> states = new HashMap<>();

		/** Adds a chance to be at this HP in this Defence state. */
		void add(Target.Reductions r, double hp, double prob)
		{
			share(at(r), hp, prob);
		}

		/** The chance of each HP point in this Defence state (a new state starts with none). */
		private double[] at(Target.Reductions r)
		{
			String key = r.key();
			states.putIfAbsent(key, r);
			return chance.computeIfAbsent(key, k -> new double[points + 1]);
		}

		/** Adds a chance to be at this HP, shared between the two nearest HP points. Dead isn't kept. */
		private void share(double[] at, double hp, double prob)
		{
			if (hp <= 0 || prob <= 0)
			{
				return;
			}
			double x = Math.max(1, Math.min(points, hp / pointHp));
			int lo = (int) x;
			at[lo] += prob * (lo + 1 - x);
			if (lo < points)
			{
				at[lo + 1] += prob * (x - lo);
			}
		}

		/** Chance the monster is still alive. */
		double alive()
		{
			double total = 0;
			for (double[] at : chance.values())
			{
				total += Arrays.stream(at).sum();
			}
			return total;
		}

		/** Seconds this spec saves if it's used now, over every kill. */
		double saves(Optimizer.SpecOption o)
		{
			double total = 0;
			for (Map.Entry<String, double[]> e : chance.entrySet())
			{
				double[] each = savings(o, states.get(e.getKey()));
				for (int i = 1; i <= points; i++)
				{
					total += e.getValue()[i] * each[i];
				}
			}
			return total;
		}

		/** This spec's chance to land if it's used now. */
		double lands(Optimizer.SpecOption o)
		{
			double total = 0;
			for (Map.Entry<String, double[]> e : chance.entrySet())
			{
				double lands = 0;
				int level = -1;
				for (int i = 1; i <= points; i++)
				{
					if (e.getValue()[i] > 0)
					{
						if (level(o, i * pointHp) != level)
						{
							level = level(o, i * pointHp);
							lands = landChance(specEval(o, states.get(e.getKey()), i * pointHp));
						}
						total += e.getValue()[i] * lands;
					}
				}
			}
			return total / alive();
		}

		/** The fights after this many attacks with the main setup. */
		Fights afterAttacks(int attacks)
		{
			if (attacks == 0)
			{
				return this;
			}
			Fights out = new Fights();
			chance.forEach((key, at) ->
			{
				Target.Reductions r = states.get(key);
				MainSetup setup = main(r);
				double spread = setup.deviation * Math.sqrt(attacks);
				double[] next = new double[points + 1];
				for (int i = 1; i <= points; i++)
				{
					if (at[i] < 1e-9)
					{
						continue;
					}
					double left = setup.hpAfter(i * pointHp, attacks);
					for (double z : SPREAD)
					{
						// no more HP than before, however unlucky
						double hp = Math.min(i * pointHp, left + z * spread);
						if (hp > 0)
						{
							share(next, hp, at[i] / SPREAD.length);
						}
					}
				}
				out.put(r, next);
			});
			return out;
		}

		/** The fights after using this spec. */
		Fights after(Optimizer.SpecOption o)
		{
			Fights all = new Fights();
			chance.forEach((key, at) ->
			{
				ByHp ways = new ByHp(o, states.get(key));
				Map<Branch, double[]> next = new HashMap<>();
				for (int i = 1; i <= points; i++)
				{
					if (at[i] < 1e-9)
					{
						continue;
					}
					double hp = i * pointHp;
					for (Branch b : ways.at(hp))
					{
						double prob = at[i] * b.prob;
						if (prob < 1e-9)
						{
							continue;
						}
						double[] to = next.computeIfAbsent(b, k -> all.at(k.r));
						if (b.pmf == null)
						{
							share(to, hp - b.damage, prob);
							continue;
						}
						for (int d = 0; d < b.pmf.length; d++)
						{
							share(to, hp - d - b.extra, prob * b.pmf[d]);
						}
					}
				}
			});
			Fights out = new Fights();
			all.chance.forEach((key, at) -> out.put(all.states.get(key), at));
			return out;
		}

		/** Keeps a Defence state unless it's too unlikely to matter. */
		private void put(Target.Reductions r, double[] at)
		{
			if (Arrays.stream(at).sum() >= MIN_LATER_STATE)
			{
				states.put(r.key(), r);
				chance.put(r.key(), at);
			}
		}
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

	/** Hits that drain what they deal, split into up to four equally likely damage ranges: {probability, average damage}. */
	private static List<double[]> drainBuckets(DpsCalc.Eval e)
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

	/** Which of the {@link #HP_LEVELS} this HP is in, for specs whose damage depends on it (0: it doesn't, or full HP). */
	private int level(Optimizer.SpecOption o, double hp)
	{
		return hp >= t.hp || !hpDependent.contains(o) ? 0 : Math.max(1, (int) Math.ceil(hp * HP_LEVELS / t.hp));
	}

	/** The spec's damage and accuracy at this HP, against the Defence these reductions leave (cached). */
	private DpsCalc.Eval specEval(Optimizer.SpecOption o, Target.Reductions r, double hp)
	{
		int level = level(o, hp);
		String key = index.get(o) + "|" + r.key() + "|" + level;
		DpsCalc.Eval e = specEvals.get(key);
		if (e == null)
		{
			Target at = t.withReductions(r);
			if (level > 0)
			{
				at = at.atHp(Math.max(1, (int) Math.round((level - 0.5) * t.hp / HP_LEVELS)));
			}
			e = DpsCalc.evaluate(o.loadout, p, at, true, true);
			specEvals.put(key, e);
		}
		return e;
	}

	/**
	 * Groups the plan's end states by which defence specs landed, with the main setup's DPS for each (a range for
	 * BGS, whose drain depends on the damage), and the DPS once every defence spec in the opening has landed.
	 */
	private void addOutcomes(Plan plan, Target.Reductions start)
	{
		int[] planned = new int[Kind.values().length];
		for (Optimizer.SpecOption o : plan.opening)
		{
			planned[kind(o.weapon, t).ordinal()]++;
		}
		planned[Kind.DAMAGE.ordinal()] = 0;
		planned[Kind.RALOS.ordinal()] *= 2; // two hits each
		// outcomes only say whether a BGS or Eye of Ayak hit
		planned[Kind.BGS.ordinal()] = Math.min(1, planned[Kind.BGS.ordinal()]);
		planned[Kind.AYAK.ordinal()] = Math.min(1, planned[Kind.AYAK.ordinal()]);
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
			landed[Kind.RALOS.ordinal()] = s.r.ralos - start.ralos;
			landed[Kind.ACCURSED.ordinal()] = s.r.accursed && !start.accursed ? 1 : 0;
			landed[Kind.AYAK.ordinal()] = s.r.ayak > start.ayak ? 1 : 0;
			// a missed BGS on Tekton still drains 10, but that's not a landed spec
			landed[Kind.BGS.ordinal()] = s.r.bgsDamage - start.bgsDamage > (t.name.startsWith("Tekton") ? 10 : 0) ? 1 : 0;
			if (Arrays.stream(landed).sum() == 0)
			{
				continue;
			}
			String key = Arrays.toString(landed);
			landedBy.put(key, landed);
			double dps = main(s.r).dps;
			double[] g = groups.computeIfAbsent(key, k -> new double[]{0, 0, Double.MAX_VALUE, 0});
			g[0] += s.prob;
			g[1] += s.prob * dps;
			g[2] = Math.min(g[2], dps);
			g[3] = Math.max(g[3], dps);
		}
		List<Outcome> list = new ArrayList<>();
		String all = Arrays.toString(planned);
		String light = plan.opening.stream().anyMatch(o -> o.weapon.name().equals("Darklight")) ? "Darklight" : "Arclight";
		for (Map.Entry<String, double[]> e : groups.entrySet())
		{
			int[] landed = landedBy.get(e.getKey());
			double[] g = e.getValue();
			List<String> parts = new ArrayList<>();
			int count = landedPart(parts, "Elder maul", landed[Kind.ELDER_MAUL.ordinal()])
				+ landedPart(parts, "Dragon warhammer", landed[Kind.DWH.ordinal()])
				+ landedPart(parts, light, landed[Kind.ARCLIGHT.ordinal()])
				+ landedPart(parts, "Emberlight", landed[Kind.EMBERLIGHT.ordinal()])
				+ landedPart(parts, "Accursed sceptre", landed[Kind.ACCURSED.ordinal()])
				+ landedPart(parts, "Tonalztics hit", landed[Kind.RALOS.ordinal()])
				+ landedPart(parts, "Eye of Ayak", landed[Kind.AYAK.ordinal()])
				+ landedPart(parts, "BGS", landed[Kind.BGS.ordinal()]);
			boolean bgs = landed[Kind.BGS.ordinal()] > 0 || landed[Kind.AYAK.ordinal()] > 0;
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

	/** The main setup's numbers against the Defence these reductions leave (cached). */
	private MainSetup main(Target.Reductions r)
	{
		String key = r.key();
		MainSetup m = mainAt.get(key);
		if (m == null)
		{
			m = new MainSetup(t.withReductions(r));
			mainAt.put(key, m);
		}
		return m;
	}

	/** The main setup against one Defence state. */
	private final class MainSetup
	{
		final double dps;
		/** Ticks per attack. */
		final double speed;
		/** Average damage per attack, and its standard deviation. */
		private final double damage;
		final double deviation;
		/** Average attacks to kill from each HP (null when the damage distribution isn't known). */
		private final double[] attacks;
		/** Whether the damage changes with the monster's HP. */
		private final boolean hpDependent;

		MainSetup(Target at)
		{
			DpsCalc.Eval e = DpsCalc.evaluate(main, p, at, false, true);
			dps = e.dps;
			speed = e.speed;
			damage = e.expected;
			// the same exact method as the results table's Avg. TTK, so "with no spec" always matches it
			attacks = DpsCalc.hitsToKill(main, p, at, e);
			hpDependent = DpsCalc.hpDependent(main, at);
			double variance = 0;
			for (int d = 0; e.damagePmf != null && d < e.damagePmf.length; d++)
			{
				variance += e.damagePmf[d] * (d - damage) * (d - damage);
			}
			deviation = Math.sqrt(variance);
		}

		/** Average seconds to deal {@code hp} damage. */
		double time(double hp)
		{
			if (hp <= 0)
			{
				return 0;
			}
			if (dps <= 0)
			{
				return 1e9; // the main setup can't damage it
			}
			if (attacks == null)
			{
				return hp / dps;
			}
			double h = Math.min(t.hp, hp);
			int lo = (int) h;
			int hi = Math.min(t.hp, lo + 1);
			return (attacks[lo] + (attacks[hi] - attacks[lo]) * (h - lo)) * speed * SECONDS_PER_TICK;
		}

		/** The HP left on average after this many attacks from {@code hp} (negative: past dead). */
		double hpAfter(double hp, int count)
		{
			if (!hpDependent || attacks == null)
			{
				return hp - count * damage;
			}
			// follow the attacks-to-kill curve, which has the damage at every HP in it
			double left = time(hp) / (speed * SECONDS_PER_TICK) - count;
			if (left <= attacks[1])
			{
				return (left - attacks[1]) * damage;
			}
			int lo = 1;
			int hi = t.hp;
			while (hi - lo > 1)
			{
				int mid = (lo + hi) / 2;
				if (attacks[mid] <= left)
				{
					lo = mid;
				}
				else
				{
					hi = mid;
				}
			}
			return lo + (left - attacks[lo]) / Math.max(1e-9, attacks[hi] - attacks[lo]);
		}
	}
}
