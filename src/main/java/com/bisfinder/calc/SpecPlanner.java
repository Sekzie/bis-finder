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
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/**
 * Recommends how to spend special attack energy over a kill. The energy you start with goes on an opening: every mix of
 * defence-lowering and damage specs that fits in it (and in the player's Max specs) is scored by its average time to
 * kill. Each defence spec can hit or miss, so every outcome is followed with its probability, and the rest of the kill
 * uses the main setup against the Defence that outcome leaves. On longer kills energy comes back (10% every 30 seconds,
 * or 15 with a Lightbearer), so later specs are added as soon as they can be paid for, valued by how likely the monster
 * is to still be alive and the HP it has left by then. Spec weapons are used with the main setup's armour.
 * <p>
 * The monster gets its lowered Defence back a level at a time meanwhile, and a burn only counts for as long as it's alive.
 * In a fight that goes on in another phase with the Defence still lowered, what that saves there counts too.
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
	/** Levels a monster gets back are followed in steps of a quarter of a level. */
	private static final int REGAIN_STEPS = 4;
	/** A drain that depends on the damage is followed in this many equally likely steps. */
	private static final int DRAIN_RANGES = 12;
	/** From this many of the main setup's max hits away from dead, the average damage of a spec says enough. */
	private static final int STEADY_HITS = 4;
	/** Steps to find the moment a kill ends while something is still burning. */
	private static final int BURN_ROUNDS = 14;
	/** HP points followed between specs (monsters with less HP use every HP). */
	private static final int HP_POINTS = 100;
	/** Defence states less likely than this are dropped between later specs. */
	private static final double MIN_LATER_STATE = 1e-3;
	/** The middles of 20 equally likely slices of a normal distribution: how damage over many attacks spreads. */
	private static final double[] SPREAD = {-1.960, -1.440, -1.150, -0.935, -0.755, -0.598, -0.454, -0.319, -0.189, -0.063,
		0.063, 0.189, 0.319, 0.454, 0.598, 0.755, 0.935, 1.150, 1.440, 1.960};
	/** Outcomes less likely than this are dropped. */
	private static final double MIN_PROBABILITY = 1e-6;
	/** The fastest plans also get the best order for their damage specs. */
	private static final int REORDERED_PLANS = 10;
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
		DAMAGE, DWH, ELDER_MAUL, BGS, ARCLIGHT, EMBERLIGHT, ACCURSED, RALOS, AYAK, FIRST_HIT;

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
		/** Seconds saved in the phases after this one, by bosses that keep their lowered Defence. */
		public final double laterPhases;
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
		/** The energy left after the opening. */
		private final Energy energy;

		/** An opening on its own. */
		private Plan(List<Optimizer.SpecOption> opening, double ttk, double laterPhases, double[] landChance, Energy energy)
		{
			this.specs = opening;
			this.opening = opening;
			this.later = Collections.emptyList();
			this.cost = SpecPlanner.cost(opening);
			this.ttk = ttk;
			this.laterPhases = laterPhases;
			this.landChance = landChance;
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
			double carried = 0;
			for (Step s : later)
			{
				landChance[specs.size()] = s.lands;
				specs.add(s.spec);
				saved += s.saves - s.carried;
				carried += s.carried;
			}
			this.cost = start.cost;
			this.ttk = start.ttk - saved;
			this.laterPhases = start.laterPhases + carried;
			this.energy = start.energy;
		}

		/** What plans are compared by: the kill time, less what the plan saves in the phases after it. */
		double score()
		{
			return ttk - laterPhases;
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
		/** How many of those are in the phases after this one. */
		final double carried;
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
			this(spec, saves, 0, afterLanding, 0, 1, 0);
		}

		private Step(Optimizer.SpecOption spec, double saves, double carried, boolean afterLanding, double at, double chance, double lands)
		{
			this.spec = spec;
			this.saves = saves;
			this.carried = carried;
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

		/** Seconds this plan saves on an average kill, those in the phases after this one included. */
		public double saves(Plan plan)
		{
			return noSpecTtk - plan.score();
		}

		/** Seconds each spec saves when they all do the same (one damage weapon, used at the start), or 0. */
		public double savesPerSpec(Plan plan)
		{
			boolean alike = plan.damageOnly && plan.later.isEmpty() && plan.opening.stream().allMatch(o -> o == plan.opening.get(0));
			return alike && !plan.opening.isEmpty() ? saves(plan) / plan.opening.size() : 0;
		}

		/** Average kill time with the best plan, or with no spec if none helps, less what it saves in the phases after this one. */
		public double ttk()
		{
			return best != null ? best.score() : noSpecTtk;
		}
	}

	/** A phase the fight goes on in with the Defence still lowered, and the setup you kill it with there. */
	static final class Phase
	{
		private final Loadout main;
		private final Target t;

		Phase(Loadout main, Target t)
		{
			this.main = main;
			this.t = t;
		}
	}

	private final Loadout main;
	private final PlayerSetup p;
	private final Target t;
	/** The same for the phase after this one, when the monster keeps its lowered Defence in it (null for most). */
	private final SpecPlanner next;
	private final Map<String, DpsCalc.Eval> specEvals = new HashMap<>();
	/** The main setup's numbers per Defence state, and per levels those leave. */
	private final Map<String, MainSetup> mainAt = new HashMap<>();
	private final Map<String, MainSetup> mainByLevels = new HashMap<>();
	/** For later specs only the levels count, not the specs that left them: one set of reductions stands for all with the same. */
	private final Map<String, Target.Reductions> sameLevels = new HashMap<>();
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
	private SpecPlanner(Loadout main, PlayerSetup p, Target t, int maxSpecs, List<Phase> later)
	{
		this.main = main;
		this.p = p;
		this.t = t;
		this.next = later.isEmpty() ? null : new SpecPlanner(later.get(0).main, p, later.get(0).t, maxSpecs, later.subList(1, later.size()));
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
		return recommend(main, p, t, options, energy, maxSpecs, Collections.emptyList());
	}

	/** The same in a fight that goes on in these phases, in which the monster's lowered Defence still counts. */
	static Recommendation recommend(Loadout main, PlayerSetup p, Target t, List<Optimizer.SpecOption> options, int energy, int maxSpecs,
		List<Phase> later)
	{
		if (options == null || options.isEmpty() || maxSpecs <= 0 || t.hp <= 0)
		{
			return null;
		}
		return new SpecPlanner(main, p, t, maxSpecs, later).run(options, Math.max(0, Math.min(100, energy)));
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
		if (DpsCalc.firstHitSpec(n))
		{
			return Kind.FIRST_HIT;
		}
		return Kind.DAMAGE;
	}

	/** What has to be the first hit, then Elder maul (35%), DWH (30%), the Accursed sceptre (15%) and the flat drains. */
	private static int order(Kind k)
	{
		switch (k)
		{
			case FIRST_HIT:
				return -1;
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
		// of styles and weapons with the same effect (Arclight and Darklight), only the one that saves the most is worth using
		Target.Reductions start = t.reductions();
		Map<Kind, Plan> bestOfKind = new HashMap<>();
		for (Optimizer.SpecOption o : reducers)
		{
			bestOfKind.merge(kind(o.weapon, t), evaluate(Collections.singletonList(o), energy), (a, b) -> b.score() < a.score() - 1e-9 ? b : a);
		}
		reducers.removeIf(o -> bestOfKind.get(kind(o.weapon, t)).opening.get(0) != o);
		// what takes (almost) no time goes first: it can end the kill before the others are needed
		damage.sort(Comparator.comparing((Optimizer.SpecOption o) -> ticks(o, o.eval) > 1)
			.thenComparingDouble((Optimizer.SpecOption o) -> -o.perFullBar()));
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
		all.removeIf(o -> kind(o.weapon, t) == Kind.FIRST_HIT);
		all.addAll(unbeaten);
		List<Plan> plans = new ArrayList<>();
		for (List<Optimizer.SpecOption> seq : sequences)
		{
			addPlans(plans, evaluate(seq, energy), all, runnersUp);
		}
		plans.sort(Comparator.comparingDouble(Plan::score));
		for (int i = 0; i < Math.min(REORDERED_PLANS, plans.size()); i++)
		{
			plans.set(i, bestOrder(plans.get(i), energy));
		}
		plans.sort(Comparator.comparingDouble(Plan::score));
		settleTie(plans);

		Plan best = !plans.isEmpty() && plans.get(0).score() < noSpec - MIN_SAVING ? plans.get(0) : null;
		// runner-ups use other weapons than the best plan and each other, so no weapon is listed twice
		Set<Optimizer.SpecOption> shown = new HashSet<>();
		if (best != null)
		{
			shown.addAll(best.specs);
		}
		List<Plan> others = new ArrayList<>();
		for (Plan pl : plans)
		{
			if (others.size() == 2 || pl.score() >= noSpec - MIN_SAVING)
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
				double alone = plans.stream().filter(pl -> pl.specs.stream().allMatch(s -> s == o)).mapToDouble(Plan::score)
					.min().orElse(noSpec);
				skipped.add(new Skipped(o, landChance(o, specEval(o, start, t.hp)), noSpec - alone));
			}
		}
		return new Recommendation(best, others, noSpec, skipped, outcomes(plans, start));
	}

	/**
	 * This plan with the damage weapons of its opening in the order that kills fastest: one that does a share of the
	 * monster's HP is worth more early on.
	 */
	private Plan bestOrder(Plan plan, int energy)
	{
		List<Optimizer.SpecOption> first = new ArrayList<>(plan.opening);
		first.removeIf(o -> !kind(o.weapon, t).lowersDefence());
		List<Optimizer.SpecOption> weapons = plan.opening.stream().filter(o -> !first.contains(o)).distinct().collect(Collectors.toList());
		if (weapons.size() < 2)
		{
			return plan;
		}
		Plan best = evaluate(plan.opening, energy);
		boolean changed = false;
		for (List<Optimizer.SpecOption> order : orders(weapons))
		{
			List<Optimizer.SpecOption> seq = new ArrayList<>(first);
			for (Optimizer.SpecOption o : order)
			{
				plan.opening.stream().filter(s -> s == o).forEach(seq::add);
			}
			Plan other = evaluate(seq, energy);
			if (other.score() < best.score() - 1e-9)
			{
				best = other;
				changed = true;
			}
		}
		return !changed ? plan : plan.later.isEmpty() ? best : new Plan(best, plan.later);
	}

	/** Every order these can go in. */
	private static List<List<Optimizer.SpecOption>> orders(List<Optimizer.SpecOption> of)
	{
		if (of.isEmpty())
		{
			return Collections.singletonList(Collections.emptyList());
		}
		List<List<Optimizer.SpecOption>> out = new ArrayList<>();
		for (Optimizer.SpecOption o : of)
		{
			List<Optimizer.SpecOption> rest = new ArrayList<>(of);
			rest.remove(o);
			for (List<Optimizer.SpecOption> after : orders(rest))
			{
				List<Optimizer.SpecOption> order = new ArrayList<>();
				order.add(o);
				order.addAll(after);
				out.add(order);
			}
		}
		return out;
	}

	/**
	 * What one use of each damage spec is worth: its damage without and with what burns, and how little time it takes, against
	 * the Defence at the start and, if you have defence specs, once it's gone.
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
				branches(o, r, t.hp).stream().mapToDouble(b -> b.prob * b.damage).sum(),
				branches(o, r, t.hp).stream().mapToDouble(b -> b.prob * (b.damage + b.burn)).sum(),
				-ticks(o, specEval(o, r, t.hp)))).toArray());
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
		for (int i = 1; i < plans.size() && plans.get(i).score() <= plans.get(0).score() + NEAR_TIE; i++)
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
		Opening so = new Opening(start, t.hp);
		boolean afterLanding = false;
		for (Optimizer.SpecOption o : plan.opening)
		{
			Opening next = advance(so, o);
			plan.steps.add(new Step(o, seconds(so) - seconds(next) + carried(next) - carried(so), afterLanding));
			if (kind(o.weapon, t).lowersDefence())
			{
				next = next.landed();
				afterLanding = true;
			}
			if (next.states.isEmpty())
			{
				return;
			}
			so = next;
		}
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
			for (State s : play(plan.opening).states)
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
				build(options, kind(o.weapon, t) == Kind.FIRST_HIT ? i + 1 : i, energy - o.cost, cur, out);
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

	/**
	 * One way the fight can go: the Defence its specs left, and the chance of every amount of HP left, before what burns.
	 * Dead isn't kept.
	 */
	private static final class State
	{
		final Target.Reductions r;
		/** Chance of each HP left, from {@code low} up, and the total. */
		final int low;
		final double[] chance;
		final double prob;
		/** Ticks since the kill started. */
		final double ticks;
		/** What the specs so far have set burning. */
		final List<Burn> burns;
		/** True when the last defence spec missed. */
		final boolean missed;

		State(Target.Reductions r, int low, double[] chance, double prob, double ticks, List<Burn> burns, boolean missed)
		{
			this.r = r;
			this.low = low;
			this.chance = chance;
			this.prob = prob;
			this.ticks = ticks;
			this.burns = burns;
			this.missed = missed;
		}

		/** This and another way with the same Defence, as one. */
		State with(State o)
		{
			int from = Math.min(low, o.low);
			double[] both = new double[Math.max(low + chance.length, o.low + o.chance.length) - from];
			for (int i = 0; i < chance.length; i++)
			{
				both[low - from + i] += chance[i];
			}
			for (int i = 0; i < o.chance.length; i++)
			{
				both[o.low - from + i] += o.chance[i];
			}
			double all = prob + o.prob;
			List<Burn> burning = burns;
			if (burns != o.burns)
			{
				burning = new ArrayList<>();
				for (int i = 0; i < burns.size(); i++)
				{
					Burn a = burns.get(i);
					burning.add(new Burn((a.damage * prob + o.burns.get(i).damage * o.prob) / all, a.start, a.ticks));
				}
			}
			return new State(r, from, both, all, (ticks * prob + o.ticks * o.prob) / all, burning, missed);
		}

		/** The HP left on average. */
		double averageHp()
		{
			double total = 0;
			for (int i = 0; i < chance.length; i++)
			{
				total += chance[i] * (low + i);
			}
			return total / prob;
		}
	}

	/** Damage a spec adds over the next seconds, on average, and when it started. */
	private static final class Burn
	{
		final double damage;
		final double start;
		final double ticks;

		Burn(double damage, double start, double ticks)
		{
			this.damage = damage;
			this.start = start;
			this.ticks = ticks;
		}
	}

	/** What these burns have dealt by this tick. */
	private static double burned(List<Burn> burns, double tick)
	{
		double total = 0;
		for (Burn b : burns)
		{
			total += b.damage * Math.max(0, Math.min(1, (tick - b.start) / b.ticks));
		}
		return total;
	}

	/** Every way the fight can stand after an opening. */
	private static final class Opening
	{
		final List<State> states;
		/** The ways it can be over already: only their chance and ticks count. */
		final List<State> over;
		/** Chance the last spec landed, in the fights that got to it. */
		final double lands;

		/** Before the first spec. */
		Opening(Target.Reductions start, int hp)
		{
			this(Collections.singletonList(new State(start, hp, new double[]{1}, 1, 0, Collections.emptyList(), false)),
				Collections.emptyList(), 0);
		}

		Opening(List<State> states, List<State> over, double lands)
		{
			this.states = states;
			this.over = over;
			this.lands = lands;
		}

		/** Only the fights still going in which the last defence spec landed. */
		Opening landed()
		{
			return new Opening(states.stream().filter(s -> !s.missed).collect(Collectors.toList()), Collections.emptyList(), lands);
		}
	}

	/** The last opening played, and how the fight could stand before its first spec and after each one. */
	private final List<Optimizer.SpecOption> played = new ArrayList<>();
	private final List<Opening> stages = new ArrayList<>();

	/**
	 * Plays an opening's specs in order, splitting the fight into hit / miss outcomes for defence specs (and damage ranges
	 * for BGS). It goes on from the specs it has in common with the last one, which are most of them.
	 */
	private Opening play(List<Optimizer.SpecOption> seq)
	{
		if (stages.isEmpty())
		{
			stages.add(new Opening(t.reductions(), t.hp));
		}
		int same = 0;
		while (same < seq.size() && same < played.size() && played.get(same) == seq.get(same))
		{
			same++;
		}
		played.subList(same, played.size()).clear();
		stages.subList(same + 1, stages.size()).clear();
		for (Optimizer.SpecOption o : seq.subList(same, seq.size()))
		{
			stages.add(advance(stages.get(stages.size() - 1), o));
			played.add(o);
		}
		return stages.get(seq.size());
	}

	/** An opening's average kill time, with the main setup finishing off every way it can go. */
	private Plan evaluate(List<Optimizer.SpecOption> seq, int startEnergy)
	{
		Energy energy = new Energy(startEnergy, regenTicks);
		seq.forEach(o -> energy.use(o.cost, ticks(o, o.eval)));
		Opening end = play(seq);
		double[] land = new double[seq.size()];
		Arrays.setAll(land, i -> stages.get(i + 1).lands);
		return new Plan(seq, seconds(end), carried(end) - carried(stages.get(0)), land, energy);
	}

	/** Seconds the phases after this one take less, as the monster comes out of every way an opening can go. */
	private double carried(Opening o)
	{
		if (next == null)
		{
			return 0;
		}
		double total = 0;
		double chance = 0;
		for (State s : o.over)
		{
			total += s.prob * carried(s.r, 0);
			chance += s.prob;
		}
		for (State s : o.states)
		{
			total += s.prob * carried(s.r, main(s.r).time(s.averageHp(), s.burns, s.ticks));
			chance += s.prob;
		}
		return total / chance;
	}

	/** Seconds the phases after this one take less because of the levels the monster hasn't got back when it starts them. */
	private double carried(Target.Reductions r, double seconds)
	{
		if (next == null)
		{
			return 0;
		}
		Target.Reductions left = later(r, seconds / SECONDS_PER_TICK);
		double time = next.main(left).time(next.t.hp);
		return next.main(new Target.Reductions()).time(next.t.hp) - time + next.carried(left, time);
	}

	/** Average seconds to the kill, finishing with the main setup. */
	private double seconds(Opening o)
	{
		double total = 0;
		double chance = 0;
		for (State s : o.over)
		{
			total += s.prob * s.ticks * SECONDS_PER_TICK;
			chance += s.prob;
		}
		for (State s : o.states)
		{
			MainSetup then = main(s.r);
			for (int i = 0; i < s.chance.length; i++)
			{
				if (s.chance[i] > 0)
				{
					total += s.chance[i] * (s.ticks * SECONDS_PER_TICK + then.time(s.low + i, s.burns, s.ticks));
				}
			}
			chance += s.prob;
		}
		return total / chance;
	}

	/** Every way the fight can stand after one more spec. */
	private Opening advance(Opening from, Optimizer.SpecOption o)
	{
		List<State> next = new ArrayList<>();
		List<State> over = new ArrayList<>(from.over);
		double alive = 0;
		double lands = 0;
		for (State s : from.states)
		{
			double hp = s.averageHp();
			DpsCalc.Eval e = specEval(o, s.r, hp);
			double takes = ticks(o, e);
			alive += s.prob;
			lands += s.prob * landChance(o, e);
			for (Branch b : branches(o, s.r, hp))
			{
				if (s.prob * b.prob < MIN_PROBABILITY)
				{
					continue;
				}
				double[] hits = b.hits();
				int low = s.low - (hits.length - 1);
				double[] left = new double[s.chance.length + hits.length - 1];
				for (int i = 0; i < s.chance.length; i++)
				{
					for (int d = 0; d < hits.length; d++)
					{
						left[s.low + i - d - low] += s.chance[i] * b.prob * hits[d];
					}
				}
				Target.Reductions r = later(b.r, takes);
				// what's at 0 or below is dead
				int alivefrom = Math.min(left.length, Math.max(0, 1 - low));
				double killed = Arrays.stream(left, 0, alivefrom).sum();
				if (killed > 0)
				{
					over.add(new State(r, 0, new double[0], killed, s.ticks + takes, s.burns, b.missed));
				}
				double[] still = Arrays.copyOfRange(left, alivefrom, left.length);
				double prob = Arrays.stream(still).sum();
				if (prob < MIN_PROBABILITY)
				{
					continue;
				}
				List<Burn> burns = s.burns;
				if (b.burn > 0)
				{
					burns = new ArrayList<>(burns);
					burns.add(new Burn(b.burn, s.ticks, DpsCalc.burnTicks(o.weapon.name())));
				}
				next.add(new State(r, low + alivefrom, still, prob, s.ticks + takes, burns, b.missed));
			}
		}
		return new Opening(merge(next), over, alive > 0 ? lands / alive : 0);
	}

	/** Puts ways the fight can go that left the same Defence together. */
	private static List<State> merge(List<State> states)
	{
		Map<String, State> out = new LinkedHashMap<>();
		for (State s : states)
		{
			out.merge(s.r.key() + "/" + s.missed + "/" + s.burns.size(), s, State::with);
		}
		return new ArrayList<>(out.values());
	}

	/** These reductions once this many more ticks have passed: the monster gets its levels back one at a time. */
	private Target.Reductions later(Target.Reductions r, double ticks)
	{
		int drained = main(r).drained;
		double back = drained == 0 ? 0 : t.withReductions(r).regains(ticks);
		if (back < 1e-9)
		{
			return r;
		}
		if (back >= drained)
		{
			// all of it is back, but what the Eye of Ayak takes is a bonus: that stays gone
			Target.Reductions none = new Target.Reductions();
			none.ayak = r.ayak;
			return none;
		}
		Target.Reductions out = r.copy();
		out.regained += back;
		if (!t.regainsAtOnce())
		{
			out.regained = Math.round(out.regained * REGAIN_STEPS) / (double) REGAIN_STEPS;
		}
		return out;
	}

	/**
	 * Makes a defence spec work on the Defence the monster has by now. {@code after} is {@code before} with the spec added, which
	 * {@link Target} works out in one fixed order from the full Defence, without what came back in between.
	 */
	private Target.Reductions fromNow(Kind kind, boolean missed, int damage, Target.Reductions before, Target.Reductions after)
	{
		Target now = t.withReductions(before);
		int def = now.defence;
		boolean demon = now.has("demon");
		switch (kind)
		{
			case ELDER_MAUL:
				def -= missed ? def * 5 / 100 : def * 35 / 100;
				break;
			case DWH:
				def -= missed ? def * 5 / 100 : def * 3 / 10;
				break;
			case ACCURSED:
				def = def * 17 / 20;
				break;
			case ARCLIGHT:
				def -= (demon ? 2 : 1) * now.undrained / 20 + 1;
				break;
			case EMBERLIGHT:
				def -= (demon ? 3 : 1) * now.undrained / 20 + 1;
				break;
			case RALOS:
				def -= now.magicLevel / 8;
				break;
			case BGS:
			case FIRST_HIT:
				def -= damage;
				break;
			default:
				return after;
		}
		Target.Reductions out = after.copy();
		out.regained = 0;
		// what it was on its way to get back next stays on its way
		out.regained = Math.max(now.lowestDefence, def) - t.withReductions(out).defence + before.regained - Math.round(before.regained);
		return out;
	}

	/**
	 * Ticks a spec takes on average, with the boosted casts it can lead to. A granite maul's hit comes on top of your attacks and
	 * takes none. A dragon thrownaxe flies the tick after an attack, instead of the wait for the next one: on a slow weapon that
	 * even gains time.
	 */
	private double ticks(Optimizer.SpecOption o, DpsCalc.Eval e)
	{
		if (o.weapon.name().startsWith("Granite maul"))
		{
			return 0;
		}
		if (o.weapon.name().equals("Dragon thrownaxe"))
		{
			return 1 + e.speed - main(t.reductions()).speed;
		}
		return e.speed + DpsCalc.extraCasts(o.weapon, e) * DpsCalc.ZORYA_CAST_TICKS;
	}

	/** One way a spec can go: its chance, the Defence it leaves and the damage it deals. */
	private final class Branch
	{
		final double prob;
		final Target.Reductions r;
		/** Average damage of its hits, and the chance of each amount if it's known. */
		final double damage;
		private final double[] pmf;
		/** What it sets burning on average. */
		final double burn;
		/** True when a defence spec missed. */
		final boolean missed;
		private double[] drops;
		/** The main setup once it's done (looked up when first needed). */
		private MainSetup then;
		/** Seconds the main setup then needs from each HP that's gone before the burn is (worked out when first needed). */
		private double[] soon;

		Branch(double prob, Target.Reductions r, double damage, double[] pmf, double burn, boolean missed)
		{
			this.prob = prob;
			this.r = r;
			this.damage = damage;
			this.pmf = pmf;
			this.burn = burn;
			this.missed = missed;
		}

		/** Chance of each amount of damage. When only the average is known, it's split over the two amounts next to it. */
		double[] hits()
		{
			if (pmf != null)
			{
				return pmf;
			}
			int lo = (int) damage;
			double[] out = new double[lo + 2];
			out[lo + 1] = damage - lo;
			out[lo] = 1 - out[lo + 1];
			return out;
		}

		/** The chance to drop this many HP points: every amount of damage is shared between the two nearest. */
		double[] drops()
		{
			if (drops == null)
			{
				double[] hits = hits();
				drops = new double[(int) ((hits.length - 1) / pointHp) + 2];
				for (int d = 0; d < hits.length; d++)
				{
					double x = d / pointHp;
					int lo = (int) x;
					drops[lo] += hits[d] * (lo + 1 - x);
					drops[lo + 1] += hits[d] * (x - lo);
				}
			}
			return drops;
		}

		/** Average seconds the main setup needs once this spec has hit from this HP. */
		double after(double hp, Optimizer.SpecOption o, MainSetup then, double takes)
		{
			double[] hits = hits();
			if (hp - hits.length > then.steadyFrom)
			{
				return rest(hp - damage, o, then, takes); // the time left is a straight line there
			}
			double left = 0;
			for (int d = 0; d < hits.length && d < hp; d++)
			{
				if (hits[d] > 0)
				{
					left += hits[d] * rest(hp - d, o, then, takes);
				}
			}
			return left;
		}

		/** Average seconds the main setup needs from this HP, once this spec is done and with what it set burning. */
		private double rest(double hp, Optimizer.SpecOption o, MainSetup then, double takes)
		{
			if (burn <= 0)
			{
				return then.time(hp);
			}
			int ticks = DpsCalc.burnTicks(o.weapon.name());
			if (soon == null)
			{
				List<Burn> burns = Collections.singletonList(new Burn(burn, 0, ticks));
				double[] all = new double[t.hp + 1];
				int h = 1;
				while (h <= t.hp && then.time(h - burn) / SECONDS_PER_TICK + takes < ticks)
				{
					all[h] = then.time(h, burns, takes);
					h++;
				}
				soon = Arrays.copyOf(all, h);
			}
			if (hp >= soon.length - 1)
			{
				return then.time(hp - burn);
			}
			int lo = (int) Math.max(0, hp);
			return soon[lo] + (soon[lo + 1] - soon[lo]) * (Math.max(0, hp) - lo);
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
		double hit = landChance(o, e);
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
			one = fromNow(kind, false, 0, from, one);
			Target.Reductions two = one.copy();
			two.ralos++;
			two = fromNow(kind, false, 0, one, two);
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
			out.add(new Branch(1, from, e.expected, e.damagePmf, burn, kind.lowersDefence()));
			return out;
		}
		// miss (or a 0): no drain, except on Tekton
		Target.Reductions miss = from;
		if (tekton && (kind == Kind.DWH || kind == Kind.ELDER_MAUL))
		{
			miss = from.copy();
			miss.tektonMisses++;
			miss = fromNow(kind, true, 0, from, miss);
		}
		else if (tekton && kind == Kind.BGS)
		{
			miss = from.copy();
			miss.bgsDamage += 10;
			miss = fromNow(kind, true, 10, from, miss);
		}
		out.add(new Branch(1 - hit, miss, 0, null, 0, true));
		if (kind == Kind.BGS || kind == Kind.AYAK || kind == Kind.FIRST_HIT)
		{
			// the drain equals the damage dealt: follow a few damage ranges
			for (DrainRange range : drainRanges(e))
			{
				Target.Reductions r = from.copy();
				int drains = (int) Math.round(range.damage);
				if (kind != Kind.AYAK)
				{
					Target now = t.withReductions(from);
					// more than it takes to reach the floor makes no difference
					drains = now.lowestDefence > 0 ? Math.min(drains, now.defence - now.lowestDefence) : drains;
					r.bgsDamage += drains;
				}
				else
				{
					r.ayak += drains;
				}
				out.add(new Branch(range.prob, fromNow(kind, false, drains, from, r), range.damage, range.pmf, 0, false));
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
		out.add(new Branch(hit, fromNow(kind, false, 0, from, r), e.expected / hit, landed, burn / hit, false));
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
			choices.add(opening.opening.stream().distinct().filter(o -> kind(o.weapon, t) != Kind.FIRST_HIT).collect(Collectors.toList()));
		}
		double fastest = Double.MAX_VALUE;
		for (List<Optimizer.SpecOption> weapons : choices)
		{
			Plan own = extend(opening, weapons);
			if (!own.specs.isEmpty())
			{
				plans.add(own);
				fastest = Math.min(fastest, own.score());
			}
		}
		Plan any = extend(opening, all);
		if (!any.specs.isEmpty() && any.score() < fastest - NEAR_TIE)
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
		Fights fights = new Fights(play(opening.opening), energy.now);
		List<Step> later = new ArrayList<>();
		while (opening.opening.size() + later.size() < maxSpecs)
		{
			Optimizer.SpecOption pick = null;
			double pickSaves = 0;
			double pickCarried = 0;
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
				double[] both = then.saves(o);
				double saves = both[0] + both[1];
				// a near tie goes to the other weapon, as in settleTie
				double lead = pick == null ? 0 : pick.weapon.name().equals(TIE_LOSER) ? -NEAR_TIE
					: o.weapon.name().equals(TIE_LOSER) ? NEAR_TIE : 0;
				if (saves >= MIN_LATER_SAVING && (pick == null || saves > pickSaves + lead))
				{
					pick = o;
					pickSaves = saves;
					pickCarried = both[1];
					pickAttacks = attacks;
				}
			}
			if (pick == null)
			{
				break;
			}
			fights = after.get(pickAttacks);
			energy.pass(pickAttacks * setup.speed);
			later.add(new Step(pick, pickSaves, pickCarried, false, energy.now * SECONDS_PER_TICK, fights.alive(), fights.lands(pick)));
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

	/**
	 * Seconds this spec saves when used at each HP point, against the Defence these reductions leave (cached), and then the same
	 * for the phases after this one.
	 */
	private double[] savings(Optimizer.SpecOption o, Target.Reductions r)
	{
		String key = index.get(o) + "|" + r.key();
		double[] out = savings.get(key);
		if (out == null)
		{
			out = new double[(points + 1) * (next == null ? 1 : 2)];
			MainSetup now = main(r);
			double takes = ticks(o, specEval(o, r, t.hp));
			ByHp ways = new ByHp(o, r);
			for (int i = 1; i <= points; i++)
			{
				double hp = i * pointHp;
				double left = 0;
				double carried = 0;
				for (Branch b : ways.at(hp))
				{
					if (b.then == null)
					{
						b.then = main(later(b.r, takes));
					}
					double rest = b.after(hp, o, b.then, takes);
					left += b.prob * rest;
					carried += b.prob * carried(b.r, takes * SECONDS_PER_TICK + rest);
				}
				out[i] = now.time(hp) - takes * SECONDS_PER_TICK - left;
				if (next != null)
				{
					out[points + 1 + i] = carried - carried(r, now.time(hp));
				}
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
		/** Ticks since the kill started, what's burning on average, and how much of that is off the HP here. */
		private final double now;
		private final List<Burn> burns;
		private final double burnt;

		private Fights(double now, List<Burn> burns)
		{
			this.now = now;
			this.burns = burns;
			this.burnt = burned(burns, now);
		}

		/** The fights still going after an opening that took this many ticks. */
		Fights(Opening o, double now)
		{
			this(now, averageBurns(o));
			for (State s : o.states)
			{
				double off = burned(s.burns, now);
				double[] at = at(s.r);
				for (int i = 0; i < s.chance.length; i++)
				{
					share(at, s.low + i - off, s.chance[i]);
				}
			}
		}

		/** The chance of each HP point in this Defence state (a new state starts with none). */
		private double[] at(Target.Reductions r)
		{
			String key = main(r).levels + "/" + r.accursed + "/" + (r.regained - Math.round(r.regained));
			states.putIfAbsent(key, sameLevels.computeIfAbsent(key, k -> r));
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
				total += sum(at);
			}
			return total;
		}

		/** Seconds this spec saves if it's used now, over every kill: in this phase, and in the ones after it. */
		double[] saves(Optimizer.SpecOption o)
		{
			double[] total = new double[2];
			for (Map.Entry<String, double[]> e : chance.entrySet())
			{
				double[] each = savings(o, states.get(e.getKey()));
				for (int i = 1; i <= points; i++)
				{
					total[0] += e.getValue()[i] * each[i];
					total[1] += next == null ? 0 : e.getValue()[i] * each[points + 1 + i];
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
							lands = landChance(o, specEval(o, states.get(e.getKey()), i * pointHp));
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
			double ticks = attacks * main(t.reductions()).speed;
			Fights out = new Fights(now + ticks, burns);
			double burns = out.burnt - burnt;
			chance.forEach((key, at) ->
			{
				Target.Reductions r = states.get(key);
				Target.Reductions then = later(r, ticks);
				MainSetup setup = main(r);
				double spread = setup.deviation * Math.sqrt(attacks);
				double[] next = new double[points + 1];
				if (!setup.hpDependent)
				{
					// the same damage from every HP: work out once how many HP points each part of it takes
					double dealt = setup.dealt(ticks);
					double most = (Math.max(0, dealt - SPREAD[0] * spread) + burns) / pointHp;
					double[] drops = new double[(int) most + 2];
					for (double z : SPREAD)
					{
						double x = (Math.max(0, dealt - z * spread) + burns) / pointHp; // no more HP than before, however unlucky
						drops[(int) x] += ((int) x + 1 - x) / SPREAD.length;
						drops[(int) x + 1] += (x - (int) x) / SPREAD.length;
					}
					for (int i = 1; i <= points; i++)
					{
						for (int d = 0; d < drops.length && d < i && at[i] >= 1e-9; d++)
						{
							next[i - d] += at[i] * drops[d];
						}
					}
					out.put(then, next);
					return;
				}
				double[] hpAfter = setup.hpAfter(ticks, main(then));
				for (int i = 1; i <= points; i++)
				{
					if (at[i] < 1e-9)
					{
						continue;
					}
					for (double z : SPREAD)
					{
						// no more HP than before, however unlucky
						share(next, Math.min(i * pointHp, hpAfter[i] + z * spread) - burns, at[i] / SPREAD.length);
					}
				}
				out.put(then, next);
			});
			return out;
		}

		/** The fights after using this spec. */
		Fights after(Optimizer.SpecOption o)
		{
			double takes = ticks(o, o.eval);
			Fights all = new Fights(now, burns);
			double alive = alive();
			double[] burn = new double[1];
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
						burn[0] += prob * b.burn / alive;
						double[] to = next.computeIfAbsent(b, k -> all.at(later(k.r, takes)));
						double[] drops = b.drops();
						if (i > drops.length)
						{
							for (int d = 0; d < drops.length; d++)
							{
								to[i - d] += prob * drops[d];
							}
							continue;
						}
						double[] hits = b.hits();
						for (int d = 0; d < hits.length; d++)
						{
							share(to, hp - d, prob * hits[d]);
						}
					}
				}
			});
			List<Burn> burning = new ArrayList<>(burns);
			if (burn[0] > 0)
			{
				burning.add(new Burn(burn[0], now, DpsCalc.burnTicks(o.weapon.name())));
			}
			Fights out = new Fights(now + takes, burning);
			double off = out.burnt - burnt;
			all.chance.forEach((key, at) ->
			{
				double[] next = at;
				if (off > 0)
				{
					next = new double[points + 1];
					for (int i = 1; i <= points; i++)
					{
						out.share(next, i * pointHp - off, at[i]);
					}
				}
				out.put(all.states.get(key), next);
			});
			return out;
		}

		/** Keeps a Defence state unless it's too unlikely to matter. */
		private void put(Target.Reductions r, double[] at)
		{
			if (sum(at) >= MIN_LATER_STATE)
			{
				double[] to = at(r);
				for (int i = 1; i <= points; i++)
				{
					to[i] += at[i];
				}
			}
		}
	}

	private static double sum(double[] of)
	{
		double total = 0;
		for (double x : of)
		{
			total += x;
		}
		return total;
	}

	/** What's burning after an opening, averaged over the fights still going. */
	private static List<Burn> averageBurns(Opening o)
	{
		double alive = o.states.stream().mapToDouble(s -> s.prob).sum();
		List<Burn> out = new ArrayList<>();
		for (State s : o.states)
		{
			s.burns.forEach(b -> out.add(new Burn(b.damage * s.prob / alive, b.start, b.ticks)));
		}
		return out;
	}

	/** Chance a spec lands: that it deals damage, which is what lowers Defence. */
	private static double landChance(Optimizer.SpecOption o, DpsCalc.Eval e)
	{
		int rolls = DpsCalc.clawRolls(o.weapon.name());
		if (rolls > 0)
		{
			return 1 - Math.pow(1 - e.accuracy, rolls); // claws can do 1 or 2 damage when every roll fails
		}
		return e.damagePmf != null && e.damagePmf.length > 0 ? 1 - e.damagePmf[0] : e.accuracy;
	}

	/** Hits of about the same size from a spec that drains what it deals: their chance, average damage, and the chance of each amount. */
	private static final class DrainRange
	{
		final double prob;
		final double damage;
		final double[] pmf;

		DrainRange(double prob, double damage, double[] pmf)
		{
			this.prob = prob;
			this.damage = damage;
			this.pmf = pmf;
		}
	}

	/** Hits that drain what they deal, split into up to {@link #DRAIN_RANGES} equally likely ranges. */
	private static List<DrainRange> drainRanges(DpsCalc.Eval e)
	{
		double[] pmf = e.damagePmf;
		if (pmf == null || pmf.length < 2)
		{
			return Collections.singletonList(new DrainRange(e.accuracy, e.accuracy > 0 ? e.expected / e.accuracy : 0, null));
		}
		List<DrainRange> out = new ArrayList<>();
		double target = (1 - pmf[0]) / DRAIN_RANGES;
		double mass = 0;
		double sum = 0;
		int from = 1;
		for (int d = 1; d < pmf.length; d++)
		{
			mass += pmf[d];
			sum += pmf[d] * d;
			if (mass >= target - 1e-12 || d == pmf.length - 1)
			{
				if (mass > 0)
				{
					double[] each = new double[d + 1];
					for (int i = from; i <= d; i++)
					{
						each[i] = pmf[i] / mass;
					}
					out.add(new DrainRange(mass, sum / mass, each));
				}
				mass = 0;
				sum = 0;
				from = d + 1;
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
		planned[Kind.BGS.ordinal()] = Math.min(1, planned[Kind.BGS.ordinal()] + planned[Kind.FIRST_HIT.ordinal()]);
		planned[Kind.FIRST_HIT.ordinal()] = 0;
		planned[Kind.AYAK.ordinal()] = Math.min(1, planned[Kind.AYAK.ordinal()]);
		if (Arrays.stream(planned).sum() == 0)
		{
			return;
		}
		Map<String, double[]> groups = new LinkedHashMap<>(); // chance, dps sum, min, max
		Map<String, int[]> landedBy = new HashMap<>();
		Opening played = play(plan.opening);
		List<State> ends = new ArrayList<>(played.states);
		ends.addAll(played.over);
		for (State s : ends)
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
		String drains = plan.opening.stream().filter(o -> kind(o.weapon, t) == Kind.FIRST_HIT).map(o -> o.weapon.displayName).findFirst().orElse("BGS");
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
				+ landedPart(parts, drains, landed[Kind.BGS.ordinal()]);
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
			Target at = t.withReductions(r);
			String levels = at.defence + "/" + at.magicLevel + "/" + r.ayak + (t.regainsAtOnce() ? "/" + r.regained : "");
			m = mainByLevels.get(levels);
			if (m == null)
			{
				m = new MainSetup(at, r, levels);
				mainByLevels.put(levels, m);
			}
			mainAt.put(key, m);
		}
		return m;
	}

	/** The main setup against one Defence state, which the monster slowly gets out of again. */
	private final class MainSetup
	{
		/** DPS against the Defence it has now. */
		final double dps;
		/** Ticks per attack. */
		final double speed;
		/** Average damage per attack now, and its standard deviation. */
		private final double damage;
		final double deviation;
		/** From this HP up, each HP more takes about the same extra time. */
		final int steadyFrom;
		/** Average ticks to kill from each HP if the Defence stayed like this (null when the damage distribution isn't known). */
		private final double[] steady;
		/** The same with the Defence coming back (worked out when first needed). */
		private double[] whole;
		/** Whether the damage changes with the monster's HP. */
		private final boolean hpDependent;
		/** Levels the monster has to get back before it's undrained, and the specs that took them. */
		final int drained;
		private final Target.Reductions r;
		/** Ticks until the next one is back, and the setup against that. */
		private final double regainTicks;
		private MainSetup next;

		/** Equal for equal levels. */
		final String levels;

		MainSetup(Target at, Target.Reductions r, String levels)
		{
			this.r = r;
			this.levels = levels;
			drained = at.drained;
			regainTicks = at.regainTicks();
			DpsCalc.Eval e = DpsCalc.evaluate(main, p, at, false, true);
			dps = e.dps;
			speed = e.speed;
			damage = e.expected;
			// the same exact method as the results table's Avg. TTK, so "with no spec" always matches it
			steady = DpsCalc.hitsToKill(main, p, at, e);
			for (int h = 0; steady != null && h < steady.length; h++)
			{
				steady[h] *= speed;
			}
			hpDependent = DpsCalc.hpDependent(main, at);
			double variance = 0;
			for (int d = 0; e.damagePmf != null && d < e.damagePmf.length; d++)
			{
				variance += e.damagePmf[d] * (d - damage) * (d - damage);
			}
			deviation = Math.sqrt(variance);
			int max = e.damagePmf == null ? 0 : e.damagePmf.length - 1;
			int from = STEADY_HITS * max;
			if (steady != null && from + max <= t.hp)
			{
				double step = (steady[from + max] - steady[from]) / max;
				from = DpsCalc.slope(steady, from, from + max, step, step / 100) ? from : t.hp;
			}
			steadyFrom = from;
		}

		/** The main setup once the monster has its next level back (the Bloat gets them all at once). */
		private MainSetup next()
		{
			if (next == null)
			{
				next = main(later(r, regainTicks));
			}
			return next;
		}

		/**
		 * Ticks until the next level is back. The monster's levels come back on a timer of their own, so for the
		 * {@code first} one that's half the time on average.
		 */
		private double lasts(boolean first)
		{
			return regainTicks / (first && !t.regainsAtOnce() ? 2 : 1);
		}

		/**
		 * Average ticks to kill from each HP. As the Defence comes back the damage drops, so every tick counts as the share of
		 * the kill it is at the Defence of that moment.
		 */
		private double[] whole()
		{
			if (whole != null)
			{
				return whole;
			}
			if (drained == 0)
			{
				whole = steady;
				return whole;
			}
			double[] out = new double[t.hp + 1];
			double[] share = new double[t.hp + 1]; // of the kill, still to do
			Arrays.fill(share, 1);
			int from = 1; // less HP than this is dead by now
			for (MainSetup at = this; from <= t.hp; at = at.next())
			{
				double each = at.lasts(at == this);
				for (int h = from; h <= t.hp; h++)
				{
					double left = share[h] * at.steady[h];
					if (at.drained == 0 || left <= each)
					{
						out[h] += left;
						share[h] = 0;
						from = h == from ? h + 1 : from;
					}
					else
					{
						out[h] += each;
						share[h] -= each / at.steady[h];
					}
				}
			}
			if (t.base.hl > 0 && t.base.hl < t.hp)
			{
				// it gets them all back when it heals: what's left then goes against its full Defence
				double[] undrained = main(new Target.Reductions()).steady;
				double before = out[t.base.hl];
				for (int h = 1; h <= t.hp; h++)
				{
					out[h] = h <= t.base.hl ? undrained[h] : out[h] - before + undrained[t.base.hl];
				}
			}
			whole = out;
			return whole;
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
			if (steady == null)
			{
				return hp / dps;
			}
			double[] kill = whole();
			double h = Math.min(t.hp, hp);
			int lo = (int) h;
			int hi = Math.min(t.hp, lo + 1);
			return (kill[lo] + (kill[hi] - kill[lo]) * (h - lo)) * SECONDS_PER_TICK;
		}

		/**
		 * Average seconds from this tick until the monster is dead, when burns take their part of {@code hp}: only what they
		 * do before it's dead counts.
		 */
		double time(double hp, List<Burn> burns, double tick)
		{
			double all = 0;
			double end = 0;
			for (Burn b : burns)
			{
				all += b.damage;
				end = Math.max(end, b.start + b.ticks);
			}
			double shortest = time(hp - all);
			if (all <= 0 || tick + shortest / SECONDS_PER_TICK >= end)
			{
				return shortest;
			}
			double longest = time(hp - burned(burns, tick));
			for (int i = 0; i < BURN_ROUNDS; i++)
			{
				double middle = (shortest + longest) / 2;
				if (time(hp - burned(burns, tick + middle / SECONDS_PER_TICK)) > middle)
				{
					shortest = middle;
				}
				else
				{
					longest = middle;
				}
			}
			return (shortest + longest) / 2;
		}

		/**
		 * The HP left on average at every HP point after this many ticks (negative: past dead), by when the monster has the
		 * Defence of {@code then}.
		 */
		double[] hpAfter(double ticks, MainSetup then)
		{
			double[] out = new double[points + 1];
			for (int i = 1; i <= points; i++)
			{
				// follow the kill times, which have the damage at every HP in them
				out[i] = steady == null || then.steady == null ? i * pointHp - ticks / speed * damage
					: then.hpWith(time(i * pointHp) / SECONDS_PER_TICK - ticks);
			}
			return out;
		}

		/** The damage done in this many ticks on average, when it doesn't depend on the monster's HP. */
		double dealt(double ticks)
		{
			double dealt = 0;
			double left = ticks;
			for (MainSetup at = this; left > 0; at = at.next())
			{
				double now = at.drained == 0 ? left : Math.min(left, at.lasts(at == this));
				dealt += now / at.speed * at.damage;
				left -= now;
				if (at.drained == 0)
				{
					break;
				}
			}
			return dealt;
		}

		/** The HP this setup needs this many more ticks from on average (negative: past dead). */
		private double hpWith(double left)
		{
			double[] kill = whole();
			if (left <= kill[1])
			{
				return (left - kill[1]) / speed * damage;
			}
			int lo = 1;
			int hi = t.hp;
			while (hi - lo > 1)
			{
				int mid = (lo + hi) / 2;
				if (kill[mid] <= left)
				{
					lo = mid;
				}
				else
				{
					hi = mid;
				}
			}
			return lo + (left - kill[lo]) / Math.max(1e-9, kill[hi] - kill[lo]);
		}
	}
}
