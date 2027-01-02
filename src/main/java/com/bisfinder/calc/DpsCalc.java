package com.bisfinder.calc;

import com.bisfinder.calc.CombatStyle.Stance;
import com.bisfinder.calc.CombatStyle.Type;
import com.bisfinder.data.Equip;
import com.bisfinder.data.Monster;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Player-vs-monster DPS using the standard OSRS formulas, following the OSRS Wiki DPS calculator's
 * documented mechanics: set effects, weapon passives, slayer helm / salve, monster attributes,
 * elemental weaknesses, special attacks and immunities.
 */
public final class DpsCalc
{
	private static final double SECONDS_PER_TICK = 0.6;

	/** Special attack energy cost (%) for weapons whose spec this calculator models. */
	public static final Map<String, Integer> SPEC_COSTS = new HashMap<>();

	static
	{
		String[][] costs = {
			{"25", "Abyssal dagger", "Dragon dagger", "Dragon longsword", "Dragon mace", "Osmumten's fang",
				"Osmumten's fang (or)", "Dual macuahuitl", "Dragon knife", "Rosewood blowpipe", "Dragon thrownaxe", "Scorching bow"},
			{"30", "Dragon halberd", "Crystal halberd", "Arkan blade"},
			{"35", "Burning claws", "Magic longbow", "Magic comp bow"},
			{"40", "Dragon shortsword"},
			{"50", "Elder maul", "Dragon warhammer", "Bandos godsword", "Saradomin godsword", "Accursed sceptre",
				"Accursed sceptre (a)", "Arclight", "Darklight", "Emberlight", "Dragon claws", "Voidwaker", "Toxic blowpipe",
				"Blazing blowpipe", "Webweaver bow", "Magic shortbow (i)", "Ancient godsword", "Armadyl godsword",
				"Zamorak godsword", "Abyssal bludgeon", "Abyssal whip", "Barrelchest anchor", "Eye of Ayak",
				"Crimson kisten", "Zorya's tome", "Ursine chainmace", "Tonalztics of Ralos", "Armadyl crossbow",
				"Granite maul (ornate handle)", "Sunspear"},
			{"55", "Magic shortbow", "Dark bow", "Eldritch Nightmare staff", "Volatile Nightmare staff", "Dragon scimitar"},
			{"60", "Granite hammer", "Granite maul", "Dragon crossbow"},
			{"65", "Heavy ballista", "Light ballista", "Saradomin's blessed sword"},
			{"75", "Zaryte crossbow", "Bone dagger", "Dorgeshuun crossbow"},
			{"100", "Saradomin sword", "Seercull"},
		};
		for (String[] row : costs)
		{
			for (int i = 1; i < row.length; i++)
			{
				SPEC_COSTS.put(row[i], Integer.parseInt(row[0]));
			}
		}
	}

	private static final Set<String> GODSWORDS = set("Ancient godsword", "Armadyl godsword", "Bandos godsword",
		"Saradomin godsword", "Zamorak godsword");
	private static final Set<String> TZHAAR_WEAPONS = set("Tzhaar-ket-em", "Tzhaar-ket-om", "Tzhaar-ket-om (t)",
		"Toktz-xil-ak", "Toktz-xil-ek", "Toktz-mej-tal");
	private static final Set<String> TWO_HIT_WEAPONS = set("Torag's hammers", "Sulphur blades", "Glacial temotli",
		"Earthbound tecpatl");
	private static final Set<Integer> MELEE_IMMUNE_IDS = ids(494, 7533, 7706, 7708, 12214, 12215, 12219, 2042, 2043, 2044);
	// Monster ID lists from the OSRS Wiki DPS calculator (src/lib/constants.ts)
	private static final Set<Integer> DUSK_IDS = ids(7851, 7854, 7855, 7882, 7883, 7886, 7887, 7888, 7889);
	private static final Set<Integer> CYCLOPES_IDS = ids(2463, 2465, 2467, 2464, 2466, 2468, 2137, 2138, 2139, 2140, 2141, 2142);
	private static final Set<Integer> TEKTON_IDS = ids(7540, 7543, 7544, 7545);
	private static final Set<Integer> GLOWING_CRYSTAL_IDS = ids(7568);
	private static final Set<Integer> GUARDIAN_IDS = ids(7569, 7570, 7571, 7572);
	private static final Set<Integer> OLM_HEAD_IDS = ids(7551, 7554);
	private static final Set<Integer> OLM_MELEE_HAND_IDS = ids(7552, 7555);
	private static final Set<Integer> OLM_MAGE_HAND_IDS = ids(7550, 7553);
	private static final Set<Integer> ICE_DEMON_IDS = ids(7584, 7585);
	private static final Set<Integer> AVIANSIE_IDS = ids(3169, 3170, 3171, 3172, 3173, 3174, 3175, 3176, 3177, 3178, 3179,
		3180, 3181, 3182, 3183, 7037);
	private static final Set<Integer> VERZIK_P1_IDS = ids(10830, 10831, 10832, 8369, 8370, 8371, 10847, 10848, 10849);
	private static final Set<Integer> MAGIC_USES_DEFENCE_IDS = ids(7584, 7585, 10830, 10831, 10832, 8369, 8370, 8371,
		10847, 10848, 10849, 10833, 10834, 10835, 8372, 8373, 8374, 10850, 10851, 10852, 8917, 8918, 8919, 8920,
		11709, 11712, 9118, 16684);
	private static final Set<Integer> NIGHTMARE_TOTEM_IDS = ids(9434, 9437, 9440, 9443, 9435, 9438, 9441, 9444);
	private static final Set<Integer> P2_WARDEN_IDS = ids(11753, 11754, 11756, 11757);
	private static final Set<Integer> GUARANTEED_ACCURACY_IDS = ids(5916, 14180);
	private static final Set<Integer> ONE_HIT_IDS = ids(7223, 8584, 11193);
	// orbs in the Ocellus fight: the first always takes your max hit, the others from ranged and from magic (their wiki pages)
	private static final int VOID_RIFT_ID = 16678;
	private static final int VOID_SIPHON_ID = 16679;
	private static final int VOID_AUGMENTER_ID = 16680;
	private static final Set<Integer> ALWAYS_MAX_MELEE = ids(11710, 11713, 12814, 11755, 11758, 14179, 14180, VOID_RIFT_ID);
	private static final Set<Integer> ALWAYS_MAX_RANGED = ids(11711, 11714, 12815, 11717, 11715, 14179, 14180, VOID_RIFT_ID, VOID_SIPHON_ID);
	private static final Set<Integer> ALWAYS_MAX_MAGIC = ids(11709, 11712, 12816, 14151, 14150, 14179, 14180, VOID_RIFT_ID, VOID_AUGMENTER_ID);
	private static final Set<Integer> TITAN_ELEMENTAL_IDS = ids(14150, 14151);
	/** Monsters where freezing spells land by the player's own magic attack roll: 140+ magic bonus always hits. */
	private static final Set<Integer> FREEZE_THRESHOLD_IDS = ids(10820, 8366, 10828, 12814, 12815, 12816);
	/** Xarth's corpse: the same rule with a threshold of 75, and water spells count too. */
	private static final int XARTH_CORPSE_ID = 16687;
	/** The same corpse doused with water: fire spells count, crush and light ranged attacks always do their max hit. */
	private static final int XARTH_DOUSED_ID = 16688;
	/** The Gemstone Crab's huge health lowers what ruby bolts can do to it. */
	private static final int GEMSTONE_CRAB_ID = 14779;
	/** Autocast staves whose special attack is a built-in spell, cast like a powered staff's. */
	static final Set<String> SPELL_SPEC_STAVES = set("Accursed sceptre (a)", "Eldritch Nightmare staff",
		"Volatile Nightmare staff");
	/** Monster ids checked one by one in the rules below (keep in step when adding an id check). */
	private static final Set<Integer> SINGLE_RULE_IDS = ids(7223, 12596, 14147, 14707, 15742, 16305, 16309, 16314, 16315,
		16640, 16677, 14009, 14010, 14013, 14014, XARTH_CORPSE_ID, XARTH_DOUSED_ID, GEMSTONE_CRAB_ID);

	/** Result of evaluating one loadout. */
	public static final class Eval
	{
		public final double dps;
		/** Expected damage per attack (or per special attack). */
		public final double expected;
		public final double accuracy;
		public final int maxHit;
		/** Expected ticks between attacks. */
		public final double speed;
		public final List<String> notes;
		/** Probability of each total damage per attack (only filled in for explained results). */
		public double[] damagePmf;
		/** The defence type the attack rolls against: stab, slash, crush, ranged (light/standard/heavy) or magic. */
		public String attackType = "";

		Eval(double dps, double expected, double accuracy, int maxHit, double speed, List<String> notes)
		{
			this.dps = dps;
			this.expected = expected;
			this.accuracy = accuracy;
			this.maxHit = maxHit;
			this.speed = speed;
			this.notes = notes;
		}
	}

	private final Loadout l;
	private final PlayerSetup p;
	private final Target t;
	private final boolean spec;
	private final List<String> notes;
	private final Set<String> names;
	private final Gear weapon;
	private final String wn;
	private final String category;
	private final Type type;
	private final Stance stance;

	// Equipment totals
	private int aStab, aSlash, aCrush, aMagic, aRanged, str, rstr, mdmg, prayerBonus;
	private boolean ammoInvalid;
	/** Set when the second of two hits only lands if the first one did (it's then listed as if it had). */
	private boolean secondNeedsFirst;

	private DpsCalc(Loadout l, PlayerSetup p, Target t, boolean spec, boolean explain)
	{
		this.l = l;
		this.p = p;
		this.t = t;
		this.spec = spec;
		this.notes = explain ? new ArrayList<>() : null;
		this.names = l.names();
		this.weapon = l.weapon();
		this.wn = weapon == null ? "" : weapon.name();
		this.category = weapon == null ? "Unarmed" : weapon.stats.category();
		this.type = l.style.type;
		this.stance = l.style.stance;
		sumEquipment();
	}

	/**
	 * Whether melee special attacks (DWH, Elder maul, BGS, Arclight) can hit this monster at all. False for
	 * monsters only polearms or specific weapons can melee (Zulrah, Kraken, Leviathan, flying monsters, ...).
	 */
	public static boolean meleeSpecsCanHit(Monster m)
	{
		if (MELEE_IMMUNE_IDS.contains(m.id) || AVIANSIE_IDS.contains(m.id) || GUARDIAN_IDS.contains(m.id) || m.has("flying"))
		{
			return false;
		}
		List<String> melee = Arrays.asList("melee", "melee attack", "stab", "slash", "crush");
		return (m.on == null || Arrays.stream(m.on).anyMatch(melee::contains)) && (m.no == null || Arrays.stream(m.no).noneMatch(melee::contains));
	}

	/**
	 * DPS, accuracy, max hit and hit distribution of a loadout against a target.
	 * @param spec    evaluate the weapon's special attack instead of its normal attack
	 * @param explain collect human-readable notes on the bonuses applied (slower; for the shown result only)
	 */
	public static Eval evaluate(Loadout l, PlayerSetup p, Target t, boolean spec, boolean explain)
	{
		return new DpsCalc(l, p, t, spec, explain).run();
	}

	/** Every monster id set above: a monster in any of them has rules of its own. */
	private static final List<Set<Integer>> ID_RULES = Arrays.asList(MELEE_IMMUNE_IDS, DUSK_IDS, CYCLOPES_IDS, TEKTON_IDS,
		GLOWING_CRYSTAL_IDS, GUARDIAN_IDS, OLM_HEAD_IDS, OLM_MELEE_HAND_IDS, OLM_MAGE_HAND_IDS, ICE_DEMON_IDS, AVIANSIE_IDS,
		VERZIK_P1_IDS, MAGIC_USES_DEFENCE_IDS, NIGHTMARE_TOTEM_IDS, P2_WARDEN_IDS, GUARANTEED_ACCURACY_IDS, ONE_HIT_IDS,
		ALWAYS_MAX_MELEE, ALWAYS_MAX_RANGED, ALWAYS_MAX_MAGIC, TITAN_ELEMENTAL_IDS, FREEZE_THRESHOLD_IDS,
		SINGLE_RULE_IDS);

	/**
	 * Which damage rules here refer to this monster id: equal keys mean the same rules. Ids checked one by one get a key
	 * of their own, so they're never merged with another variant.
	 */
	static String idRuleKey(int id)
	{
		if (SINGLE_RULE_IDS.contains(id))
		{
			return "id" + id;
		}
		StringBuilder key = new StringBuilder();
		for (int i = 0; i < ID_RULES.size(); i++)
		{
			if (ID_RULES.get(i).contains(id))
			{
				key.append(i).append(',');
			}
		}
		return key.toString();
	}

	/** An ordered set of item names. */
	private static Set<String> set(String... s)
	{
		return new LinkedHashSet<>(Arrays.asList(s));
	}

	/** An ordered set of monster ids. */
	private static Set<Integer> ids(Integer... i)
	{
		return new LinkedHashSet<>(Arrays.asList(i));
	}

	/** Adds a line to the Active effects list (only when explaining a result, and only once). */
	private void note(String s)
	{
		if (notes != null && !notes.contains(s))
		{
			notes.add(s);
		}
	}

	// ---------------------------------------------------------------- equipment checks

	/** Whether any of these items is worn. */
	private boolean wearing(String... n)
	{
		for (String s : n)
		{
			if (names.contains(s))
			{
				return true;
			}
		}
		return false;
	}

	/** Whether all of these items are worn. */
	private boolean wearingAll(String... n)
	{
		for (String s : n)
		{
			if (!names.contains(s))
			{
				return false;
			}
		}
		return true;
	}

	private boolean melee()
	{
		return type.melee();
	}

	private boolean voidRobes()
	{
		return wearing("Void knight top", "Void knight top (or)", "Elite void top", "Elite void top (or)")
			&& wearing("Void knight robe", "Void knight robe (or)", "Elite void robe", "Elite void robe (or)")
			&& wearing("Void knight gloves");
	}

	private boolean eliteVoidRobes()
	{
		return wearing("Elite void top", "Elite void top (or)") && wearing("Elite void robe", "Elite void robe (or)")
			&& wearing("Void knight gloves");
	}

	private boolean meleeVoid()
	{
		return voidRobes() && wearing("Void melee helm", "Void melee helm (or)");
	}

	private boolean rangedVoid()
	{
		return voidRobes() && wearing("Void ranger helm", "Void ranger helm (or)");
	}

	private boolean eliteRangedVoid()
	{
		return eliteVoidRobes() && wearing("Void ranger helm", "Void ranger helm (or)");
	}

	private boolean magicVoid()
	{
		return voidRobes() && wearing("Void mage helm", "Void mage helm (or)");
	}

	private boolean imbuedBlackMask()
	{
		return wearing("Black mask (i)", "Slayer helmet (i)", "V's helm");
	}

	private boolean blackMask()
	{
		return imbuedBlackMask() || wearing("Black mask", "Slayer helmet");
	}

	private boolean onTask()
	{
		return p.onSlayerTask && t.slayerMonster;
	}

	private boolean crystalBow()
	{
		return wn.equals("Crystal bow") || wn.contains("Bow of Faerdhinen");
	}

	/** Crystal armour pieces worn, weighted as the bonus counts them: helm 1, legs 2, body 3. */
	private int crystalPieces()
	{
		return (wearing("Crystal helm") ? 1 : 0) + (wearing("Crystal legs") ? 2 : 0) + (wearing("Crystal body") ? 3 : 0);
	}

	private boolean fang()
	{
		return wn.startsWith("Osmumten's fang");
	}

	private boolean scythe()
	{
		return wn.toLowerCase().contains("of vitur");
	}

	private boolean godsword()
	{
		return GODSWORDS.contains(wn);
	}

	private boolean tzhaarWeapon()
	{
		return TZHAAR_WEAPONS.contains(wn);
	}

	private boolean obsidian()
	{
		return wearingAll("Obsidian helmet", "Obsidian platelegs", "Obsidian platebody");
	}

	private boolean bloodMoonSet()
	{
		return wearingAll("Dual macuahuitl", "Blood Moon helm", "Blood Moon chestplate", "Blood Moon tassets");
	}

	/** Whether this loadout has the full Blood Moon set, macuahuitl included. */
	static boolean bloodMoonSet(Loadout l)
	{
		return l.names().containsAll(Arrays.asList("Dual macuahuitl", "Blood Moon helm", "Blood Moon chestplate",
			"Blood Moon tassets"));
	}

	private boolean blowpipe()
	{
		return wn.equals("Toxic blowpipe") || wn.equals("Blazing blowpipe");
	}

	private boolean keris()
	{
		return wn.contains("Keris");
	}

	private boolean msb()
	{
		return wn.equals("Magic shortbow") || wn.equals("Magic shortbow (i)");
	}

	/** Charged revenant weapons (and their upgrades) get their wilderness bonus. */
	private boolean revWeaponBuff()
	{
		if (!p.inWilderness || weapon == null || !"Charged".equals(weapon.stats.version()))
		{
			return false;
		}
		switch (type)
		{
			case MAGIC:
				return wearing("Accursed sceptre", "Accursed sceptre (a)", "Thammaron's sceptre", "Thammaron's sceptre (a)");
			case RANGED:
				return wearing("Craw's bow", "Webweaver bow");
			default:
				return wearing("Ursine chainmace", "Viggora's chainmace");
		}
	}

	private boolean silverWeapon()
	{
		if (type == Type.RANGED && (wearing("Blisterwood stake") || (wearing("Silver bolts") && ammoState() == 2)))
		{
			return true;
		}
		return melee() && wearing("Blessed axe", "Ivandis flail", "Blisterwood flail", "Hallowed flail", "Silver sickle",
			"Silver sickle (b)", "Emerald sickle (b)", "Enchanted emerald sickle (b)", "Ruby sickle (b)",
			"Enchanted ruby sickle (b)", "Blisterwood sickle", "Silverlight", "Darklight", "Arclight", "Rod of Ivandis", "Wolfbane");
	}

	private boolean leafBladed()
	{
		if (melee() && wearing("Leaf-bladed battleaxe", "Leaf-bladed spear", "Leaf-bladed sword"))
		{
			return true;
		}
		if (l.spell == Spell.MAGIC_DART)
		{
			return true;
		}
		return type == Type.RANGED && wearing("Broad arrows", "Broad bolts", "Amethyst broad bolts", "Seeking broad arrows");
	}

	private boolean ratBoneWeapon()
	{
		return wearing("Bone mace", "Bone shortbow", "Bone staff");
	}

	/** Whether the cape matches the god spell (normal, imbued or max cape). */
	private boolean godCape(Spell s)
	{
		String god = s == Spell.SARADOMIN_STRIKE ? "Saradomin" : s == Spell.CLAWS_OF_GUTHIX ? "Guthix" : "Zamorak";
		return wearing(god + " cape", "Imbued " + god.toLowerCase() + " cape", "Imbued " + god + " cape",
			god + " max cape", "Imbued " + god.toLowerCase() + " max cape", "Imbued " + god + " max cape");
	}

	/** A demonbane bonus (%) scaled by how vulnerable this demon is (Duke Sucellus 70%, Yama 120%, ...). */
	private int bane(int pct)
	{
		return pct * t.demonbaneVulnerability() / 100;
	}

	/** Demonbane spell with Mark of Darkness active, against a demon. */
	private boolean markOfDarkness()
	{
		return p.markOfDarkness && l.spell != null && l.spell.isDemonbane() && t.has("demon");
	}

	/** Whether this attack is a demonbane one (spell, Scorching bow, or a demonbane melee weapon). */
	private boolean usingDemonbane()
	{
		switch (type)
		{
			case MAGIC:
				return l.spell != null && l.spell.isDemonbane();
			case RANGED:
				return wearing("Scorching bow");
			default:
				return wearing("Silverlight", "Darklight", "Arclight", "Emberlight", "Bone claws", "Burning claws");
		}
	}

	private boolean corpbane()
	{
		if (weapon == null)
		{
			return false;
		}
		boolean stab = type == Type.STAB;
		if (fang() || wn.endsWith("halberd") || (wn.contains("spear") && !wn.equals("Blue Moon spear")))
		{
			return stab;
		}
		return type == Type.MAGIC;
	}

	/** Amulet of avarice against revenants. */
	private boolean avarice()
	{
		return wearing("Amulet of avarice") && t.name.startsWith("Revenant");
	}

	private boolean pickaxe()
	{
		return category.equals("Pickaxe");
	}

	private boolean ogreBow()
	{
		return wearing("Ogre bow", "Comp ogre bow");
	}

	/** Obligator's passive: charged, not on Smash, melee. */
	private boolean obligator()
	{
		return wn.equals("Obligator") && "Charged".equals(weapon.stats.version()) && melee()
			&& !"Smash".equals(l.style.name);
	}

	private boolean usingAbyssal()
	{
		return melee() && wearing("Abyssal bludgeon", "Abyssal dagger", "Abyssal whip", "Abyssal tentacle");
	}

	/** Vampyre-slaying weapon good enough for this vampyre tier (2 or 3). */
	private boolean vampyrebane(int tier)
	{
		if (type == Type.RANGED && wn.equals("Blisterwood stake"))
		{
			return true;
		}
		return (tier == 2 || melee()) && (wearing("Ivandis flail", "Blisterwood sickle", "Blisterwood flail", "Hallowed flail",
			"Sunspear") || (tier == 2 && wearing("Rod of Ivandis")));
	}

	/** Highest of the player's offensive bonuses (wiki calculator's getHighestOffensiveStyle). */
	private Type highestOffensive()
	{
		int[] v = {aStab, aSlash, aCrush, aRanged, aMagic};
		Type[] ty = {Type.STAB, Type.SLASH, Type.CRUSH, Type.RANGED, Type.MAGIC};
		int best = 0;
		for (int i = 1; i < v.length; i++)
		{
			if (v[i] > v[best])
			{
				best = i;
			}
		}
		return ty[best];
	}

	/** Araxxor's acidic / mirrorback araxytes die to a max hit from the right setup. */
	private boolean araxyteMaxHit()
	{
		if (!t.name.equals("Acidic Araxyte") && !t.name.equals("Mirrorback Araxyte"))
		{
			return false;
		}
		if (wn.equals("Noxious halberd"))
		{
			return true;
		}
		if (type == Type.RANGED && highestOffensive() == Type.RANGED && !ammoInvalid
			&& (wearing("Heavy ballista", "Light ballista") || category.equals("Crossbow")))
		{
			return true;
		}
		return type == Type.CRUSH && highestOffensive() == Type.CRUSH;
	}

	/** Monsters that always take your max hit in this combat style (wiki calculator list). */
	private boolean alwaysMax()
	{
		if (t.id == VOID_AUGMENTER_ID && aMagic < Math.max(aRanged, Math.max(aStab, Math.max(aSlash, aCrush))))
		{
			return false; // only when magic is your best attack bonus
		}
		return (type == Type.MAGIC && ALWAYS_MAX_MAGIC.contains(t.id)) || (type == Type.RANGED && ALWAYS_MAX_RANGED.contains(t.id))
			|| (melee() && ALWAYS_MAX_MELEE.contains(t.id))
			|| (t.id == XARTH_DOUSED_ID && (type == Type.CRUSH || (type == Type.RANGED && aRanged >= 22 && attackTypeLabel().contains("light"))));
	}

	/** Yama's Glyphic Attenuation phase. */
	private boolean glyphic()
	{
		return prayerScaled(t);
	}

	/** Whether damage goes up with your prayer bonus: Yama's Glyphic Attenuation phase. */
	static boolean prayerScaled(Target t)
	{
		return t.base.v != null && t.base.v.contains("Glyphic Attenuation");
	}

	/** Ranged weapons that hit harder with melee strength, not ranged strength. */
	static boolean strengthScaled(Gear weapon)
	{
		return weapon != null && (weapon.name().equals("Eclipse atlatl") || weapon.name().equals("Hunter's spear"));
	}

	/** Weapons that get strength from your defence bonuses. */
	static boolean defenceScaled(Gear weapon)
	{
		return weapon != null && (weapon.name().equals("Dinh's bulwark") || weapon.name().equals("Dinh's blazing bulwark"));
	}

	/** Yama's Glyphic Attenuation: damage scales with the player's prayer bonus. */
	private int glyphicFactor()
	{
		int bonus = (int) Math.floor(0.85 * prayerBonus);
		if (prayerBonus >= 20)
		{
			bonus += 7;
		}
		if (prayerBonus >= 30)
		{
			bonus += 10;
		}
		if (prayerBonus >= 40)
		{
			bonus += 15;
		}
		if (prayerBonus >= 50)
		{
			bonus += 15;
		}
		return 100 + bonus;
	}

	/** Min / max hit after the end-of-chain monster rules shared by every style. */
	private int[] finishMaxHit(int min, int max, boolean meleeStyle)
	{
		if (!meleeStyle && P2_WARDEN_IDS.contains(t.id))
		{
			// remaining accuracy after a third of the defence roll gives 15-40% damage (wiki calculator)
			long delta = Math.max(attackRoll() - defenceRoll() / 3, 0);
			int mod = (int) Math.max(15, Math.min(40, 15 + (25 * delta) / 42000));
			int newMin = max * mod / 100;
			int newMax = max * (mod + 20) / 100;
			min = newMin;
			max = newMax;
			note("Wardens (P2): " + mod + "-" + (mod + 20) + "% of normal damage");
		}
		if (t.name.equals("Respiratory system"))
		{
			min += max / 2;
		}
		if (glyphic())
		{
			int f = glyphicFactor();
			max = max * f / 100;
			note("Glyphic Attenuation: +" + (f - 100) + "% damage from your prayer bonus (" + prayerBonus + ")");
		}
		if (corpseSpell())
		{
			min = max * 2 / 5;
		}
		return new int[]{min, max};
	}

	/** Smoke staves (and the Twinflame staff), which boost standard spells. */
	private boolean smokeStaff()
	{
		return wearing("Smoke battlestaff", "Mystic smoke staff", "Twinflame staff");
	}

	// ---------------------------------------------------------------- equipment totals

	/** Whether the ammo slot's ranged bonuses count, and whether the weapon can fire at all. */
	private int ammoState()
	{
		if (weapon == null || weapon.stats.am == null || weapon.stats.am.length == 0)
		{
			return 1; // allowed, bonuses ignored
		}
		return fires(weapon, l.get(Slots.AMMO)) ? 2 : 0; // included, or invalid
	}

	/** Whether this weapon fires this ammo. */
	private static boolean fires(Gear weapon, Gear ammo)
	{
		if (ammo == null || weapon.stats.am == null)
		{
			return false;
		}
		for (int id : weapon.stats.am)
		{
			if (id == ammo.stats.id || id == ammo.displayId)
			{
				return true;
			}
		}
		return false;
	}

	/** Adds up the worn gear's bonuses (ammo only when the weapon fires it), filling the equipment totals. */
	private void sumEquipment()
	{
		int ammo = ammoState();
		// salamanders burn tar whichever style they use
		ammoInvalid = ammo == 0 && (type == Type.RANGED || category.equals("Salamander"));
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			Gear g = l.get(slot);
			if (g == null)
			{
				continue;
			}
			Equip e = g.stats;
			boolean rangedStats = slot != Slots.AMMO || ammo == 2;
			aStab += e.stab();
			aSlash += e.slash();
			aCrush += e.crush();
			aMagic += e.magic();
			if (rangedStats)
			{
				aRanged += e.ranged();
				rstr += e.rangedStr();
			}
			str += e.str();
			mdmg += e.magicDmg();
			prayerBonus += e.prayer();
		}
		if (l.loadedDart() != null)
		{
			rstr += l.loadedDart().stats.rangedStr();
		}
		if (wn.equals("Tumeken's shadow"))
		{
			int factor = t.isToa() ? 4 : 3;
			mdmg = Math.min(1000, mdmg * factor);
			aMagic *= factor;
			if (factor == 4)
			{
				note("Tumeken's shadow: x4 magic bonuses inside Tombs of Amascut");
			}
		}
		if (wn.equals("Keris partisan of amascut") && !t.isToa())
		{
			str -= 22;
			aStab -= 50;
		}
		if (defenceScaled(weapon))
		{
			int defences = 0;
			for (int slot = 0; slot < Slots.COUNT; slot++)
			{
				Gear g = l.get(slot);
				if (g != null)
				{
					defences += g.stats.defence(0) + g.stats.defence(1) + g.stats.defence(2) + g.stats.defence(4);
				}
			}
			int bonus = Math.max(0, (defences - 800) / 12 - 38);
			str += bonus;
			if (bonus > 0)
			{
				note(wn + ": +" + bonus + " strength from your defence bonuses");
			}
		}
		if (l.spell != null && l.spell.book == Spell.Book.ANCIENT)
		{
			int virtus = 0;
			for (int slot : new int[]{Slots.HEAD, Slots.BODY, Slots.LEGS})
			{
				Gear g = l.get(slot);
				if (g != null && g.name().contains("Virtus"))
				{
					virtus++;
				}
			}
			mdmg += 30 * virtus;
		}
		if (wearingAll("Void mage helm", "Elite void top", "Elite void robe", "Void knight gloves"))
		{
			mdmg += 50;
		}
		Gear cape = l.get(Slots.CAPE);
		if (cape != null && ammo == 2 && weapon != null
			&& (category.equals("Bow") || category.equals("Crossbow"))
			&& !wn.contains("ballista") && !wn.equals("Eclipse atlatl"))
		{
			String cn = cape.name();
			if (cn.equals("Dizana's max cape") || cn.equals("Blessed Dizana's quiver")
				|| (cn.equals("Dizana's quiver") && cape.stats.version().endsWith("Charged")))
			{
				aRanged += 10;
				rstr += 1;
				note("Dizana's quiver: +10 ranged accuracy, +1 ranged strength");
			}
		}
	}

	/** The attack bonus for the current attack type. */
	private int attackBonus()
	{
		switch (type)
		{
			case STAB:
				return aStab;
			case SLASH:
				return aSlash;
			case CRUSH:
				return aCrush;
			case RANGED:
				return aRanged;
			default:
				return aMagic;
		}
	}

	// ---------------------------------------------------------------- speed

	/** Ticks between attacks, after rapid stance and weapon-specific changes. */
	private int attackSpeed()
	{
		int speed = weapon == null || weapon.stats.sp <= 0 ? 4 : weapon.stats.sp;
		if (type == Type.RANGED && stance == Stance.RAPID)
		{
			speed -= 1;
		}
		else if (wn.equals("Obligator") && "Smash".equals(l.style.name))
		{
			speed = 3;
		}
		else if (l.style.isAutocast())
		{
			if (wn.equals("Harmonised Nightmare staff") && l.spell != null && l.spell.book == Spell.Book.STANDARD)
			{
				speed = 4;
			}
			else if (wn.equals("Twinflame staff"))
			{
				speed = 6;
			}
			else
			{
				speed = 5;
			}
		}
		if (t.id == 7223 && ratBoneWeapon())
		{
			speed = 1; // Scurrius's giant rats
		}
		return Math.max(1, speed);
	}

	// ---------------------------------------------------------------- defence roll

	/** Which of the monster's defences the attack rolls against (some specs hit a fixed style). */
	private Type defenceStyle()
	{
		if (spec)
		{
			if (wearing("Dragon claws", "Dragon dagger", "Dragon halberd", "Dragon longsword", "Dragon scimitar",
				"Crystal halberd", "Abyssal dagger", "Saradomin sword", "Arkan blade", "Ursine chainmace") || godsword())
			{
				return Type.SLASH;
			}
			if (wearing("Arclight", "Darklight", "Emberlight", "Dragon shortsword"))
			{
				return Type.STAB;
			}
			if (wearing("Voidwaker", "Saradomin's blessed sword"))
			{
				return Type.MAGIC;
			}
			if (wearing("Dragon mace", "Crimson kisten"))
			{
				return Type.CRUSH;
			}
		}
		return type;
	}

	/** What kind of damage the attack does, for the monster's resistances: the Voidwaker's special deals magic damage. */
	private Type damageType()
	{
		return spec && wearing("Voidwaker") ? Type.MAGIC : type;
	}

	/** "stab", "crush", "ranged (heavy)" and so on, as shown in the results. */
	private String attackTypeLabel()
	{
		Type ds = defenceStyle();
		if (ds != Type.RANGED)
		{
			return ds.name().toLowerCase();
		}
		switch (category.toLowerCase())
		{
			case "thrown":
				return "ranged (light)";
			case "crossbow":
			case "chinchompas":
				return "ranged (heavy)";
			case "salamander":
				return "ranged (mixed)";
			default:
				return "ranged (standard)";
		}
	}

	/** The monster's defence roll against this attack (defence or magic level, bonus, raid scaling). */
	private long defenceRoll()
	{
		Type ds = defenceStyle();
		int level = ds == Type.MAGIC && !MAGIC_USES_DEFENCE_IDS.contains(t.id) ? t.magicLevel : t.defence;
		int bonus;
		switch (ds)
		{
			case STAB:
				bonus = t.defBonus[0];
				break;
			case SLASH:
				bonus = t.defBonus[1];
				break;
			case CRUSH:
				bonus = t.defBonus[2];
				break;
			case MAGIC:
				bonus = t.defBonus[3];
				break;
			default:
				switch (category.toLowerCase())
				{
					case "thrown":
						bonus = t.defBonus[4];
						break;
					case "crossbow":
					case "chinchompas":
						bonus = t.defBonus[6];
						break;
					case "salamander":
						bonus = (t.defBonus[4] + t.defBonus[5] + t.defBonus[6]) / 3;
						break;
					default:
						bonus = t.defBonus[5];
						break;
				}
		}
		long roll = (long) (level + 9) * (bonus + 64);
		if (t.toaInvocation > 0)
		{
			roll = roll * (250 + t.toaInvocation) / 250;
		}
		return roll;
	}

	// ---------------------------------------------------------------- melee

	/** Melee attack roll: effective attack level times (attack bonus + 64), with all accuracy boosts. */
	private long meleeAttackRoll()
	{
		int eff = p.attack * p.meleeAccuracyPct / 100;
		eff += 8 + (stance == Stance.ACCURATE ? 3 : stance == Stance.CONTROLLED ? 1 : 0);
		if (meleeVoid())
		{
			eff = eff * 11 / 10;
			note("Void melee: +10% accuracy and damage");
		}
		long base = (long) eff * (attackBonus() + 64);
		long roll = base;

		if (avarice())
		{
			roll = roll * (p.forinthrySurge ? 27 : 24) / 20;
			note("Amulet of avarice vs revenants: +" + (p.forinthrySurge ? 35 : 20) + "%");
		}
		else if (wearing("Salve amulet (e)", "Salve amulet(ei)") && t.has("undead"))
		{
			roll = roll * 6 / 5;
			note("Salve amulet (e): +20% vs undead");
		}
		else if (wearing("Salve amulet", "Salve amulet(i)") && t.has("undead"))
		{
			roll = roll * 7 / 6;
			note("Salve amulet: +16.7% vs undead");
		}
		else if (blackMask() && onTask())
		{
			roll = roll * 7 / 6;
			note("Slayer helm on task: +16.7% melee");
		}
		if (tzhaarWeapon() && obsidian())
		{
			roll += base / 10;
			note("Obsidian armour + TzHaar weapon: +10%");
		}
		if (revWeaponBuff())
		{
			roll = roll * 3 / 2;
			note("Wilderness weapon: +50%");
		}
		if (t.has("demon"))
		{
			if (wearing("Arclight", "Emberlight"))
			{
				roll += roll * bane(70) / 100;
				note("Demonbane (Arclight/Emberlight): +70%");
			}
			if (wearing("Silverlight", "Darklight"))
			{
				roll += roll * bane(60) / 100;
				note("Demonbane (Darklight): +60%");
			}
			if (wearing("Bone claws", "Burning claws"))
			{
				roll += roll * bane(5) / 100;
			}
		}
		if (t.has("dragon"))
		{
			if (wearing("Dragon hunter lance"))
			{
				roll = roll * 6 / 5;
				note("Dragon hunter lance: +20% vs dragons");
			}
			else if (wearing("Dragon hunter wand"))
			{
				roll = roll * 7 / 4;
			}
		}
		if (wearing("Keris partisan of breaching") && t.has("kalphite"))
		{
			roll = roll * 133 / 100;
		}
		if (wearing("Keris partisan of the sun") && t.isToa() && t.healthNow() < t.fullHp / 4)
		{
			roll = roll * 5 / 4;
		}
		if (wearing("Blisterwood flail", "Blisterwood sickle") && isVampyre())
		{
			roll = roll * 105 / 100;
		}
		if (wearing("Hallowed flail", "Sunspear") && isVampyre())
		{
			roll = roll * 125 / 100;
		}
		if (silverWeapon() && wearing("Efaritay's aid") && isVampyre())
		{
			roll = roll * 23 / 20;
			note("Efaritay's aid + silver weapon: +15% accuracy vs vampyres");
		}
		if (wearing("Granite hammer") && t.has("golem"))
		{
			roll = roll * 13 / 10;
		}
		if (type == Type.CRUSH)
		{
			int inq = (wearing("Inquisitor's great helm") ? 1 : 0) + (wearing("Inquisitor's hauberk") ? 2 : 0)
				+ (wearing("Inquisitor's plateskirt") ? 2 : 0);
			if (inq > 0)
			{
				roll = roll * (200 + inq) / 200;
				note("Inquisitor's armour: crush bonus");
			}
		}
		if (spec)
		{
			if (godsword() || wearing("Ursine chainmace"))
			{
				roll *= 2;
			}
			else if (fang() || wearing("Arkan blade", "Granite hammer"))
			{
				roll = roll * 3 / 2;
			}
			else if (wearing("Elder maul", "Dragon mace", "Dragon shortsword", "Dragon scimitar", "Abyssal whip", "Abyssal dagger"))
			{
				roll = roll * 5 / 4;
			}
			else if (wearing("Dragon dagger"))
			{
				roll = roll * 23 / 20;
			}
			else if (wearing("Brine sabre", "Barrelchest anchor"))
			{
				roll *= 2;
			}
			else if (bloodMoonSet())
			{
				roll = roll * 5 / 4;
			}
		}
		return roll;
	}

	/** Melee {min, max} hit, with all strength and damage boosts. */
	private int[] meleeMaxHit()
	{
		int eff = p.strength * p.meleeStrengthPct / 100;
		if (wn.equals("Soulreaper axe") && !spec && p.soulreaperStacks > 0)
		{
			int stacks = Math.min(5, p.soulreaperStacks);
			eff += p.strength * stacks * 6 / 100;
			note("Soulreaper axe: " + stacks + " stacks (+" + (stacks * 6) + "% strength)");
		}
		eff += 8 + (stance == Stance.AGGRESSIVE ? 3 : stance == Stance.CONTROLLED ? 1 : 0);
		if (meleeVoid())
		{
			eff = eff * 11 / 10;
		}
		int baseMax = (eff * (str + 64) + 320) / 640;
		int min = 0;
		int max = baseMax;

		if (wearing("Crystal blessing"))
		{
			max = max * (40 + crystalPieces()) / 40;
			if (crystalPieces() > 0)
			{
				note("Crystal blessing + crystal armour: +" + (crystalPieces() * 5 / 2.0) + "% damage");
			}
		}
		if (avarice())
		{
			max = max * (p.forinthrySurge ? 27 : 24) / 20;
		}
		else if (wearing("Salve amulet (e)", "Salve amulet(ei)") && t.has("undead"))
		{
			max = max * 6 / 5;
		}
		else if (wearing("Salve amulet", "Salve amulet(i)") && t.has("undead"))
		{
			max = max * 7 / 6;
		}
		else if (blackMask() && onTask())
		{
			max = max * 7 / 6;
		}
		if (t.has("demon"))
		{
			if (wearing("Arclight", "Emberlight"))
			{
				max += max * bane(70) / 100;
			}
			if (wearing("Bone claws", "Burning claws"))
			{
				max += max * bane(5) / 100;
			}
		}
		if (tzhaarWeapon() && obsidian())
		{
			max += baseMax / 10;
		}
		if (t.has("dragon"))
		{
			if (wearing("Dragon hunter lance"))
			{
				max = max * 6 / 5;
			}
			if (wearing("Dragon hunter wand"))
			{
				max = max * 7 / 5;
			}
		}
		if (keris() && t.has("kalphite"))
		{
			int pct = wearing("Keris partisan of amascut") ? 15 : 33;
			max = max * (100 + pct) / 100;
			note("Keris: +" + pct + "% vs kalphites");
		}
		if (wearing("Barronite mace") && t.has("golem"))
		{
			max = max * 23 / 20;
		}
		if (wearing("Granite hammer") && t.has("golem"))
		{
			max = max * 13 / 10;
		}
		if (revWeaponBuff())
		{
			max = max * 3 / 2;
		}
		if (wearing("Silverlight", "Darklight", "Silverlight (dyed)") && t.has("demon"))
		{
			max += max * bane(60) / 100;
		}
		if (wearing("Leaf-bladed battleaxe") && t.has("leafy"))
		{
			max = max * 47 / 40;
		}
		if (wearing("Colossal blade"))
		{
			max += Math.min(t.size * 2, 10);
			note("Colossal blade: +" + Math.min(t.size * 2, 10) + " max hit (monster size)");
		}
		if (ratBoneWeapon() && t.has("rat"))
		{
			max += 10;
		}
		if (type == Type.CRUSH)
		{
			int inq = (wearing("Inquisitor's great helm") ? 1 : 0) + (wearing("Inquisitor's hauberk") ? 2 : 0)
				+ (wearing("Inquisitor's plateskirt") ? 2 : 0);
			if (inq > 0)
			{
				max = max * (200 + inq) / 200;
			}
		}
		if (fang())
		{
			int shrink = max * 3 / 20;
			min = shrink;
			if (!spec)
			{
				max -= shrink;
			}
			note("Osmumten's fang: rolls accuracy twice (stab)");
		}
		if (obligator() && t.size >= 2)
		{
			int bonus = t.size == 2 ? 20 : 40;
			max = max * (100 + bonus) / 100;
			note("Obligator: +" + bonus + "% damage on a size-" + t.size + " monster");
		}
		if (spec)
		{
			if (godsword())
			{
				max = max * 11 / 10;
			}
			if (wearing("Bandos godsword", "Saradomin sword"))
			{
				max = max * 11 / 10;
			}
			else if (wearing("Armadyl godsword", "Dragon shortsword", "Dragon longsword", "Saradomin's blessed sword"))
			{
				max = max * 5 / 4;
			}
			else if (wearing("Dragon mace", "Dragon warhammer", "Arkan blade"))
			{
				max = max * 3 / 2;
			}
			else if (wearing("Voidwaker"))
			{
				min = max / 2;
				max = max + min;
			}
			else if (wearing("Dragon halberd", "Crystal halberd"))
			{
				max = max * 11 / 10;
			}
			else if (wearing("Dragon dagger"))
			{
				max = max * 23 / 20;
			}
			else if (wearing("Abyssal dagger"))
			{
				max = max * 17 / 20;
			}
			else if (wearing("Barrelchest anchor"))
			{
				max = max * 110 / 100;
			}
			else if (bloodMoonSet())
			{
				max = max * 5 / 4;
			}
		}
		return finishMaxHit(min, max, true);
	}

	// ---------------------------------------------------------------- ranged

	/** Twisted bow scaling of an accuracy or damage value by the monster's magic (wiki formula). */
	private static int tbowScale(int current, int magic, boolean accuracy)
	{
		int factor = accuracy ? 10 : 14;
		int base = accuracy ? 140 : 250;
		int t2 = (3 * magic - factor) / 100;
		int inner = (3 * magic / 10) - (10 * factor);
		int t3 = inner * inner / 100;
		int bonus = Math.max(0, Math.min(base, base + t2 - t3));
		return (int) ((long) current * bonus / 100);
	}

	/** The magic value the Twisted bow scales with: the higher of magic level and magic attack, capped. */
	private int tbowMagic()
	{
		int cap = t.has("xerician") ? 350 : 250;
		return Math.min(cap, Math.max(t.magicLevel, t.magicAttack));
	}

	/** Ranged attack roll: effective ranged level times (ranged bonus + 64), with all accuracy boosts. */
	private long rangedAttackRoll()
	{
		int eff = p.ranged * p.rangedAccuracyPct / 100;
		if (stance == Stance.ACCURATE)
		{
			eff += 3;
		}
		eff += 8;
		if (rangedVoid())
		{
			eff = eff * 11 / 10;
			note("Void ranger: +10% accuracy");
		}
		long roll = (long) eff * (aRanged + 64);
		if (crystalBow())
		{
			int pieces = crystalPieces();
			roll = roll * (20 + pieces) / 20;
			if (pieces > 0)
			{
				note("Crystal armour + crystal bow: +" + (pieces * 5) + "% accuracy, +" + (pieces * 5 / 2.0) + "% damage");
			}
		}
		if (avarice())
		{
			roll = roll * (p.forinthrySurge ? 27 : 24) / 20;
			note("Amulet of avarice vs revenants: +" + (p.forinthrySurge ? 35 : 20) + "%");
		}
		else if (wearing("Salve amulet(ei)") && t.has("undead"))
		{
			roll = roll * 6 / 5;
			note("Salve amulet(ei): +20% vs undead");
		}
		else if (wearing("Salve amulet(i)") && t.has("undead"))
		{
			roll = roll * 7 / 6;
		}
		else if (imbuedBlackMask() && onTask())
		{
			roll = roll * 23 / 20;
			note("Slayer helm (i) on task: +15% ranged");
		}
		if (wn.equals("Twisted bow"))
		{
			roll = tbowScale((int) Math.min(Integer.MAX_VALUE, roll), tbowMagic(), true);
			if (P2_WARDEN_IDS.contains(t.id))
			{
				// the game applies the accuracy bonus twice here (since 2023-06-21)
				roll = tbowScale((int) Math.min(Integer.MAX_VALUE, roll), tbowMagic(), true);
			}
			note("Twisted bow: scales with the monster's magic (" + tbowMagic() + ")");
		}
		if (revWeaponBuff())
		{
			roll = roll * 3 / 2;
			note("Wilderness weapon: +50%");
		}
		if (wearing("Dragon hunter crossbow") && t.has("dragon"))
		{
			roll = roll * 13 / 10;
			note("Dragon hunter crossbow: +30% accuracy, +25% damage vs dragons");
		}
		if (wearing("Scorching bow") && t.has("demon"))
		{
			roll += roll * bane(30) / 100;
		}
		if (spec)
		{
			if (wearing("Zaryte crossbow", "Webweaver bow", "Armadyl crossbow") || blowpipe())
			{
				roll *= 2;
			}
			else if (msb())
			{
				roll = roll * 10 / 7;
			}
			else if (wearing("Heavy ballista", "Light ballista", "Dragon thrownaxe"))
			{
				roll = roll * 5 / 4;
			}
			else if (wearing("Tonalztics of Ralos"))
			{
				roll = roll * 3 / 2;
			}
		}
		return roll;
	}

	/** Ranged {min, max} hit, with all strength and damage boosts (and special weapons like holy water). */
	private int[] rangedMaxHit()
	{
		boolean strScaling = strengthScaled(weapon);
		int lvl = strScaling ? p.strength : p.ranged;

		if (wearing("Holy water"))
		{
			if (!t.has("demon"))
			{
				return new int[]{0, 0};
			}
			int hw = ((lvl + 10) * (64 + weapon.stats.rangedStr()) + 320) / 640;
			hw += hw * bane(60) / 100;
			if (t.name.equals("Nezikchened"))
			{
				hw += 5;
			}
			return new int[]{0, hw};
		}
		if (ogreBow())
		{
			// ogre bows ignore all other gear and bonuses
			Gear ammo = l.get(Slots.AMMO);
			int ammoStr = ammo == null ? 0 : ammo.stats.rangedStr();
			return new int[]{0, ((lvl + 10) * (ammoStr + 64) + 320) / 640};
		}

		if (spec && (msb() || wearing("Magic longbow", "Magic comp bow", "Seercull")))
		{
			Gear ammo = l.get(Slots.AMMO);
			int ammoStr = ammo == null ? 0 : ammo.stats.rangedStr();
			return new int[]{0, ((lvl + 10) * (ammoStr + 64) + 320) / 640};
		}

		int eff = lvl * p.rangedStrengthPct / 100; // (melee prayers do nothing for the atlatl either)
		if (stance == Stance.ACCURATE)
		{
			eff += 3;
		}
		eff += 8;
		if (eliteRangedVoid())
		{
			eff = eff * 9 / 8;
			note("Elite void ranger: +12.5% damage");
		}
		else if (rangedVoid())
		{
			eff = eff * 11 / 10;
		}
		int bonus = strScaling ? str : rstr;
		int max = (eff * (64 + bonus) + 320) / 640;
		int min = 0;

		if (crystalBow())
		{
			max = max * (40 + crystalPieces()) / 40;
		}

		boolean needRev = revWeaponBuff();
		boolean needDragonbane = wearing("Dragon hunter crossbow") && t.has("dragon");
		boolean needDemonbane = wearing("Scorching bow") && t.has("demon");
		if (avarice())
		{
			max = max * (p.forinthrySurge ? 27 : 24) / 20;
		}
		else if ((wearing("Salve amulet(ei)") || (strScaling && wearing("Salve amulet (e)"))) && t.has("undead"))
		{
			max = max * 6 / 5;
		}
		else if ((wearing("Salve amulet(i)") || (strScaling && wearing("Salve amulet"))) && t.has("undead"))
		{
			max = max * 7 / 6;
		}
		else if (strScaling && blackMask() && onTask())
		{
			max = max * 7 / 6;
		}
		else if (imbuedBlackMask() && onTask())
		{
			int num = 23;
			if (needRev)
			{
				needRev = false;
				num += 10;
			}
			if (needDragonbane)
			{
				needDragonbane = false;
				num += 5;
			}
			if (needDemonbane)
			{
				needDemonbane = false;
				num += 6;
			}
			max = max * num / 20;
		}
		if (wn.equals("Twisted bow"))
		{
			max = tbowScale(max, tbowMagic(), false);
		}
		if (needRev)
		{
			max = max * 3 / 2;
		}
		if (needDragonbane)
		{
			max = max * 5 / 4;
		}
		if (needDemonbane)
		{
			max += max * bane(30) / 100;
		}
		if (ratBoneWeapon() && t.has("rat"))
		{
			max += 10;
		}
		if (wearing("Tonalztics of Ralos"))
		{
			max -= max / 4;
		}
		if (spec)
		{
			if (blowpipe())
			{
				max = max * 3 / 2;
			}
			else if (wearing("Webweaver bow"))
			{
				max -= max * 6 / 10;
			}
			else if (wearing("Heavy ballista", "Light ballista"))
			{
				max = max * 5 / 4;
			}
			if (wearing("Dark bow"))
			{
				boolean dragonArrows = wearing("Dragon arrow", "Dragon fire arrow", "Seeking dragon arrow");
				min = dragonArrows ? 8 : 5;
				max = max * (dragonArrows ? 15 : 13) / 10;
			}
		}
		return finishMaxHit(min, max, false);
	}

	// ---------------------------------------------------------------- magic

	/** Whether this spell can be cast with the current weapon and on this monster. */
	private boolean spellAllowed(Spell s)
	{
		if (s == null)
		{
			return true;
		}
		if (s == Spell.MAGIC_DART && !wearing("Slayer's staff", "Slayer's staff (e)", "Staff of the Dead",
			"Toxic Staff of the Dead", "Staff of Light", "Staff of Balance"))
		{
			return false;
		}
		if (s == Spell.IBAN_BLAST && !(wn.startsWith("Iban's staff") && !"Broken".equals(weapon.stats.version())))
		{
			return false;
		}
		if (s.isDemonbane() && !t.has("demon"))
		{
			return false;
		}
		// god spells need a specific staff (as in the wiki calculator)
		if (s == Spell.SARADOMIN_STRIKE && !wearing("Saradomin staff", "Staff of Light"))
		{
			return false;
		}
		if (s == Spell.CLAWS_OF_GUTHIX && !wearing("Guthix staff", "Void knight mace", "Staff of Balance"))
		{
			return false;
		}
		if (s == Spell.FLAMES_OF_ZAMORAK && !wearing("Zamorak staff", "Staff of the Dead", "Toxic Staff of the Dead",
			"Thammaron's sceptre (a)", "Accursed sceptre (a)"))
		{
			return false;
		}
		return s != Spell.CRUMBLE_UNDEAD || t.has("undead");
	}

	/** Magic attack roll: effective magic level times (magic bonus + 64), with all accuracy boosts. */
	private long magicAttackRoll()
	{
		int eff = p.magic * p.magicAccuracyPct / 100;
		if (stance == Stance.ACCURATE)
		{
			eff += 2;
		}
		eff += 9;
		if (magicVoid())
		{
			eff = eff * 29 / 20;
			note("Void mage: +45% accuracy");
		}
		long base = (long) eff * (aMagic + 64);
		long roll = base;

		int additive = 0;
		boolean mask = false;
		if (avarice())
		{
			additive += p.forinthrySurge ? 35 : 20;
			note("Amulet of avarice vs revenants: +" + (p.forinthrySurge ? 35 : 20) + "%");
		}
		else if (wearing("Salve amulet(ei)") && t.has("undead"))
		{
			additive += 20;
			note("Salve amulet(ei): +20% vs undead");
		}
		else if (wearing("Salve amulet(i)") && t.has("undead"))
		{
			additive += 15;
		}
		else if (imbuedBlackMask() && onTask())
		{
			mask = true;
		}
		if (smokeStaff() && l.spell != null && l.spell.book == Spell.Book.STANDARD)
		{
			additive += 10;
			note(wn + ": +10% accuracy and damage (standard spells)");
		}
		if (additive != 0)
		{
			roll = roll * (100 + additive) / 100;
		}
		if (t.has("dragon"))
		{
			if (wearing("Dragon hunter crossbow"))
			{
				roll = roll * 13 / 10;
			}
			else if (wearing("Dragon hunter lance"))
			{
				roll = roll * 6 / 5;
			}
			else if (wearing("Dragon hunter wand"))
			{
				roll = roll * 7 / 4;
				note("Dragon hunter wand: +75% accuracy, +40% damage vs dragons");
			}
		}
		if (mask)
		{
			roll = roll * 23 / 20;
			note("Slayer helm (i) on task: +15% magic");
		}
		if (l.spell != null && l.spell.isDemonbane() && t.has("demon"))
		{
			int pct = p.markOfDarkness ? 40 : 20;
			if (wearing("Purging staff"))
			{
				pct *= 2;
			}
			pct = bane(pct);
			roll += roll * pct / 100;
			note("Demonbane spell" + (p.markOfDarkness ? " + Mark of Darkness" : "") + ": +" + pct + "% accuracy");
		}
		if (revWeaponBuff())
		{
			roll = roll * 3 / 2;
		}
		if (wearing("Tome of Water") && l.spell != null && "water".equals(l.spell.element))
		{
			roll = roll * 6 / 5;
			note("Tome of Water: +20% accuracy (water spells)");
		}
		if (spec)
		{
			if (wearing("Accursed sceptre", "Accursed sceptre (a)", "Volatile Nightmare staff"))
			{
				roll = roll * 3 / 2;
			}
			else if (wearing("Eye of Ayak"))
			{
				roll *= 2;
			}
			else if (wearing("Zorya's tome"))
			{
				roll = roll * 5 / 2;
			}
		}
		String element = l.spell == null ? null : l.spell.element;
		if (element != null && element.equals(t.weakness))
		{
			roll += base * t.weaknessPct / 100;
			note("Elemental weakness (" + element + "): +" + t.weaknessPct + "% accuracy and damage");
		}
		return roll;
	}

	/** Base max hit of a powered staff's built-in spell (tridents, sanguinesti, shadow, ...). */
	private int builtInMax()
	{
		int m = p.magic;
		switch (wn)
		{
			case "Starter staff":
				return 8;
			case "Trident of the Seas":
			case "Trident of the Seas (e)":
				return Math.max(1, m / 3 - 5);
			case "Thammaron's sceptre":
				return Math.max(1, m / 3 - 8);
			case "Accursed sceptre":
				return Math.max(1, m / 3 - 6);
			case "Trident of the Swamp":
			case "Trident of the Swamp (e)":
			case "Dawnbringer":
				return Math.max(1, m / 3 - 2);
			case "Sanguinesti staff":
			case "Holy sanguinesti staff":
				return Math.max(1, m / 3);
			case "Tumeken's shadow":
				return Math.max(1, m / 3 + 1);
			case "Eye of Ayak":
				return Math.max(1, m / 3 - 6);
			case "Zorya's tome":
				return Math.max(1, m / 3 - 10);
			case "Warped sceptre":
				return Math.max(1, (8 * m + 96) / 37);
			case "Bone staff":
				return Math.max(1, m / 3 - 5) + 10;
			case "Swamp lizard":
				return (m * (56 + 64) + 320) / 640;
			case "Orange salamander":
				return (m * (59 + 64) + 320) / 640;
			case "Red salamander":
				return (m * (77 + 64) + 320) / 640;
			case "Black salamander":
				return (m * (92 + 64) + 320) / 640;
			case "Tecu salamander":
				return (m * (104 + 64) + 320) / 640;
			case "Crystal staff (basic)":
			case "Corrupted staff (basic)":
				return 23;
			case "Crystal staff (attuned)":
			case "Corrupted staff (attuned)":
				return 31;
			case "Crystal staff (perfected)":
			case "Corrupted staff (perfected)":
				return 39;
			default:
				break;
		}
		if (spec && wn.equals("Accursed sceptre (a)"))
		{
			return Math.max(1, m / 3 - 6);
		}
		if (spec && wn.equals("Eldritch Nightmare staff"))
		{
			return Math.max(1, Math.min(44, (99 + 44 * m) / 99));
		}
		if (spec && wn.equals("Volatile Nightmare staff"))
		{
			return Math.max(1, Math.min(58, (99 + 58 * m) / 99));
		}
		return 0;
	}

	/** Elemental spell upgrade from the raid fragments, for this element. */
	private boolean fragment(String element)
	{
		if (element == null)
		{
			return false;
		}
		switch (element)
		{
			case "air":
				return p.fragmentWind;
			case "water":
				return p.fragmentWater;
			case "earth":
				return p.fragmentEarth;
			case "fire":
				return p.fragmentFire;
			default:
				return false;
		}
	}

	/** Magic {min, max} hit: the spell's or staff's base, then magic damage and other boosts. */
	private int[] magicMaxHit()
	{
		Spell spell = l.spell;
		int max;
		if (spell != null)
		{
			if (spell == Spell.MAGIC_DART)
			{
				max = wearing("Slayer's staff (e)") && onTask() ? 13 + p.magic / 6 : 10 + p.magic / 10;
			}
			else
			{
				max = spell.maxHit(p.baseMagic);
				if (fragment(spell.element))
				{
					max += 2;
					note("Fragment (" + spell.element + " spells): +2 max hit");
				}
			}
		}
		else
		{
			max = builtInMax();
		}
		if (max == 0)
		{
			return new int[]{0, 0};
		}
		if (wearing("Chaos gauntlets") && spell != null && spell.displayName.contains("Bolt"))
		{
			max += 3;
		}
		if (p.charge && spell != null && spell.isGodSpell() && godCape(spell))
		{
			max += 10;
			note("Charge + god cape: +10 max hit");
		}
		if (spell != null && spell.element != null)
		{
			String amulet = "Amulet of " + spell.element;
			if (wearing("Elemental amulet", amulet))
			{
				max += 2;
			}
		}
		int baseMax = max;
		int dmgBonus = mdmg;
		if (smokeStaff() && spell != null && spell.book == Spell.Book.STANDARD)
		{
			dmgBonus += 100;
		}
		boolean mask = false;
		if (wearing("Salve amulet(ei)") && t.has("undead"))
		{
			dmgBonus += 200;
		}
		else if (wearing("Salve amulet(i)") && t.has("undead"))
		{
			dmgBonus += 150;
		}
		else if (avarice())
		{
			dmgBonus += p.forinthrySurge ? 350 : 200;
		}
		else if (imbuedBlackMask() && onTask())
		{
			mask = true;
		}
		dmgBonus += p.magicDamagePrayer;
		max += max * dmgBonus / 1000;
		if (mask)
		{
			max = max * 23 / 20;
		}
		if (wn.equals("Dawnbringer"))
		{
			max = Math.max(2, max / 2);
		}
		if (t.has("dragon"))
		{
			if (wearing("Dragon hunter lance"))
			{
				max = max * 6 / 5;
			}
			else if (wearing("Dragon hunter wand"))
			{
				max = max * 7 / 5;
			}
			else if (wearing("Dragon hunter crossbow"))
			{
				max = max * 5 / 4;
			}
		}
		if (revWeaponBuff())
		{
			max = max * 3 / 2;
		}
		if (spec)
		{
			if (wearing("Accursed sceptre", "Accursed sceptre (a)"))
			{
				max = max * 3 / 2;
			}
			else if (wearing("Eye of Ayak"))
			{
				max = max * 13 / 10;
			}
			else if (wearing("Zorya's tome"))
			{
				max = max * 160 / 100;
			}
		}
		if (spell != null && spell.element != null && spell.element.equals(t.weakness))
		{
			max += baseMax * t.weaknessPct / 100;
		}
		// sunfire runes: fire spells hit at least 10% of the max (worked out before the tome bonus)
		int min = 0;
		if (p.sunfireRunes && spell != null && "fire".equals(spell.element))
		{
			min = max / 10;
			note("Sunfire runes: minimum hit " + min);
		}
		Gear shield = l.get(Slots.SHIELD);
		if (spell != null && spell.element != null && shield != null && "Charged".equals(shield.stats.version()))
		{
			String tome = shield.name();
			if ((tome.equals("Tome of Fire") && spell.element.equals("fire"))
				|| (tome.equals("Tome of Water") && spell.element.equals("water"))
				|| (tome.equals("Tome of Earth") && spell.element.equals("earth")))
			{
				max = max * 11 / 10;
				note(tome + ": +10% damage");
			}
		}
		return finishMaxHit(min, max, false);
	}

	// ---------------------------------------------------------------- accuracy

	/** The standard OSRS hit chance from an attack roll and a defence roll. */
	static double normalAccuracy(long atk, long def)
	{
		if (atk < 0)
		{
			atk = Math.min(0, atk + 2);
		}
		if (def < 0)
		{
			def = Math.min(0, def + 2);
		}
		if (atk >= 0 && def >= 0)
		{
			return atk > def ? 1 - (def + 2.0) / (2.0 * (atk + 1)) : atk / (2.0 * (def + 1));
		}
		if (atk >= 0)
		{
			return 1 - 1.0 / (-def + 1) / (atk + 1);
		}
		if (def >= 0)
		{
			return 0;
		}
		long a = -def, d = -atk;
		return a > d ? 1 - (d + 2.0) / (2.0 * (a + 1)) : a / (2.0 * (d + 1));
	}

	/** Osmumten's fang: two attack rolls against one defence roll, the higher attack roll kept (as in the wiki calculator). */
	static double fangAccuracy(long atk, long def)
	{
		if (atk < 0 || def < 0)
		{
			return normalAccuracy(atk, def);
		}
		double a = atk, d = def;
		return atk > def
			? 1 - (d + 2) * (2 * d + 3) / (a + 1) / (a + 1) / 6
			: a * (4 * a + 5) / 6 / (a + 1) / (d + 1);
	}

	/** The attack roll for the current combat style. */
	private long attackRoll()
	{
		switch (type)
		{
			case RANGED:
				// Royal Titans take 6x ranged accuracy while you're out of melee range
				return (t.id == 12596 || t.id == 14147) && t.phase("Out of Melee Range") ? rangedAttackRoll() * 6 : rangedAttackRoll();
			case MAGIC:
				return magicAttackRoll();
			default:
				return meleeAttackRoll();
		}
	}

	/** Chance to hit from the attack and defence rolls, with monster-specific exceptions (always-hit phases, ...). */
	private double hitChance(long atk, long def)
	{
		if (GUARANTEED_ACCURACY_IDS.contains(t.id) || P2_WARDEN_IDS.contains(t.id) || spec && firstHitSpec(wn))
		{
			return 1.0;
		}
		if (VERZIK_P1_IDS.contains(t.id) && wearing("Dawnbringer"))
		{
			return 1.0;
		}
		if (t.id == 7223)
		{
			return 1.0; // Scurrius's giant rats
		}
		if (t.name.equals("Tormented Demon") && !t.phase("Shielded"))
		{
			return 1.0;
		}
		if (t.id == 14707 && !t.phase("Normal"))
		{
			return 1.0; // Doom of Mokhaiotl while shielded / burrowing
		}
		if (t.id == 16640 && t.phase("Stunned") && melee())
		{
			return 1.0; // Bork stunned
		}
		if (TITAN_ELEMENTAL_IDS.contains(t.id) && type == Type.MAGIC)
		{
			double a = Math.min(1.0, Math.max(0, aMagic) / 100.0 + 0.3);
			return magicVoid() ? Math.min(1.0, a * 1.45) : a;
		}
		if (t.name.equals("Eclipse Moon") && "Clone".equals(t.base.v) && melee())
		{
			return 1.0;
		}
		if (alwaysMax() || araxyteMaxHit())
		{
			return 1.0;
		}
		if (spec && wearing("Voidwaker", "Dawnbringer"))
		{
			return 1.0;
		}
		if (spec && (wearing("Seercull", "Magic longbow", "Magic comp bow")))
		{
			return 1.0;
		}
		double h = rolledAccuracy(atk, def);
		if (type == Type.MAGIC && wearing("Brimstone ring"))
		{
			h = 0.75 * h + 0.25 * rolledAccuracy(atk, def * 9 / 10);
		}
		return h;
	}

	/** Chance to hit from the two rolls, with the gear that re-rolls accuracy and the freeze thresholds. */
	private double rolledAccuracy(long atk, long def)
	{
		double h = normalAccuracy(atk, def);
		if (fang() && type == Type.STAB)
		{
			// inside Tombs of Amascut both rolls are made again; elsewhere only the attack roll is
			h = t.isToa() ? 1 - (1 - h) * (1 - h) : fangAccuracy(atk, def);
		}
		if (type == Type.MAGIC && wearing("Confliction gauntlets") && weapon != null && !weapon.stats.twoHanded())
		{
			double dbl = fangAccuracy(atk, def);
			h = dbl / (1 + dbl - h);
			note("Confliction gauntlets: re-roll missed accuracy");
		}
		int threshold = freezeThreshold();
		if (threshold > 0)
		{
			double level = p.baseMagic + 9;
			h = Math.max(0, Math.min(1, (atk - level * 64 + 1) / (level * threshold)));
			note("Freezing spells land by your own magic bonus here (always at +" + threshold + ")");
		}
		return h;
	}

	/** Water on one of Xarth's corpses, or fire on a doused one: it lands like a freezing spell and does at least 40% of its max hit. */
	private boolean corpseSpell()
	{
		return type == Type.MAGIC && l.spell != null && ((t.id == XARTH_CORPSE_ID && "water".equals(l.spell.element))
			|| (t.id == XARTH_DOUSED_ID && "fire".equals(l.spell.element)));
	}

	/** The magic attack bonus at which this freezing spell always lands on this monster, or 0 when that rule doesn't apply. */
	private int freezeThreshold()
	{
		if (type != Type.MAGIC || l.spell == null)
		{
			return 0;
		}
		if (corpseSpell() || ((t.id == XARTH_CORPSE_ID || t.id == XARTH_DOUSED_ID) && l.spell.freezes()))
		{
			return 75;
		}
		return FREEZE_THRESHOLD_IDS.contains(t.id) && l.spell.freezes() ? 140 : 0;
	}

	// ---------------------------------------------------------------- immunity

	/** Any tier of vampyre. */
	private boolean isVampyre()
	{
		return t.has("vampyre1") || t.has("vampyre2") || t.has("vampyre3");
	}

	/** Whether this monster can't be damaged by this attack at all (style or weapon immunity). */
	private boolean immune()
	{
		if (melee() && MELEE_IMMUNE_IDS.contains(t.id))
		{
			return !(t.name.equals("Zulrah") && category.equals("Polearm"));
		}
		Type damage = damageType();
		if (damage == Type.MAGIC && magicImmune())
		{
			return true;
		}
		if (type == Type.MAGIC && l.spell != null && l.spell.book == Spell.Book.ANCIENT && t.name.equals("Archive Guardian"))
		{
			return true;
		}
		if (type == Type.RANGED && (TEKTON_IDS.contains(t.id) || DUSK_IDS.contains(t.id) || GLOWING_CRYSTAL_IDS.contains(t.id)
			|| CYCLOPES_IDS.contains(t.id)))
		{
			return true;
		}
		if (melee() && AVIANSIE_IDS.contains(t.id) && !category.equals("Salamander") && !category.equals("Polearm"))
		{
			return true;
		}
		if (GUARDIAN_IDS.contains(t.id) && !(melee() && pickaxe()))
		{
			return true;
		}
		if (ruledOut())
		{
			return true;
		}
		if (t.id == 14707 && t.phase("Shielded") && !usingDemonbane())
		{
			return true; // Doom of Mokhaiotl's shield only breaks to demonbane
		}
		if (t.has("flying") && melee())
		{
			if (t.name.equals("Vespula"))
			{
				return true;
			}
			return !(category.equals("Polearm") || category.equals("Salamander"));
		}
		if (t.has("vampyre3") && !vampyrebane(3))
		{
			return true;
		}
		if (t.has("vampyre2") && !vampyrebane(2) && !wearing("Efaritay's aid") && !silverWeapon())
		{
			return true;
		}
		if (t.has("leafy") && !leafBladed())
		{
			return true;
		}
		return !t.has("rat") && ratBoneWeapon();
	}

	/** Whether the wiki's page for this monster rules this attack out (scripts/monster_rules.json). */
	private boolean ruledOut()
	{
		return (t.base.on != null && Arrays.stream(t.base.on).noneMatch(this::isA)) || (t.base.no != null && Arrays.stream(t.base.no).anyMatch(this::isA));
	}

	/**
	 * Whether this is one of the kinds of attack the rules name: by the damage it does ("melee"), the style it's used with
	 * ("melee attack"), or a weapon, ammo or spell.
	 */
	private boolean isA(String kind)
	{
		if (type == Type.MAGIC && l.spell != null)
		{
			return spellIs(kind, l.spell);
		}
		Gear ammo = type == Type.RANGED ? l.get(Slots.AMMO) : null;
		switch (kind)
		{
			case "melee":
				return damageType().melee();
			case "ranged":
			case "ranged attack":
				return type == Type.RANGED;
			case "magic":
				return damageType() == Type.MAGIC;
			case "melee attack":
				return melee();
			case "magic attack":
				return type == Type.MAGIC;
			case "stab":
				return type == Type.STAB;
			case "slash":
				return type == Type.SLASH;
			case "crush":
				return type == Type.CRUSH;
			case "halberd":
				return melee() && category.equals("Polearm");
			case "fire arrow":
				return ammo != null && ammo.name().endsWith(" fire arrow");
			case "karambwan poison":
				return melee() && weapon != null && kind.equalsIgnoreCase(weapon.stats.version());
			default:
				return wn.equals(kind) || (ammo != null && ammo.name().equals(kind));
		}
	}

	/** {@link #isA} for an attack with this spell. */
	private static boolean spellIs(String kind, Spell s)
	{
		switch (kind)
		{
			case "magic":
			case "magic attack":
			case "spell":
				return true;
			case "standard spell":
				return s.book == Spell.Book.STANDARD;
			case "strike spell":
				return s.element != null && s.displayName.endsWith(" Strike");
			default:
				return kind.equals(s.displayName) || kind.equals(s.element + " spell");
		}
	}

	/** Whether this spell can hurt this monster: some only take damage from one kind (OSRS Wiki). */
	static boolean spellHurts(Target t, Spell s)
	{
		return (t.base.on == null || Arrays.stream(t.base.on).anyMatch(k -> spellIs(k, s))) && (t.base.no == null || Arrays.stream(t.base.no).noneMatch(k -> spellIs(k, s)));
	}

	/** Dusk and the Warriors' Guild cyclopes take no magic damage. */
	private boolean magicImmune()
	{
		return DUSK_IDS.contains(t.id) || CYCLOPES_IDS.contains(t.id);
	}

	// ---------------------------------------------------------------- distribution

	/** Works out the whole result: rolls, hit chance, max hit, the hitsplat distributions, then DPS. */
	private Eval run()
	{
		for (int slot = 0; slot < Slots.COUNT; slot++)
		{
			Gear g = l.get(slot);
			if (g != null && g.stats.fromRuneLite)
			{
				note(g.displayName + ": new item, stats only (effects not included until the data is updated)");
			}
		}
		// effects the wiki calculator doesn't model either: say so rather than stay silent
		if (wearingAll("Blue Moon helm", "Blue Moon chestplate", "Blue Moon tassets", "Blue Moon spear"))
		{
			note("Blue Moon set effect isn't included (the wiki calculator doesn't model it either)");
		}
		if (wearingAll("Eclipse Moon helm", "Eclipse Moon chestplate", "Eclipse Moon tassets", "Eclipse atlatl"))
		{
			note("Eclipse Moon set effect isn't included (the wiki calculator doesn't model it either)");
		}
		if (wearing("Aquanite hopper"))
		{
			note("Aquanite hopper's passive effect isn't included (the wiki calculator doesn't model it either)");
		}
		if (wearing("Ring of recoil", "Ring of suffering", "Ring of suffering (i)", "Echo boots"))
		{
			note("Recoil damage isn't counted");
		}
		if (type == Type.MAGIC && !spellAllowed(l.spell))
		{
			return new Eval(0, 0, 0, 0, attackSpeed(), notes == null ? Collections.emptyList() : notes);
		}
		if (ammoInvalid)
		{
			return new Eval(0, 0, 0, 0, attackSpeed(), notes == null ? Collections.emptyList() : notes);
		}
		long atk = attackRoll();
		long def = defenceRoll();
		boolean maggotPunish = t.id == 15742 && t.phase("Melee Punish") && type == Type.CRUSH;
		double acc = hitChance(atk, maggotPunish ? def * 15 / 100 : def);
		if (maggotPunish)
		{
			note("Maggot King (Melee Punish): his defence drops to 15% and crush hits deal 50% more");
		}
		int[] mm = type == Type.RANGED ? rangedMaxHit() : type == Type.MAGIC ? magicMaxHit() : meleeMaxHit();
		int most = t.base.mx > 0 ? t.base.mx : Integer.MAX_VALUE;
		int min = Math.min(most, Math.max(0, mm[0]));
		int max = Math.min(most, Math.max(min, mm[1]));
		double speed = attackSpeed();

		if (max == 0 || immune())
		{
			if (max > 0)
			{
				note("This monster is immune to this attack");
			}
			return new Eval(0, 0, acc, 0, speed, notes == null ? Collections.emptyList() : notes);
		}

		List<HitDist> splats;
		List<Way> ways = null;
		if (ONE_HIT_IDS.contains(t.id))
		{
			splats = new ArrayList<>(Collections.singletonList(HitDist.single(1.0, t.hp)));
		}
		else if (t.name.equals("Salarin the twisted"))
		{
			// Strikes always do the max hit of your best Bolt spell to him, which only elemental amulets add to
			int fixed = Math.max(l.spell.maxHit(p.baseMagic), p.baseMagic < Spell.WIND_BOLT.level ? 0 : Spell.WIND_BOLT.maxHit(p.baseMagic))
				+ (wearing("Elemental amulet", "Amulet of " + l.spell.element) ? 2 : 0);
			splats = new ArrayList<>(Collections.singletonList(HitDist.single(acc, fixed)));
			note("Every hit does " + fixed + " to him");
		}
		else if (t.name.equals("Respiratory system") && usingDemonbane())
		{
			splats = new ArrayList<>(Collections.singletonList(HitDist.single(acc, t.hp)));
		}
		else if (araxyteMaxHit())
		{
			splats = new ArrayList<>(Collections.singletonList(HitDist.single(1.0, max)));
			note("This monster always takes your max hit");
		}
		else
		{
			ways = linkedHits(acc, min, max);
			if (ways != null)
			{
				splats = Collections.singletonList(linkedDamage(firstHitAlwaysLands() ? landed(ways) : ways, h -> afterEffects(h, max)));
			}
			else
			{
				// his lowered defence only helps the first hit of a weapon that hits more than once
				double restAcc = maggotPunish ? hitChance(atk, def) : acc;
				splats = buildSplats(acc, restAcc, min, max, atk);
				splats = phaseSplats(splats, maggotPunish);
				splats = twinflameSecondHit() ? Collections.singletonList(linkedDamage(withSecondHit(splats.get(0)), this::afterTarget))
					: applyTargetEffects(splats);
			}
			if (alwaysMax())
			{
				int top = 0;
				for (HitDist h : splats)
				{
					top += h.max();
				}
				HitDist always = HitDist.single(1.0, top);
				if (wearing("Sanguinesti staff", "Holy sanguinesti staff"))
				{
					// the staff's +8 still only comes up one time in five
					always = HitDist.mix(new double[]{0.8, 0.2}, HitDist.single(1.0, top - 8), always);
				}
				splats = new ArrayList<>(Collections.singletonList(always));
				note("This monster always takes your max hit");
			}
		}

		double expected = 0;
		int maxHit = 0;
		double[] damage = null;
		if (secondNeedsFirst && splats.size() == 2)
		{
			// when the first hit misses, so does the second (a miss still does 1 damage to the Hueycoatl's tail)
			damage = splats.get(0).followedBy(splats.get(1), afterEffects(HitDist.missed(0), max));
			for (int i = 0; i < damage.length; i++)
			{
				expected += i * damage[i];
			}
			maxHit = splats.get(0).max() + splats.get(1).max();
		}
		else
		{
			for (HitDist h : splats)
			{
				expected += h.expected();
				maxHit += h.max();
			}
		}

		if (tdUnshieldedBonus())
		{
			speed -= 1;
		}
		if (spec && wn.equals("Eye of Ayak"))
		{
			speed = 5; // the special attack is slower than the staff's normal casts
		}
		if (t.id == 16677 && t.phase("Phase 4 Explosions - With Speed-Up"))
		{
			speed = 2; // whatever the weapon
		}
		else if (bloodMoonSet() && melee())
		{
			double proc = spec ? 1 - (1 - acc) * (1 - acc) : acc / 3 + acc * acc * 2 / 9;
			speed -= proc;
			note("Blood Moon set: chance for a faster next attack");
		}
		double dps = expected / (speed * SECONDS_PER_TICK);
		Eval result = new Eval(dps, expected, acc, maxHit, speed, notes == null ? Collections.emptyList() : notes);
		result.attackType = attackTypeLabel();
		if (notes != null)
		{
			result.damagePmf = damage != null ? damage : totalDamage(splats);
		}
		return result;
	}

	/**
	 * The hitsplats one attack makes (most weapons one, claws and multi-hit specs several), before target effects.
	 * @param acc     chance the (first) hit lands
	 * @param restAcc chance the later hits of a multi-hit weapon land (the same, except in the Maggot King's punish phase)
	 */
	private List<HitDist> buildSplats(double acc, double restAcc, int min, int max, long atk)
	{
		HitDist std = HitDist.linear(acc, min, max);
		List<HitDist> splats = new ArrayList<>();
		splats.add(std);
		secondNeedsFirst = false;

		if (type == Type.RANGED && wearing("Tonalztics of Ralos") && weapon != null && "Charged".equals(weapon.stats.version()))
		{
			splats.add(spec ? HitDist.linear(secondRalosHit(acc), min, max) : std);
		}
		if (type == Type.RANGED && wearing("Dark bow"))
		{
			splats.clear();
			HitDist one = std;
			if (spec)
			{
				final int lo = min;
				one = std.map(d -> Math.max(lo, Math.min(48, d)), false);
			}
			splats.add(one);
			splats.add(one);
		}
		if (spec && wearing("Sunspear"))
		{
			splats.clear();
			splats.add(HitDist.single(acc, max * 7 / 10 + 1)); // the same hit every time
		}
		if (spec && wearing("Crimson kisten"))
		{
			splats.clear();
			splats.add(kistenSpec(acc, max));
		}
		if (spec && wearing("Dragon halberd", "Crystal halberd") && t.size > 1)
		{
			double acc2 = hitChance(atk * 3 / 4, defenceRoll());
			splats.add(HitDist.linear(acc2, min, max));
		}
		if (spec && (wearing("Dragon dagger", "Dragon knife", "Rosewood blowpipe") || msb()))
		{
			splats.clear();
			splats.add(std);
			splats.add(std);
		}
		if (spec && wearing("Webweaver bow"))
		{
			splats.clear();
			for (int i = 0; i < 4; i++)
			{
				splats.add(std);
			}
		}
		if (spec && wearing("Abyssal dagger"))
		{
			// one roll for both hits
			splats.add(HitDist.linear(1.0, min, max));
			secondNeedsFirst = true;
		}
		if (spec && wearing("Saradomin sword") && !magicImmune())
		{
			splats.add(HitDist.linear(1.0, 1, 16));
			secondNeedsFirst = true;
		}
		if (spec && wearing("Granite hammer"))
		{
			splats.replaceAll(h -> h.map(d -> d + 5, false));
		}
		if (melee() && wearingAll("Verac's helm", "Verac's brassard", "Verac's plateskirt", "Verac's flail"))
		{
			splats.set(0, HitDist.mix(new double[]{0.75, 0.25}, std, HitDist.linear(1.0, 1, max + 1)));
			note("Verac's set: 25% chance to ignore defence");
		}
		if (melee() && scythe())
		{
			splats.clear();
			int hits = Math.min(Math.max(t.size, 1), 3);
			for (int i = 0; i < hits; i++)
			{
				splats.add(HitDist.linear(i == 0 ? acc : restAcc, min, Math.max(min, max >> i)));
			}
			note("Scythe: " + hits + " hit" + (hits > 1 ? "s" : "") + " on a size-" + t.size + " monster");
		}
		if (melee() && wearing("Dual macuahuitl"))
		{
			splats.clear();
			int first = max / 2;
			int second = max - first;
			splats.add(HitDist.linear(acc, min, Math.max(min, first)));
			splats.add(HitDist.linear(restAcc, min, Math.max(min, second)));
			// the second hit needs the first to land, except with the special attack
			secondNeedsFirst = !(spec && bloodMoonSet());
		}
		if (melee() && TWO_HIT_WEAPONS.contains(wn))
		{
			splats.clear();
			int first = max / 2;
			splats.add(HitDist.linear(acc, min, Math.max(min, first)));
			splats.add(HitDist.linear(restAcc, min, Math.max(min, max - first)));
		}
		if (melee() && keris() && t.has("kalphite"))
		{
			splats.set(0, HitDist.mix(new double[]{50.0 / 51, 1.0 / 51}, std, std.map(d -> d * 3, false)));
		}
		return hitEffects(splats, std, max);
	}

	/** What your gear and spell add to each hit, whichever weapon made it. */
	private List<HitDist> hitEffects(List<HitDist> splats, HitDist std, int max)
	{
		if (obligator())
		{
			// re-rolls a hit up to 1-3 extra times, keeping the highest (more re-rolls vs low crush defence)
			int rerolls = 2 + (t.defBonus[0] > t.defBonus[2] ? 1 : 0) + (t.defBonus[1] > t.defBonus[2] ? 1 : 0);
			final int top = max;
			for (int i = 1; i < rerolls; i++)
			{
				splats.replaceAll(h -> h.linearLimit(top, 0, true, true));
			}
		}
		if (melee() && wearing("Gadderhammer") && t.has("shade"))
		{
			splats.set(0, HitDist.mix(new double[]{0.95, 0.05}, std.map(d -> d * 5 / 4, false), std.map(d -> d * 2, false)));
			note("Gadderhammer vs shades: +25% damage (5% chance of double)");
		}
		if (melee() && GUARDIAN_IDS.contains(t.id) && pickaxe())
		{
			int pick;
			switch (wn)
			{
				case "Bronze pickaxe":
				case "Iron pickaxe":
					pick = 1;
					break;
				case "Steel pickaxe":
					pick = 6;
					break;
				case "Black pickaxe":
					pick = 11;
					break;
				case "Mithril pickaxe":
					pick = 21;
					break;
				case "Adamant pickaxe":
					pick = 31;
					break;
				case "Rune pickaxe":
				case "Gilded pickaxe":
					pick = 41;
					break;
				default:
					pick = 61;
					break;
			}
			final int num = 50 + p.mining + pick;
			splats.replaceAll(h -> h.map(d -> d * num / 150, false));
			note("Guardians: pickaxe damage scales with Mining (" + p.mining + ")");
		}
		if (wearing("Sanguinesti staff", "Holy sanguinesti staff"))
		{
			splats.replaceAll(h -> HitDist.mix(new double[]{0.8, 0.2}, h, h.map(d -> d + 8, true)));
		}
		if (type == Type.MAGIC && markOfDarkness())
		{
			// added to each hit after the max hit is worked out, as in the wiki calculator
			int pct = wearing("Purging staff") ? 50 : 25;
			int vuln = t.demonbaneVulnerability();
			splats.replaceAll(h -> h.map(d -> d + (d * pct / 100) * vuln / 100, false));
			note("Mark of Darkness: +" + pct * vuln / 100 + "% demonbane damage");
		}
		if (type == Type.MAGIC && wearingAll("Ahrim's staff", "Ahrim's hood", "Ahrim's robetop", "Ahrim's robeskirt",
			"Amulet of the Damned"))
		{
			splats.replaceAll(h -> HitDist.mix(new double[]{0.75, 0.25}, h, h.map(d -> d * 13 / 10, false)));
		}
		if (tdUnshieldedBonus())
		{
			int speed = attackSpeed();
			int bonus = Math.max(0, speed * speed - 16);
			if (bonus > 0)
			{
				splats.replaceAll(h -> h.map(d -> d + bonus, true));
				note("Tormented Demon (unshielded): +" + bonus + " damage per hit, next attack 1 tick sooner");
			}
		}
		if (melee() && wearing("Berserker necklace", "Berserker necklace (or)") && tzhaarWeapon())
		{
			splats.replaceAll(h -> h.map(d -> d * 6 / 5, false));
			note("Berserker necklace + TzHaar weapon: +20% damage");
		}
		if (isVampyre())
		{
			int[] f = vampyreDamage();
			if (f != null)
			{
				boolean efaritay = wearing("Efaritay's aid");
				splats.replaceAll(h -> (efaritay ? h.map(d -> d * 11 / 10, false) : h).map(d -> d * f[0] / f[1], false));
				note("Vampyre-slaying weapon: +" + (f[0] * 100 / f[1] - 100) + "% damage" + (efaritay ? " (+10% Efaritay's aid)" : ""));
			}
		}

		if (type == Type.RANGED && category.equals("Crossbow"))
		{
			splats.replaceAll(h -> applyBolts(h, max));
		}
		Gear ammo = l.get(Slots.AMMO);
		if (type == Type.RANGED && ammo != null && ammo.name().contains("Seeking") && ammoState() == 2)
		{
			splats.replaceAll(h -> h.map(d -> Math.max(d, 3), true));
			note("Seeking arrows: minimum hit 3");
		}
		if (!clawSpecial())
		{
			splats.replaceAll(HitDist::raiseAccurateZero);
		}
		// Corp halves hits first: ruby bolts' effect still does its full damage to it
		if (t.name.equals("Corporeal Beast") && !corpbane())
		{
			splats.replaceAll(h -> h.map(d -> d / 2, false));
			note("Corporeal Beast: damage halved (use a stab spear/halberd or magic)");
		}
		if (type == Type.RANGED && category.equals("Crossbow") && rubyBolts(l, t) && !dragonCrossbowSpec())
		{
			splats.replaceAll(this::applyRubyBolts);
		}
		return splats;
	}

	/** Damage multiplier (numerator, divisor) of vampyre-slaying weapons, or null. */
	private int[] vampyreDamage()
	{
		if (wearing("Blisterwood flail", "Hallowed flail", "Blisterwood stake"))
		{
			return new int[]{125, 100};
		}
		if (wearing("Sunspear"))
		{
			return new int[]{150, 100};
		}
		if (wearing("Blisterwood sickle"))
		{
			return new int[]{23, 20};
		}
		if (wearing("Ivandis flail"))
		{
			return new int[]{6, 5};
		}
		if (wearing("Rod of Ivandis") && !t.has("vampyre3"))
		{
			return new int[]{11, 10};
		}
		if (silverWeapon() && t.has("vampyre1"))
		{
			return new int[]{11, 10};
		}
		return null;
	}

	/**
	 * Enchanted bolt effects (proc chance and extra damage), including the Zaryte crossbow's boost. Its special attack
	 * makes them certain on a hit; a miss keeps the normal chance. Ruby bolts come later ({@link #applyRubyBolts}).
	 */
	private HitDist applyBolts(HitDist h, int max)
	{
		if (dragonCrossbowSpec())
		{
			return h.map(d -> d * 6 / 5, false); // and no bolt effect
		}
		if (stopsBoltEffects(t))
		{
			return h;
		}
		boolean zcb = wearing("Zaryte crossbow");
		boolean certain = zcb && spec;
		double kand = boltChance();
		double ascension = wearing("Ascension crossbows") ? 0.5 : 1.0;
		int lvl = p.ranged;
		if (wearing("Opal bolts (e)", "Opal dragon bolts (e)"))
		{
			double chance = 0.05 * kand;
			note("Opal bolts (e): Lucky Lightning");
			return h.withBonusProc(certain ? 1 : chance, chance, lvl / (zcb ? 9 : 10));
		}
		if (wearing("Pearl bolts (e)", "Pearl dragon bolts (e)"))
		{
			double chance = 0.06 * kand;
			int div = t.has("fiery") ? 15 : 20;
			return h.withBonusProc(certain ? 1 : chance, chance, lvl / (zcb ? div - 2 : div));
		}
		if (wearing("Diamond bolts (e)", "Diamond dragon bolts (e)", "Diamond ascension bolts (e)") && !prayerScaled(t))
		{
			double chance = 0.1 * kand * ascension;
			note("Diamond bolts (e): Armour Piercing");
			return h.withProc(certain ? 1 : chance, chance, HitDist.linear(1.0, 0, max * (zcb ? 126 : 115) / 100));
		}
		if (wearing("Dragonstone bolts (e)", "Dragonstone dragon bolts (e)") && !t.has("fiery") && !t.has("dragon"))
		{
			return h.withBonusProc(certain ? 1 : 0.06 * kand, 0, lvl * 2 / (zcb ? 9 : 10));
		}
		if (wearing("Onyx bolts (e)", "Onyx dragon bolts (e)", "Onyx ascension bolts (e)") && !t.has("undead"))
		{
			return h.withProc(certain ? 1 : 0.11 * kand * ascension, 0, HitDist.linear(1.0, 0, max * (zcb ? 132 : 120) / 100));
		}
		return h;
	}

	private boolean dragonCrossbowSpec()
	{
		return spec && wearing("Dragon crossbow");
	}

	/**
	 * Whether this weapon's special can't miss a monster you haven't hit yet, and lowers its Defence by the damage. It's only
	 * ever used as the first hit of a kill.
	 */
	static boolean firstHitSpec(String weapon)
	{
		return weapon.equals("Bone dagger") || weapon.equals("Dorgeshuun crossbow");
	}

	/** Whether no enchanted bolt's effect works on this monster (Yama's Glyphic Attenuation only stops ruby and diamond). The Wardens' shielded phase has hits of its own. */
	private static boolean stopsBoltEffects(Target t)
	{
		return t.name.equals("Demonic Brutus") || P2_WARDEN_IDS.contains(t.id);
	}

	/**
	 * How much likelier enchanted bolts' effects are than their base chance: the Kandarin hard diary adds a tenth of it, and
	 * the Armadyl crossbow's special attack all of it again (the diary's part isn't doubled).
	 */
	private double boltChance()
	{
		return (p.kandarinDiary ? 1.1 : 1.0) + (spec && wearing("Armadyl crossbow") ? 1 : 0);
	}

	/** Ruby bolts (e): a share of the monster's current health, capped (lower for the Gemstone Crab). */
	private HitDist applyRubyBolts(HitDist h)
	{
		boolean zcb = wearing("Zaryte crossbow");
		double chance = 0.06 * boltChance();
		int cap = t.id == GEMSTONE_CRAB_ID ? (zcb ? 66 : 60) : (zcb ? 110 : 100);
		int dmg = Math.min(cap, t.healthNow() * (zcb ? 22 : 20) / 100);
		note("Ruby bolts (e): Blood Forfeit (" + dmg + " damage at " + (t.partOfKill() ? "the start of this phase)" : "full HP)"));
		return h.withProc(zcb && spec ? 1 : chance, chance, HitDist.single(1.0, dmg));
	}

	/** Monster rules applied to each hitsplat: damage caps, flat armour, Corporeal Beast halving, and so on. */
	private List<HitDist> applyTargetEffects(List<HitDist> splats)
	{
		List<HitDist> out = new ArrayList<>(splats.size());
		Type damage = damageType();
		for (HitDist h : splats)
		{
			HitDist d = h;
			if (t.name.equals("Zulrah"))
			{
				d = zulrahCap(d);
			}
			if ((t.name.equals("Kraken") || t.name.equals("Cave kraken")) && type == Type.RANGED)
			{
				d = d.multiply(1, 7, 1);
			}
			d = monsterRules(d);
			if (t.magicResistance > 0 && damage == Type.MAGIC)
			{
				final int mr = t.magicResistance;
				d = d.map(x -> x - mr, true);
			}
			if (t.flatArmour != 0 && damage != Type.MAGIC)
			{
				// negative flat armour (gargoyles, naguas, Moons of Peril, ...) adds damage to every hit that lands
				final int fa = t.flatArmour;
				d = d.map(x -> x - fa, true);
				note(fa > 0 ? "Flat armour: -" + fa + " damage per hit (magic isn't affected)"
					: "Weak armour: +" + -fa + " damage per hit (melee and ranged)");
			}
			out.add(d);
		}
		return out;
	}

	/** Tormented Demon unshielded: magic spells, heavy ranged and crush get bonus damage from slow attacks. */
	private boolean tdUnshieldedBonus()
	{
		if (!t.name.equals("Tormented Demon") || !t.phase("Unshielded"))
		{
			return false;
		}
		switch (type)
		{
			case MAGIC:
				return l.spell != null;
			case RANGED:
				return attackTypeLabel().contains("heavy");
			case CRUSH:
				return true;
			default:
				return false;
		}
	}

	/** The Mad Angel's punish phases, where your first hit can't miss. */
	private boolean firstHitAlwaysLands()
	{
		return (t.id == 16305 || t.id == 16309 || t.id == 16314 || t.id == 16315)
			&& (t.phase("Sword Cleave") || t.phase("Perfect Lightning"));
	}

	/** Phase effects on the player's own hits (before the monster's damage rules). */
	private List<HitDist> phaseSplats(List<HitDist> splats, boolean maggotPunish)
	{
		if (splats.isEmpty())
		{
			return splats;
		}
		boolean multiHit = scythe() || TWO_HIT_WEAPONS.contains(wn) || wn.equals("Dual macuahuitl");
		if (maggotPunish)
		{
			if (multiHit)
			{
				splats.set(0, splats.get(0).map(d -> d * 150 / 100, false));
			}
			else
			{
				splats.replaceAll(h -> h.map(d -> d * 150 / 100, false));
			}
		}
		if (firstHitAlwaysLands())
		{
			HitDist first = splats.get(0).accurateOnly();
			if (t.phase("Perfect Lightning"))
			{
				splats.set(0, HitDist.single(1.0, first.max()));
				note("Mad Angel (Perfect Lightning): your first hit is a guaranteed max hit");
			}
			else
			{
				// anything below half the attack's max is raised to half (half the first hit's max for a macuahuitl)
				int top = 0;
				for (HitDist h : splats)
				{
					top += h.max();
				}
				int low = (wn.equals("Dual macuahuitl") ? first.max() : top) / 2;
				splats.set(0, first.map(d -> Math.max(d, low), true));
				note("Mad Angel (Sword Cleave): your first hit always lands for at least half your max");
			}
		}
		return splats;
	}

	/** Monster-specific damage rules from the wiki calculator (limits, resistances, phase-less defaults). */
	private HitDist monsterRules(HitDist d)
	{
		boolean magic = damageType() == Type.MAGIC;
		if (t.name.equals("Fragment of Seren"))
		{
			d = d.linearLimit(2, 22, false, false);
		}
		if (VERZIK_P1_IDS.contains(t.id) && !wearing("Dawnbringer"))
		{
			d = d.linearLimit(melee() ? 10 : 3, 0, false, false);
			note("Verzik (P1): hits are capped unless you use the Dawnbringer");
		}
		if (TEKTON_IDS.contains(t.id) && magic)
		{
			d = d.multiply(1, 5, 1);
			note("Tekton: magic damage divided by 5");
		}
		if (GLOWING_CRYSTAL_IDS.contains(t.id) && magic)
		{
			d = d.multiply(1, 3, 0);
		}
		if ((OLM_MELEE_HAND_IDS.contains(t.id) || OLM_HEAD_IDS.contains(t.id)) && magic)
		{
			d = d.multiply(1, 3, 0);
			note("Great Olm: this part takes a third of magic damage");
		}
		if ((OLM_MAGE_HAND_IDS.contains(t.id) || OLM_MELEE_HAND_IDS.contains(t.id)) && type == Type.RANGED)
		{
			d = d.multiply(1, 3, 0);
			note("Great Olm: this part takes a third of ranged damage");
		}
		if (ICE_DEMON_IDS.contains(t.id) && !(l.spell != null && "fire".equals(l.spell.element)) && !usingDemonbane())
		{
			d = d.multiply(1, 3, 0);
			note("Ice demon: a third of the damage unless you use fire spells or demonbane");
		}
		if (t.name.equals("Slagilith") && !pickaxe())
		{
			d = d.multiply(1, 3, 0);
			note("Slagilith: a third of the damage unless you use a pickaxe");
		}
		if (NIGHTMARE_TOTEM_IDS.contains(t.id) && magic)
		{
			d = d.multiply(2, 1, 0);
		}
		if (t.name.equals("Slash Bash") || t.name.equals("Zogre") || t.name.equals("Skogre"))
		{
			Gear ammo = l.get(Slots.AMMO);
			if (l.spell == Spell.CRUMBLE_UNDEAD)
			{
				d = d.multiply(1, 2, 0);
			}
			else if (type != Type.RANGED || ammo == null || !ammo.name().contains(" brutal") || !wn.equals("Comp ogre bow"))
			{
				d = d.multiply(1, 4, 0);
				note("Zogres: a quarter of the damage unless you use a comp ogre bow with brutal arrows");
			}
		}
		if (t.name.equals("Abyssal Sire") && t.phase("Transition"))
		{
			d = d.multiply(1, 2, 0);
		}
		if (t.id == 16677 && t.phase != null && t.phase.startsWith("Phase 4 Explosions"))
		{
			// damage x 2 / attack speed, plus 0 or 1 at random
			final double f = 2.0 / attackSpeed();
			HitDist a = d.map(x -> (int) (f * x), true);
			HitDist b = d.map(x -> x == 0 ? 0 : (int) (f * x) + 1, true);
			d = HitDist.mix(new double[]{0.5, 0.5}, a, b);
		}
		if (t.name.equals("Tormented Demon") && !t.phase("Unshielded") && !usingDemonbane() && !usingAbyssal())
		{
			d = d.multiply(4, 5, 1);
			note("Tormented Demon (shielded): -20% damage unless you use demonbane or abyssal weapons");
		}
		if (t.has("vampyre2") && !vampyrebane(2))
		{
			if (wearing("Efaritay's aid"))
			{
				d = d.multiply(1, 2, 0);
			}
			else if (silverWeapon())
			{
				d = d.map(x -> Math.min(x, 10), false);
			}
		}
		if (t.name.equals("The Hueycoatl") && t.base.v != null && t.base.v.startsWith("Tail"))
		{
			boolean crush = type == Type.CRUSH && aCrush > aSlash && aCrush > aStab;
			boolean earth = l.spell != null && "earth".equals(l.spell.element);
			d = d.linearLimit(crush || earth ? 9 : 4, 0, false, false);
			if (crush)
			{
				d = d.map(x -> Math.max(1, x), false);
			}
		}
		if ((t.id == 14009 || t.id == 14010 || t.id == 14013 || t.id == 14014) && t.phase("With Pillar"))
		{
			d = d.multiply(13, 10, 0);
			note("Hueycoatl with pillar: +30% damage");
		}
		return d;
	}

	/** The chance of each total of an attack's hits, when none depends on another. */
	private static double[] totalDamage(List<HitDist> splats)
	{
		double[] total = {1.0};
		for (HitDist h : splats)
		{
			total = HitDist.add(total, h.damage());
		}
		return total;
	}

	/**
	 * Average time to kill in seconds, the way the OSRS Wiki calculator does it: expected number of
	 * attacks to bring the monster from full HP to 0, accounting for overkill, times attack speed.
	 */
	public static double timeToKill(Eval e, int hp)
	{
		double[] htk = hitsToKill(e, hp);
		if (htk == null)
		{
			return e.dps > 0 ? hp / e.dps : 0;
		}
		return htk[hp] * e.speed * SECONDS_PER_TICK;
	}

	/** From this many max hits away from dead, each HP more mostly takes the same extra time (not when every hit is the same). */
	private static final int STEADY_HITS = 15;

	/** Whether every step between these two HPs is this big. */
	static boolean slope(double[] htk, int from, int to, double step, double tolerance)
	{
		for (int h = from + 1; h <= to; h++)
		{
			if (Math.abs(htk[h] - htk[h - 1] - step) > tolerance)
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * Expected number of attacks to kill from each HP 0..hp, accounting for overkill. Null when the damage
	 * distribution isn't known (use HP / DPS instead); all zeros when every attack misses.
	 */
	static double[] hitsToKill(Eval e, int hp)
	{
		double[] p = e.damagePmf;
		if (p == null || p.length < 2 || e.expected <= 0)
		{
			return null;
		}
		double miss = p[0];
		double[] htk = new double[hp + 1];
		if (miss >= 1)
		{
			return htk;
		}
		int max = p.length - 1;
		double average = 0;
		for (int d = 1; d <= max; d++)
		{
			average += p[d] * d;
		}
		boolean steady = false;
		for (int h = 1; h <= hp; h++)
		{
			if (h == STEADY_HITS * max + 1)
			{
				steady = slope(htk, h - 1 - max, h - 1, 1 / average, 1e-12);
			}
			if (steady)
			{
				htk[h] = htk[h - 1] + 1 / average; // this far from dead, overkill is the same from every HP
				continue;
			}
			double v = 1.0;
			for (int d = 1; d <= Math.min(h - 1, max); d++)
			{
				v += p[d] * htk[h - d];
			}
			htk[h] = v / (1 - miss);
		}
		return htk;
	}

	/**
	 * Average time to kill, recalculating the damage at each monster HP when it depends on HP (Vardorvis's
	 * stats, ruby bolts, Keris partisan of the sun), as the wiki calculator does. Otherwise the same as
	 * {@link #timeToKill(Eval, int)}.
	 */
	public static double timeToKill(Loadout l, PlayerSetup p, Target t, Eval e)
	{
		double[] htk = hitsToKill(l, p, t, e);
		if (htk == null)
		{
			return e.dps > 0 ? t.hp / e.dps : 0;
		}
		return htk[t.hp] * e.speed * SECONDS_PER_TICK;
	}

	/** Whether this setup's damage changes with the monster's HP: Vardorvis, ruby bolts or a Keris partisan of the sun. */
	static boolean hpDependent(Loadout l, Target t)
	{
		return t.hpDependent() || rubyBolts(l, t) || kerisOfTheSun(l, t);
	}

	/** Whether ruby bolts' effect can happen: it takes a crossbow, and a monster it works on. */
	private static boolean rubyBolts(Loadout l, Target t)
	{
		return l.style.type == Type.RANGED && l.weapon() != null && "Crossbow".equals(l.weapon().stats.category())
			&& (l.names().contains("Ruby bolts (e)") || l.names().contains("Ruby dragon bolts (e)"))
			&& !stopsBoltEffects(t) && !prayerScaled(t);
	}

	private static boolean kerisOfTheSun(Loadout l, Target t)
	{
		return l.names().contains("Keris partisan of the sun") && t.isToa();
	}

	/**
	 * Expected number of attacks to kill from each HP 0..{@code t.hp}, with the damage recalculated at each HP when it
	 * depends on HP (see {@link #timeToKill(Loadout, PlayerSetup, Target, Eval)}). Null when the damage distribution
	 * isn't known (use HP / DPS instead).
	 */
	static double[] hitsToKill(Loadout l, PlayerSetup p, Target t, Eval e)
	{
		boolean ruby = rubyBolts(l, t);
		boolean keris = kerisOfTheSun(l, t);
		if (!hpDependent(l, t))
		{
			return hitsToKill(e, t.hp);
		}
		if (e.expected <= 0)
		{
			return null;
		}
		// the damage only changes at a few HP thresholds, so cache it by what it depends on
		Map<String, double[]> cache = new HashMap<>();
		double[] htk = new double[t.hp + 1];
		for (int h = 1; h <= t.hp; h++)
		{
			Target at = t.atHp(h);
			String key = at.defence + "/" + (ruby ? Math.min(501, at.healthNow()) : 0) + "/" + (keris && at.healthNow() < t.fullHp / 4);
			double[] pmf = cache.get(key);
			if (pmf == null)
			{
				pmf = evaluate(l, p, at, false, true).damagePmf;
				cache.put(key, pmf);
			}
			if (pmf == null || pmf.length == 0 || pmf[0] >= 1)
			{
				return null;
			}
			double v = 1.0;
			for (int d = 1; d <= Math.min(h - 1, pmf.length - 1); d++)
			{
				v += pmf[d] * htk[h - d];
			}
			htk[h] = v / (1 - pmf[0]);
		}
		return htk;
	}

	/** Zulrah re-rolls hits over 50 into 45-50. */
	private static HitDist zulrahCap(HitDist h)
	{
		HitDist d = h.map(x -> Math.min(x, 50), false);
		double over = 0;
		for (int i = 51; i < h.acc.length; i++)
		{
			over += h.acc[i] + h.miss[i];
		}
		if (over > 0 && d.acc.length > 50)
		{
			d.acc[50] -= over;
			for (int i = 45; i <= 50; i++)
			{
				d.acc[i] += over / 6;
			}
		}
		return d;
	}

	/** The Tonalztics special's second hit: the first one lowers Defence if it lands, so the second is likelier to land then. */
	private double secondRalosHit(double first)
	{
		Target.Reductions r = t.reductions();
		r.ralos++;
		DpsCalc after = new DpsCalc(l, p, t.withReductions(r), true, false);
		double lands = firstHitAlwaysLands() ? 1 : first;
		return lands * after.hitChance(after.attackRoll(), after.defenceRoll()) + (1 - lands) * first;
	}

	/** Boosted casts a landed Zorya's tome special adds, and the ticks each takes. They roll like the special itself. */
	static final int ZORYA_CASTS = 3;
	static final int ZORYA_CAST_TICKS = 2;

	/** How many boosted casts one use of this special leads to on average (Zorya's tome only). */
	static double extraCasts(Gear weapon, Eval spec)
	{
		return weapon.name().equals("Zorya's tome") ? ZORYA_CASTS * spec.accuracy : 0;
	}

	/** Monsters that life leech doesn't work on, and those only blood spells don't heal you from (OSRS Wiki, Life leech). */
	private static final Set<String> NO_LEECH = set("Zebak", "Lowerniel Drakan", "Kasonde the Craven", "Ketla the Unworthy", "Persten the Deceitful",
		"The Forsaken Assassin");
	private static final Set<String> NO_BLOOD_SPELL_LEECH = set("Tumeken's Warden", "Elidinis' Warden", "Sotetseg", "Totem (The Nightmare)",
		"Totem (Phosani's Nightmare)");
	private static final Set<String> BLOODBARK = set("Bloodbark helm", "Bloodbark body", "Bloodbark legs", "Bloodbark gauntlets", "Bloodbark boots");

	/**
	 * Hitpoints a second your own attacks give back on average (OSRS Wiki, Life leech): the amulet of blood fury, Guthan's set, blood
	 * spells, the Sanguinesti staff and onyx bolts. Special attacks that heal aren't counted.
	 */
	static double healing(Loadout l, PlayerSetup p, Target t, Eval e)
	{
		if (e.expected <= 0 || l.weapon() == null || NO_LEECH.contains(t.name))
		{
			return 0;
		}
		double healed = 0;
		String weapon = l.weapon().name();
		if (l.style.type.melee())
		{
			if (l.get(Slots.NECK) != null && l.get(Slots.NECK).name().equals("Amulet of blood fury"))
			{
				healed += 0.2 * 0.3 * e.expected; // a fifth of the hits heal 30%
			}
			if (weapon.equals("Guthan's warspear") && l.names().containsAll(GUTHAN))
			{
				healed += 0.25 * e.expected; // a quarter of the hits heal all of it
			}
		}
		else if (l.spell != null && l.spell.displayName.startsWith("Blood ") && !NO_BLOOD_SPELL_LEECH.contains(t.name))
		{
			long bark = l.names().stream().filter(BLOODBARK::contains).count();
			healed += (0.25 + 0.02 * bark) * (weapon.contains("ncient sceptre") ? 1.1 : 1) * e.expected;
		}
		else if (weapon.endsWith("anguinesti staff"))
		{
			// half of what the fifth of its hits do that get 8 damage more, which is already in the average
			healed += 0.2 * 0.5 * (e.expected + e.accuracy * 8 * 0.8);
		}
		else if (l.style.type == Type.RANGED && fires(l.weapon(), l.get(Slots.AMMO)) && ONYX_BOLTS.contains(l.get(Slots.AMMO).name())
			&& !t.has("undead") && !stopsBoltEffects(t))
		{
			double chance = 0.11 * (p.kandarinDiary ? 1.1 : 1) * (weapon.equals("Ascension crossbows") ? 0.5 : 1);
			double more = weapon.equals("Zaryte crossbow") ? 1.32 : 1.2;
			// a quarter of the damage of the hits with the effect, which is already in the average
			healed += 0.25 * e.expected * chance * more / (1 + chance * (more - 1));
		}
		return healed / (e.speed * SECONDS_PER_TICK);
	}

	private static final Set<String> GUTHAN = set("Guthan's helm", "Guthan's platebody", "Guthan's chainskirt", "Guthan's warspear");
	private static final Set<String> ONYX_BOLTS = set("Onyx bolts (e)", "Onyx dragon bolts (e)", "Onyx ascension bolts (e)");

	/**
	 * Average burn damage a special attack adds on top of its hits (not part of {@link Eval#expected}, as it lands over the
	 * next seconds): the Ursine chainmace (20 on a hit), Burning claws (each of three hitsplats can burn for 10, at 15%, 30% or 45% depending on which accuracy
	 * roll landed), the Arkan blade (10 on a hit) and the Scorching bow (5 on demons). 0 for monsters immune to burning.
	 */
	static double specBurn(String weapon, Eval e, Target t)
	{
		if (weapon.equals("Ursine chainmace"))
		{
			return 20 * e.accuracy; // over 6 seconds, and not a burn: nothing is immune
		}
		if (t.base.bi || TEKTON_IDS.contains(t.id) || DUSK_IDS.contains(t.id) || GLOWING_CRYSTAL_IDS.contains(t.id)
			|| CYCLOPES_IDS.contains(t.id))
		{
			return 0;
		}
		if (weapon.equals("Arkan blade"))
		{
			return 10 * e.accuracy;
		}
		if (weapon.equals("Scorching bow"))
		{
			return 5; // even on a miss
		}
		if (!weapon.equals("Burning claws"))
		{
			return 0;
		}
		double total = 0;
		for (int roll = 0; roll < 3; roll++)
		{
			double chance = 0.15 * (roll + 1);
			// two burns started by the first two hitsplats overlap and lose 1 damage
			total += Math.pow(1 - e.accuracy, roll) * e.accuracy * (30 * chance - chance * chance);
		}
		return total;
	}

	/** How many accuracy rolls a claws' special gets before it has missed, and 0 for other weapons. */
	static int clawRolls(String weapon)
	{
		return weapon.equals("Dragon claws") ? 4 : weapon.equals("Burning claws") ? 3 : 0;
	}

	/**
	 * Ticks that damage is spread over: a burn does 1 every 4 ticks (the Scorching bow's first one right away), the Ursine
	 * chainmace's bleed 20 in 6 seconds.
	 */
	static int burnTicks(String weapon)
	{
		return weapon.equals("Ursine chainmace") ? 10 : weapon.equals("Scorching bow") ? 16 : 40;
	}

	/**
	 * One way an attack whose hits hang together can go: its chance, and each hitsplat's damage before your gear and the
	 * monster change it. A miss is -1 minus its damage (claws can do 1 damage when every roll fails).
	 */
	private static final class Way
	{
		final double chance;
		final int[] hits;

		Way(double chance, int... hits)
		{
			this.chance = chance;
			this.hits = hits;
		}

		int total()
		{
			int sum = 0;
			for (int hit : hits)
			{
				sum += hit < 0 ? -1 - hit : hit;
			}
			return sum;
		}
	}

	private static final int MISS = -1;
	private static final int MISS_FOR_ONE = -2;

	/** Every way the attack can go when its hits follow from one another (claws' specials, Karil's set), otherwise null. */
	private List<Way> linkedHits(double acc, int min, int max)
	{
		if (clawSpecial())
		{
			return wearing("Dragon claws") ? clawSpec(acc, max) : burningClawSpec(acc, max);
		}
		if (type != Type.RANGED || !wearingAll("Karil's coif", "Karil's leathertop", "Karil's leatherskirt", "Karil's crossbow",
			"Amulet of the Damned"))
		{
			return null;
		}
		note("Karil's set + amulet of the damned: 25% chance of a second hit for half the damage");
		List<Way> ways = new ArrayList<>();
		ways.add(new Way(1 - acc, MISS));
		double each = acc / (max - min + 1);
		for (int dmg = min; dmg <= max; dmg++)
		{
			ways.add(new Way(0.75 * each, dmg));
			ways.add(new Way(0.25 * each, dmg, dmg / 2));
		}
		return ways;
	}

	/** Dragon or Burning claws' special attack: a 0 from it isn't raised to 1. */
	private boolean clawSpecial()
	{
		return spec && wearing("Dragon claws", "Burning claws");
	}

	/** Whether the Twinflame staff adds its second hit: with standard bolt, blast and wave spells. */
	private boolean twinflameSecondHit()
	{
		return type == Type.MAGIC && wn.equals("Twinflame staff") && l.spell != null && l.spell.book == Spell.Book.STANDARD
			&& (l.spell.displayName.contains("Bolt") || l.spell.displayName.contains("Blast") || l.spell.displayName.contains("Wave"));
	}

	/** The Twinflame staff's second hit does 40% of the first. */
	private List<Way> withSecondHit(HitDist first)
	{
		note("Twinflame staff: second hitsplat of 40% (bolt, blast and wave spells)");
		List<Way> ways = new ArrayList<>();
		for (int dmg = 0; dmg < first.acc.length; dmg++)
		{
			int second = dmg * 4 / 10;
			ways.add(new Way(first.acc[dmg], dmg, second > 0 ? second : MISS));
			ways.add(new Way(first.miss[dmg], -1 - dmg, MISS));
		}
		return ways;
	}

	/** Puts each hitsplat through what changes a hit here, and adds up the chance of every total. */
	private static HitDist linkedDamage(List<Way> ways, UnaryOperator<HitDist> changes)
	{
		int biggest = 0;
		int most = 0;
		for (Way way : ways)
		{
			most = Math.max(most, way.total());
			for (int hit : way.hits)
			{
				biggest = Math.max(biggest, hit);
			}
		}
		Map<Integer, double[]> changed = new HashMap<>();
		boolean same = true;
		for (int hit : new int[]{biggest, 1, 0, MISS, MISS_FOR_ONE})
		{
			double[] damage = changed.computeIfAbsent(hit, h -> changedHit(h, changes));
			int dealt = hit < 0 ? -1 - hit : hit;
			same &= dealt < damage.length && damage[dealt] == 1;
		}
		double[] total = new double[most + 1];
		for (Way way : ways)
		{
			if (same)
			{
				// nothing here changes hits (what would, changes the biggest one or one of these small ones)
				total[way.total()] += way.chance;
				continue;
			}
			double[] sum = {way.chance};
			for (int hit : way.hits)
			{
				sum = HitDist.add(sum, changed.computeIfAbsent(hit, h -> changedHit(h, changes)));
			}
			total = Arrays.copyOf(total, Math.max(total.length, sum.length));
			for (int i = 0; i < sum.length; i++)
			{
				total[i] += sum[i];
			}
		}
		return HitDist.of(total);
	}

	/** The chance of each amount of damage from one hitsplat of a {@link Way}, after what changes it. */
	private static double[] changedHit(int hit, UnaryOperator<HitDist> changes)
	{
		return changes.apply(hit < 0 ? HitDist.missed(-1 - hit) : HitDist.single(1.0, hit)).damage();
	}

	/** One hitsplat after everything that changes it: your gear and spell, then the monster's rules. */
	private HitDist afterEffects(HitDist hit, int max)
	{
		return afterTarget(hitEffects(new ArrayList<>(Collections.singletonList(hit)), hit, max).get(0));
	}

	/** One hitsplat after the monster's rules. */
	private HitDist afterTarget(HitDist hit)
	{
		return applyTargetEffects(Collections.singletonList(hit)).get(0);
	}

	/** Linked hits in the Mad Angel's punish phases: the first always lands, for its max or for at least half of the attack's. */
	private List<Way> landed(List<Way> ways)
	{
		double chance = 0;
		int best = 0;
		int top = 0;
		for (Way way : ways)
		{
			if (way.hits[0] >= 0)
			{
				chance += way.chance;
				best = Math.max(best, way.hits[0]);
				top = Math.max(top, way.total());
			}
		}
		List<Way> out = new ArrayList<>();
		for (Way way : ways)
		{
			if (way.hits[0] >= 0 && way.chance > 0)
			{
				int[] hits = way.hits.clone();
				hits[0] = t.phase("Perfect Lightning") ? best : hits[0] + Math.max(0, top / 2 - way.total());
				out.add(new Way(way.chance / chance, hits));
			}
		}
		return out;
	}

	/** Dragon claws' special (OSRS Wiki): up to four accuracy rolls, and the first that passes decides all four hits. */
	private static List<Way> clawSpec(double acc, int max)
	{
		List<Way> ways = new ArrayList<>();
		for (int roll = 0; roll < 4; roll++)
		{
			int low = max * (4 - roll) / 4;
			int high = max + low - 1;
			double each = Math.pow(1 - acc, roll) * acc / (high - low + 1);
			for (int dmg = low; dmg <= high; dmg++)
			{
				switch (roll)
				{
					case 0:
						ways.add(new Way(each, dmg / 2, dmg / 4, dmg / 8, dmg / 8 + 1));
						break;
					case 1:
						ways.add(new Way(each, dmg / 2, dmg / 4, dmg / 4 + 1, MISS));
						break;
					case 2:
						ways.add(new Way(each, dmg / 2, dmg / 2 + 1, MISS, MISS));
						break;
					default:
						ways.add(new Way(each, dmg + 1, MISS, MISS, MISS));
						break;
				}
			}
		}
		double fail = Math.pow(1 - acc, 4);
		ways.add(new Way(fail * 2 / 3, MISS_FOR_ONE, MISS_FOR_ONE, MISS, MISS));
		ways.add(new Way(fail / 3, MISS, MISS, MISS, MISS));
		return ways;
	}

	/** Burning claws' special: three accuracy rolls, each with a lower damage range (the burn isn't included). */
	private static List<Way> burningClawSpec(double acc, int max)
	{
		List<Way> ways = new ArrayList<>();
		for (int roll = 0; roll < 3; roll++)
		{
			int low = max * (3 - roll) / 4;
			int high = max + low;
			double each = Math.pow(1 - acc, roll) * acc / (high - low + 1);
			for (int dmg = low; dmg <= high; dmg++)
			{
				switch (roll)
				{
					case 0:
						ways.add(new Way(each, dmg / 2, dmg / 4, dmg / 4));
						break;
					case 1:
						ways.add(new Way(each, Math.max(0, dmg / 2 - 1), Math.max(0, dmg / 2 - 1), 2));
						break;
					default:
						ways.add(new Way(each, Math.max(0, dmg - 2), 1, 1));
						break;
				}
			}
		}
		double fail = Math.pow(1 - acc, 3);
		ways.add(new Way(fail / 5, MISS, MISS, MISS));
		ways.add(new Way(fail * 2 / 5, MISS_FOR_ONE, MISS, MISS));
		ways.add(new Way(fail * 2 / 5, MISS_FOR_ONE, MISS_FOR_ONE, MISS));
		return ways;
	}

	/**
	 * Crimson kisten's Brutal Swing: four accuracy rolls for one hit. One success deals 70-110% of the max hit, and each
	 * further success adds 20% to both ends (OSRS Wiki). A guaranteed hit counts as four successes.
	 */
	private static HitDist kistenSpec(double acc, int max)
	{
		int[] ways = {4, 6, 4, 1};
		Map<Integer, Double> totals = new HashMap<>();
		for (int extra = 0; extra < 4; extra++)
		{
			int low = max * (70 + 20 * extra) / 100;
			int high = max * (110 + 20 * extra) / 100;
			double each = ways[extra] * Math.pow(acc, extra + 1) * Math.pow(1 - acc, 3 - extra) / (high - low + 1);
			for (int dmg = low; dmg <= high; dmg++)
			{
				totals.merge(dmg, each, Double::sum);
			}
		}
		HitDist d = fromTotals(totals);
		d.miss[0] = Math.pow(1 - acc, 4);
		return d;
	}

	/** A distribution from total-damage probabilities, counted as accurate hits. */
	private static HitDist fromTotals(Map<Integer, Double> totals)
	{
		int top = 0;
		for (int k : totals.keySet())
		{
			top = Math.max(top, k);
		}
		HitDist d = HitDist.single(0, top);
		d.miss[0] = 0;
		for (Map.Entry<Integer, Double> e : totals.entrySet())
		{
			d.acc[e.getKey()] += e.getValue();
		}
		return d;
	}
}
