package com.bisfinder.ui;

import com.bisfinder.BisFinderConfig;
import com.bisfinder.calc.DefenceCalc;
import com.bisfinder.calc.Food;
import com.bisfinder.calc.DpsCalc;
import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.SpecPlanner;
import com.bisfinder.calc.Spell;
import com.bisfinder.calc.Target;
import com.bisfinder.data.Monster;
import com.bisfinder.data.SlayerTask;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.ListCellRenderer;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.LinkBrowser;

/**
 * The side panel: monster, goal, boosts and other settings at the top, the Find BIS Setup button, then a tab per
 * combat style with its best setup, and the version / About / Send Feedback footer. All choices are saved through
 * {@link #initPrayers} and {@link #initState} so the panel reopens the way it was left.
 */
public class BisFinderPanel extends PluginPanel
{
	/** What the user asked to calculate. */
	public static final class Request
	{
		public Monster monster;
		public boolean onTask;
		public boolean inWilderness;
		public Optimizer.Goal goal = Optimizer.Goal.BALANCED;
		public DefenceCalc.Protect protect = DefenceCalc.Protect.AUTO;
		/** What Balanced counts as eaten (set by the plugin). */
		public Food food = Food.SHARK;
		/** Max defence keeps at least this % of the best DPS. */
		public int minDpsPct = 75;
		public boolean superCombat = true;
		public boolean overload;
		public boolean smellingSalts;
		public BisFinderConfig.AttackPotion attackPotion;
		public BisFinderConfig.StrengthPotion strengthPotion;
		public BisFinderConfig.RangedPotion rangedPotion;
		public BisFinderConfig.MagicPotion magicPotion;
		public BisFinderConfig.MeleePrayer meleePrayer;
		public BisFinderConfig.RangedPrayer rangedPrayer;
		public BisFinderConfig.MagicPrayer magicPrayer;
		/** Set by the plugin when a prayer was "Auto" (the fields above then hold the prayer it picked). */
		public boolean meleeAuto;
		public boolean rangedAuto;
		public boolean magicAuto;
		/** Spell for autocast weapons, or null for the best one. */
		public Spell spell;
		public boolean markOfDarkness;
		public boolean charge;
		public boolean sunfireRunes;
		public boolean fragmentWind;
		public boolean fragmentWater;
		public boolean fragmentEarth;
		public boolean fragmentFire;
		public boolean forinthrySurge;
		/** Recommend how to spend the special attack bar. */
		public boolean specPlanner = true;
		/** Ammo choice "Free/Charged ammo": only ranged weapons that use no arrows, bolts or darts. */
		public boolean freeAmmo;
		/** Wear the fixed ammo on every style, for a weapon switch. */
		public boolean ammoEverywhere;
		/** Style of weapon to swap to mid-fight (shown on the other styles' tabs), or null for none. */
		public Optimizer.Group weaponSwitch;
		/** The most special attacks per kill, counting the defence reduction specs entered. */
		public int maxSpecs = START_SPECS;
		/** Special energy (%) at the start of the kill. */
		public int specEnergy = 100;
		/** Fight phase for bosses that have them (null = the boss's default). */
		public String phase;
		public final Target.Reductions reductions = new Target.Reductions();
		public final Target.Raid raid = new Target.Raid();
		/** Slots fixed by the player (slot index -> item). */
		public final Map<Integer, Gear> locks = new HashMap<>();
		/** Items to leave out of every setup, by {@link Gear#name()}. */
		public final Set<String> neverUse = new TreeSet<>();
	}

	/**
	 * Width for HTML labels that need to wrap inside the side panel. Swing's HTML renderer counts a CSS "px"
	 * as about 1.3 screen pixels, so 145 here is roughly 190 real pixels.
	 */
	private static final int WRAP_WIDTH = 145;
	/** What a number box needs besides its number, in pixels: the arrows, the borders and a little space. */
	private static final int SPINNER_EXTRA_WIDTH = 27;

	private final List<Monster> allMonsters;
	private final ItemManager itemManager;
	private final SpriteManager spriteManager;
	private final Predicate<Monster> taskCheck;
	private final Predicate<Monster> wildernessCheck;

	private final IconTextField search = new IconTextField();
	private final JCheckBox bossesOnly = new JCheckBox("Bosses only", true);
	private final JComboBox<Monster> monsterBox = new JComboBox<>();
	private final JCheckBox onTask = new JCheckBox("Slayer task");
	private final JCheckBox wilderness = new JCheckBox("Wilderness");
	private final JComboBox<String> phase = new JComboBox<>();
	private Collapsible reduceSection;
	private Collapsible monsterSection;
	private Collapsible goalSection;
	private Runnable reduceNote = () -> { };
	/** False for monsters melee specs can't hit (Zulrah, Kraken, flying monsters, ...): reductions are ignored. */
	private boolean meleeSpecsCanHit = true;
	private JPanel phaseRow;
	/** Saved phase waiting to be applied once its monster is selected. */
	private String pendingPhase;
	private final JComboBox<Optimizer.Goal> goal = new JComboBox<>(Optimizer.Goal.values());
	private final JComboBox<DefenceCalc.Protect> protect = new JComboBox<>(DefenceCalc.Protect.values());
	/** Weapon switch to find for each setup: "None", or a combat style. */
	private final JComboBox<String> weaponSwitch = new JComboBox<>(new String[]{"None", "Melee", "Ranged", "Magic"});
	private final JSpinner minDps = new JSpinner(new SpinnerNumberModel(75, 0, 100, 5));
	private JPanel minDpsRow;
	private final JCheckBox superCombat = new JCheckBox("Super combat", true);
	private final JCheckBox smellingSalts = new JCheckBox("Smelling salts");
	private final JCheckBox overload = new JCheckBox("Overload (+)");
	private JPanel rangedPotionRow;
	private JPanel magicPotionRow;
	private final JComboBox<BisFinderConfig.AttackPotion> attackPotion = new JComboBox<>(BisFinderConfig.AttackPotion.values());
	private final JComboBox<BisFinderConfig.StrengthPotion> strengthPotion = new JComboBox<>(BisFinderConfig.StrengthPotion.values());
	private final JPanel attackRow = row("Attack potion", attackPotion);
	private final JPanel strengthRow = row("Strength potion", strengthPotion);
	private final JComboBox<BisFinderConfig.RangedPotion> rangedPotion = new JComboBox<>(BisFinderConfig.RangedPotion.values());
	private final JComboBox<BisFinderConfig.MagicPotion> magicPotion = new JComboBox<>(BisFinderConfig.MagicPotion.values());
	private final JComboBox<BisFinderConfig.MeleePrayer> meleePrayer = new JComboBox<>(BisFinderConfig.MeleePrayer.values());
	private final JComboBox<BisFinderConfig.RangedPrayer> rangedPrayer = new JComboBox<>(BisFinderConfig.RangedPrayer.values());
	private final JComboBox<BisFinderConfig.MagicPrayer> magicPrayer = new JComboBox<>(BisFinderConfig.MagicPrayer.values());
	private final JComboBox<String> spell = new JComboBox<>(spellNames());
	private final JCheckBox markOfDarkness = new JCheckBox("Mark of Darkness");
	private final JCheckBox charge = new JCheckBox("Charge");
	private final JCheckBox sunfireRunes = new JCheckBox("Sunfire runes");
	private final JCheckBox fragmentWind = new JCheckBox("Wind");
	private final JCheckBox fragmentWater = new JCheckBox("Water");
	private final JCheckBox fragmentEarth = new JCheckBox("Earth");
	private final JCheckBox fragmentFire = new JCheckBox("Fire");
	private final JCheckBox forinthrySurge = new JCheckBox("Forinthry surge");
	private JPanel forinthryRow;
	private final JSpinner partySize = new JSpinner(new SpinnerNumberModel(1, 1, 100, 1));
	private final JSpinner invocation = new JSpinner(new SpinnerNumberModel(300, 0, 600, 5));
	private final JSpinner pathLevel = new JSpinner(new SpinnerNumberModel(0, 0, 6, 1));
	private final JCheckBox challengeMode = new JCheckBox("CM");
	private final JCheckBox specPlanner = new JCheckBox("Spec planner", true);
	/** Max specs for new players and after Reset All: one a kill leaves energy for the next. */
	private static final int START_SPECS = 1;
	private final JSpinner maxSpecs = new JSpinner(new SpinnerNumberModel(START_SPECS, 1, SpecPlanner.MAX_SPECS, 1));
	private final JSpinner specEnergy = new JSpinner(new SpinnerNumberModel(100, 0, 100, 5));
	private final JPanel raidPanel = new JPanel(new GridBagLayout());
	private final SlotOverridePanel overrides = new SlotOverridePanel();
	private final NeverUsePanel neverUse = new NeverUsePanel();
	/** "Pick your Slayer task", shown while you have one. */
	private final JLabel taskLink = small("");
	private JPanel taskRow;
	/** The current Slayer task's name, or null. */
	private String task;
	/** True while the status line talks about the task's monsters: it goes once you search for something. */
	private boolean taskStatus;
	/** True while the monster list shows only the ones that count for the task. */
	private boolean onlyTask;
	private final JSpinner dwh = spinner(0, 10);
	private final JSpinner elderMaul = spinner(0, 10);
	private final JSpinner bgs = spinner(0, 500);
	private final JSpinner arclight = spinner(0, 20);
	private final JLabel status = new JLabel("<html><div style='width:" + WRAP_WIDTH + "px'>Bank not loaded yet. Open your bank to include it.</div></html>");
	private final JLabel summary = new JLabel(" ");
	private final JPanel tabs = new JPanel(new GridLayout(1, 3, 4, 0));
	private final CardLayout cards = new CardLayout();
	/** The result tabs. Only as tall as the tab being shown, so a short tab doesn't get the tallest tab's empty space. */
	private final JPanel results = new JPanel(cards)
	{
		@Override
		public Dimension getPreferredSize()
		{
			for (Component c : getComponents())
			{
				if (c.isVisible())
				{
					Dimension d = c.getPreferredSize();
					Insets in = getInsets();
					return new Dimension(d.width + in.left + in.right, d.height + in.top + in.bottom);
				}
			}
			return super.getPreferredSize();
		}
	};
	/** The result tab the player last picked; kept across recalculations for the same monster. */
	private Optimizer.Group shownGroup;
	/** The monster the results are for. */
	private Monster shownMonster;
	private final JButton go = new JButton("Find BIS Setup");
	/** Special energy already spent on the defence reductions of the last request. */
	private SpecPlan specPlan = new SpecPlan(0, "");
	/** Saves a potion / prayer choice to the plugin settings (config key, value). */
	private BiConsumer<String, Object> boostSave = (k, v) -> { };
	/** The plugin settings, read live (for the "ask before Reset All" option). */
	private BisFinderConfig settings;
	/** Saves the rest of the panel's state (see {@link #stateString()}). */
	private Consumer<String> stateSave = s -> { };
	/** True while the panel is being filled in by code, so those changes aren't saved back. */
	private boolean restoring;
	/** Opens a bank tab with a result's items (set by the plugin). */
	private Consumer<Optimizer.Result> bankAction = r -> { };
	/** Copies a result for the Inventory Setups plugin (set by the plugin). */
	private BiConsumer<Monster, Optimizer.Result> exportAction = (m, r) -> { };

	/**
	 * Builds the panel. {@code taskCheck} and {@code wildernessCheck} pre-tick Slayer task and Wilderness for a picked
	 * monster; {@code onCalculate} runs when Find BIS Setup is pressed.
	 */
	public BisFinderPanel(List<Monster> monsters, ItemManager itemManager, SpriteManager spriteManager,
		Predicate<Monster> taskCheck, Predicate<Monster> wildernessCheck, Consumer<Request> onCalculate)
	{
		this.allMonsters = monsters;
		this.itemManager = itemManager;
		this.spriteManager = spriteManager;
		this.taskCheck = taskCheck;
		this.wildernessCheck = wildernessCheck;

		setLayout(new BorderLayout(0, 8));
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

		JPanel top = new JPanel();
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

		JPanel searchRow = new JPanel(new BorderLayout(4, 0));
		searchRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		searchRow.add(search, BorderLayout.CENTER);
		searchRow.add(bossesOnly, BorderLayout.EAST);
		search.setToolTipText("Type part of a monster's name to filter the list below");
		search.setIcon(IconTextField.Icon.SEARCH);
		search.setPreferredSize(new Dimension(0, 28));
		// set the colours up front (as RuneLite's own search boxes do), otherwise the dark box only appears after a click
		search.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		search.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		// grey hint text inside the empty box (supported by RuneLite's look and feel)
		for (Component c : search.getComponents())
		{
			if (c instanceof JTextField)
			{
				((JTextField) c).putClientProperty("JTextField.placeholderText", "Search monsters...");
			}
		}
		search.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				onlyTask = false;
				clearTaskStatus();
				filter();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				onlyTask = false;
				filter();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				filter();
			}
		});
		bossesOnly.addActionListener(e ->
		{
			onlyTask = false;
			filter();
		});
		monsterBox.addActionListener(e -> monsterChanged());
		// show a prompt instead of a blank box when nothing is picked
		ListCellRenderer<? super Monster> base = monsterBox.getRenderer();
		monsterBox.setRenderer((list, value, index, selected, focus) ->
		{
			Component c = base.getListCellRendererComponent(list, value, index, selected, focus);
			if (value == null && index == -1 && c instanceof JLabel)
			{
				((JLabel) c).setText("Select a monster...");
				c.setForeground(ColorScheme.MEDIUM_GRAY_COLOR);
			}
			if (c instanceof JLabel)
			{
				// merged entries list the variants they cover when hovered
				((JLabel) c).setToolTipText(value == null ? null : value.mergedNote());
			}
			return c;
		});

		// each tick takes only the width it needs, so the labels aren't cut off
		JPanel toggles = new JPanel(new BorderLayout(4, 0));
		toggles.add(onTask, BorderLayout.WEST);
		toggles.add(wilderness, BorderLayout.EAST);
		onTask.setToolTipText("Slayer helm / black mask bonus. Set automatically from the Slayer plugin's current task.");
		wilderness.setToolTipText("Wilderness weapon bonuses (Craw's bow, Viggora's chainmace, ...). Only for monsters found in the Wilderness.");

		JPanel boosts = new JPanel();
		boosts.setLayout(new BoxLayout(boosts, BoxLayout.Y_AXIS));
		superCombat.setToolTipText("Untick to pick separate attack and strength potions (or none)");
		smellingSalts.setToolTipText("+11 +16% to Attack, Strength, Ranged and Magic (overrides other potions)");
		overload.setToolTipText("+6 +16% to Attack, Strength, Ranged and Magic (overrides other potions)");
		// at most one of these three can be ticked
		JCheckBox[] exclusive = {superCombat, smellingSalts, overload};
		for (JCheckBox box : exclusive)
		{
			box.addActionListener(e ->
			{
				if (box.isSelected())
				{
					for (JCheckBox other : exclusive)
					{
						if (other != box)
						{
							other.setSelected(false);
						}
					}
				}
				updatePotionRows();
			});
		}
		rangedPotionRow = row("Ranged potion", rangedPotion);
		magicPotionRow = row("Magic boost", magicPotion);
		boosts.add(left(superCombat));
		boosts.add(left(smellingSalts));
		boosts.add(left(overload));
		boosts.add(attackRow);
		boosts.add(strengthRow);
		boosts.add(rangedPotionRow);
		boosts.add(magicPotionRow);
		// thin line between the potions and the prayers
		JSeparator split = new JSeparator();
		split.setForeground(ColorScheme.MEDIUM_GRAY_COLOR);
		JPanel splitRow = new JPanel(new BorderLayout());
		splitRow.setBorder(BorderFactory.createEmptyBorder(5, 0, 5, 0));
		splitRow.add(split, BorderLayout.CENTER);
		boosts.add(splitRow);
		boosts.add(row("Melee prayer", meleePrayer));
		boosts.add(row("Ranged prayer", rangedPrayer));
		boosts.add(row("Magic prayer", magicPrayer));
		updatePotionRows();

		JPanel magic = new JPanel();
		magic.setLayout(new BoxLayout(magic, BoxLayout.Y_AXIS));
		spell.setToolTipText("<html>Spell for staves that autocast (Kodai, Harmonised staff, ...).<br>"
			+ "Auto picks the highest-DPS spell; pick one to use a cheaper spell like Fire Wave.<br>"
			+ "Powered staves (Shadow, Sanguinesti, trident) ignore this.</html>");
		spell.setMaximumRowCount(20);
		markOfDarkness.setToolTipText("<html>Arceuus Mark of Darkness: Demonbane spells get +40% accuracy instead of 20%<br>"
			+ "and +25% damage against demons (doubled with a Purging staff)</html>");
		magic.add(row("Spell", spell));
		charge.setToolTipText("<html>Charge spell: god spells (Saradomin Strike, Claws of Guthix, Flames of Zamorak)<br>"
			+ "hit 10 higher while wearing the matching god cape</html>");
		sunfireRunes.setToolTipText("Fire spells always hit at least 10% of their max hit");
		magic.add(left(markOfDarkness));
		magic.add(left(charge));
		magic.add(left(sunfireRunes));
		JLabel fragLabel = small("Elemental fragments (+2 max hit):");
		fragLabel.setToolTipText("<html>Spell upgrades from the raid: Fragment of whispering wind, deep water,<br>"
			+ "living earth and burning fire. Tick the ones you've unlocked.</html>");
		magic.add(left(fragLabel));
		JPanel frags = new JPanel(new GridLayout(2, 2));
		for (JCheckBox box : new JCheckBox[]{fragmentWind, fragmentWater, fragmentEarth, fragmentFire})
		{
			box.setToolTipText("+2 max hit to " + box.getText().toLowerCase() + " spells (strike, bolt, blast, wave, surge)");
			frags.add(box);
		}
		magic.add(left(frags));
		Collapsible magicSection = new Collapsible("Magic (Spell, Buffs)", magic, false);
		Runnable magicNote = () -> magicSection.setNote(spell.getSelectedIndex() > 0 || markOfDarkness.isSelected()
			|| charge.isSelected() || sunfireRunes.isSelected() ? "(active)" : "");
		spell.addActionListener(e -> magicNote.run());
		for (JCheckBox box : new JCheckBox[]{markOfDarkness, charge, sunfireRunes})
		{
			box.addActionListener(e -> magicNote.run());
		}

		raidPanel.setBorder(BorderFactory.createTitledBorder("Raid"));
		addNumber(raidPanel, 0, 0, "Party size", partySize);
		addNumber(raidPanel, 1, 0, "ToA path", pathLevel);
		addNumber(raidPanel, 0, 1, "ToA invo", invocation);
		GridBagConstraints cm = new GridBagConstraints();
		cm.gridx = 2;
		cm.gridy = 1;
		cm.gridwidth = 2;
		cm.anchor = GridBagConstraints.WEST;
		cm.insets = new Insets(1, 4, 1, 0);
		raidPanel.add(challengeMode, cm);
		challengeMode.setToolTipText("Chambers of Xeric challenge mode");

		JPanel reduce = new JPanel(new GridBagLayout());
		addNumber(reduce, 0, 0, "DWH hits", dwh);
		addNumber(reduce, 1, 0, "Elder maul", elderMaul);
		addNumber(reduce, 0, 1, "BGS dmg", bgs);
		addNumber(reduce, 1, 1, "Arclight", arclight);

		go.setFont(FontManager.getRunescapeBoldFont());
		colour(go, ColorScheme.BRAND_ORANGE);
		go.addActionListener(e ->
		{
			Monster m = (Monster) monsterBox.getSelectedItem();
			if (m == null)
			{
				setStatus("Pick a monster first.");
				return;
			}
			clearTaskStatus();
			Request r = new Request();
			r.monster = m;
			r.onTask = onTask.isSelected();
			r.inWilderness = wilderness.isSelected();
			r.phase = phaseRow.isVisible() ? (String) phase.getSelectedItem() : null;
			r.goal = (Optimizer.Goal) goal.getSelectedItem();
			r.protect = (DefenceCalc.Protect) protect.getSelectedItem();
			r.weaponSwitch = switchGroup();
			r.minDpsPct = (int) minDps.getValue();
			r.superCombat = superCombat.isSelected();
			r.overload = overload.isSelected();
			r.smellingSalts = smellingSalts.isSelected();
			r.attackPotion = (BisFinderConfig.AttackPotion) attackPotion.getSelectedItem();
			r.strengthPotion = (BisFinderConfig.StrengthPotion) strengthPotion.getSelectedItem();
			r.rangedPotion = (BisFinderConfig.RangedPotion) rangedPotion.getSelectedItem();
			r.magicPotion = (BisFinderConfig.MagicPotion) magicPotion.getSelectedItem();
			r.meleePrayer = (BisFinderConfig.MeleePrayer) meleePrayer.getSelectedItem();
			r.rangedPrayer = (BisFinderConfig.RangedPrayer) rangedPrayer.getSelectedItem();
			r.magicPrayer = (BisFinderConfig.MagicPrayer) magicPrayer.getSelectedItem();
			r.spell = selectedSpell();
			r.markOfDarkness = markOfDarkness.isSelected();
			r.charge = charge.isSelected();
			r.sunfireRunes = sunfireRunes.isSelected();
			r.fragmentWind = fragmentWind.isSelected();
			r.fragmentWater = fragmentWater.isSelected();
			r.fragmentEarth = fragmentEarth.isSelected();
			r.fragmentFire = fragmentFire.isSelected();
			r.forinthrySurge = forinthryRow.isVisible() && forinthrySurge.isSelected();
			r.raid.partySize = (int) partySize.getValue();
			r.raid.toaInvocation = (int) invocation.getValue();
			r.raid.toaPathLevel = (int) pathLevel.getValue();
			r.raid.coxChallengeMode = challengeMode.isSelected();
			r.specPlanner = specPlanner.isSelected();
			r.maxSpecs = (int) maxSpecs.getValue();
			r.specEnergy = (int) specEnergy.getValue();
			r.locks.putAll(overrides.locks());
			r.neverUse.addAll(neverUse.names());
			r.freeAmmo = overrides.freeAmmo();
			r.ammoEverywhere = overrides.ammoEverywhere();
			if (meleeSpecsCanHit)
			{
				r.reductions.dwh = (int) dwh.getValue();
				r.reductions.elderMaul = (int) elderMaul.getValue();
				r.reductions.bgsDamage = (int) bgs.getValue();
				r.reductions.arclight = (int) arclight.getValue();
			}
			specPlan = specPlan(r.reductions);
			summary.setText("Calculating...");
			onCalculate.accept(r);
		});

		JPanel monsterPanel = new JPanel();
		monsterPanel.setLayout(new BoxLayout(monsterPanel, BoxLayout.Y_AXIS));
		monsterPanel.add(searchRow);
		monsterPanel.add(monsterBox);
		taskLink.setForeground(ColorScheme.BRAND_ORANGE);
		taskLink.setToolTipText("<html>Your task from RuneLite's Slayer plugin. Click to pick its monster: the list above then shows<br>"
			+ "every monster that counts for it, until you search for another.</html>");
		taskLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		taskLink.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				pickTask();
			}
		});
		taskRow = left(taskLink);
		taskRow.setBorder(BorderFactory.createEmptyBorder(4, 2, 2, 0));
		taskRow.setVisible(false);
		monsterPanel.add(taskRow);
		monsterPanel.add(toggles);
		forinthrySurge.setToolTipText("Amulet of avarice gives +35% instead of +20% against revenants while Forinthry surge is active");
		forinthryRow = left(forinthrySurge);
		forinthryRow.setVisible(false);
		monsterPanel.add(forinthryRow);
		phaseRow = row("Phase", phase);
		phase.setToolTipText("<html>The part of the fight to calculate for, as in the wiki DPS calculator<br>"
			+ "(e.g. Tormented Demon unshielded, Araxxor enraged, Royal Titans out of melee range)</html>");
		phaseRow.setVisible(false);
		monsterPanel.add(phaseRow);
		monsterSection = new Collapsible("Monster", monsterPanel, true);
		monsterSection.setToolTipText("Pick the monster to fight and where you're fighting it");
		top.add(monsterSection);
		goal.setToolTipText("<html>Balanced: the most kills per hour. It counts the kill, and the time to eat back the damage you take, less what<br>your own attacks heal (amulet of blood fury, Sanguinesti staff, blood spells, Guthan's).<br>"
			+ "Max DPS: the fastest kill, whatever damage you take.<br>"
			+ "Max defence: the least damage taken per second, while keeping the DPS share you set.</html>");
		protect.setToolTipText("<html>Your overhead prayer. Auto picks the one that blocks the most damage, and assumes you switch prayers<br>"
			+ "on bosses where players block every attack (Yama, Zulrah, Jad, Hunllef, Leviathan, Muspah). None for no-prayer tasks.</html>");
		JPanel goalPanel = new JPanel();
		goalPanel.setLayout(new BoxLayout(goalPanel, BoxLayout.Y_AXIS));
		goalPanel.add(row("Goal", goal));
		minDpsRow = new JPanel(new BorderLayout(4, 0));
		JLabel minLabel = small("Keep DPS at least (% of max)");
		minDpsRow.add(minLabel, BorderLayout.CENTER);
		minDpsRow.add(minDps, BorderLayout.EAST);
		minDps.setToolTipText("Max defence picks the tankiest gear that still deals this share of your best DPS");
		goalPanel.add(minDpsRow);
		goal.addActionListener(e ->
		{
			minDpsRow.setVisible(goal.getSelectedItem() == Optimizer.Goal.MAX_DEFENCE);
			revalidate();
		});
		minDpsRow.setVisible(false);
		goal.addActionListener(e ->
		{
			Optimizer.Goal now = (Optimizer.Goal) goal.getSelectedItem();
			if (now == Optimizer.Goal.MAX_DPS && shownGoal != now && !restoring && settings != null && settings.explainMaxDps())
			{
				SwingUtilities.invokeLater(this::explainMaxDps); // once the list has closed, or it stays on top of the message
			}
			shownGoal = now;
		});
		goalPanel.add(row("Protecting", protect));
		weaponSwitch.setToolTipText("<html>Also find the best weapon of this style to swap to in each setup's armour,<br>"
			+ "e.g. Ranged for shooting the Abyssal Sire's respiratory systems before meleeing it</html>");
		goalPanel.add(row("Weapon switch", weaponSwitch));
		specPlanner.setToolTipText("<html>Plan around special attacks: recommends the fastest way to spend your spec energy (defence specs,<br>"
			+ "damage specs or both), counting the chance each spec misses. Balanced and Max DPS also pick one setup for<br>"
			+ "the whole kill that is fastest on average with that plan. Untick for the plain best setup and no spec advice.</html>");
		maxSpecs.setToolTipText("<html>The most special attacks to use per kill, counting any Defence reduction specs you entered.<br>"
			+ "It starts at 1, which leaves energy for the next kill. Raise it for long fights, or if your energy is full<br>"
			+ "at the start of every kill.</html>");
		specEnergy.setToolTipText("<html>The special energy you usually have when a kill starts. 10% more comes back every 30 seconds<br>"
			+ "(every 15 with a Lightbearer), and the plan uses it later in the kill. If you own a Lightbearer,<br>"
			+ "Balanced and Max DPS also check whether wearing it kills faster than your best ring.</html>");
		// [x] Spec planner   Max specs [4] on one line, everything centred on the same middle line; the counter shows
		// while Spec planner is ticked
		specPlanner.setFont(FontManager.getRunescapeSmallFont());
		Dimension spinnerSize = new Dimension(54, maxSpecs.getPreferredSize().height);
		maxSpecs.setPreferredSize(spinnerSize);
		maxSpecs.setMaximumSize(spinnerSize);
		JPanel maxSpecsBox = new JPanel();
		maxSpecsBox.setLayout(new BoxLayout(maxSpecsBox, BoxLayout.X_AXIS));
		maxSpecsBox.add(small("Max specs"));
		maxSpecsBox.add(Box.createHorizontalStrut(6));
		maxSpecsBox.add(maxSpecs);
		maxSpecsBox.setMaximumSize(maxSpecsBox.getPreferredSize());
		JPanel plannerRow = new JPanel();
		plannerRow.setLayout(new BoxLayout(plannerRow, BoxLayout.X_AXIS));
		plannerRow.add(specPlanner);
		plannerRow.add(Box.createHorizontalGlue());
		plannerRow.add(maxSpecsBox);
		plannerRow.setBorder(BorderFactory.createEmptyBorder(8, 0, 2, 0));
		plannerRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, plannerRow.getPreferredSize().height));
		JPanel specEnergyRow = new JPanel(new BorderLayout(4, 0));
		specEnergyRow.add(small("Spec energy at start (%)"), BorderLayout.CENTER);
		specEnergyRow.add(specEnergy, BorderLayout.EAST);
		specEnergyRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		specEnergyRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, specEnergyRow.getPreferredSize().height));
		specPlanner.addItemListener(e ->
		{
			maxSpecsBox.setVisible(specPlanner.isSelected());
			specEnergyRow.setVisible(specPlanner.isSelected());
			revalidate();
		});
		maxSpecsBox.setVisible(specPlanner.isSelected());
		specEnergyRow.setVisible(specPlanner.isSelected());
		goalPanel.add(plannerRow);
		goalPanel.add(specEnergyRow);
		goalSection = new Collapsible("Goal", goalPanel, true);
		goalSection.setToolTipText("What \"best\" means, and which protection prayer you'll use");
		Runnable goalNote = () -> goalSection.setClosedNote(goalSummary());
		goal.addActionListener(e -> goalNote.run());
		protect.addActionListener(e -> goalNote.run());
		goalNote.run();
		top.add(goalSection);
		Collapsible boostSection = new Collapsible("Boosts (Potions, Prayers)", boosts, false);
		JLabel reduceNoteText = small("<html><div style='width:" + WRAP_WIDTH + "px'>Assumes these specs all land "
			+ "(guaranteed reductions). Leave them at 0 to let the spec planner weigh the chance of missing.</div></html>");
		reduceNoteText.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		JPanel reduceBox = new JPanel();
		reduceBox.setLayout(new BoxLayout(reduceBox, BoxLayout.Y_AXIS));
		reduceBox.add(left(reduceNoteText));
		JLabel plannerOn = small("<html><div style='width:" + WRAP_WIDTH + "px'>Spec planner: <font color='#4cd137'>ON</font> "
			+ "(plans the rest of your bar)</div></html>");
		JPanel plannerOnRow = left(plannerOn);
		plannerOnRow.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
		plannerOnRow.setVisible(specPlanner.isSelected());
		specPlanner.addItemListener(e ->
		{
			plannerOnRow.setVisible(specPlanner.isSelected());
			revalidate();
		});
		reduceBox.add(plannerOnRow);
		reduceBox.add(reduce);
		reduceSection = new Collapsible("Defence reduction", reduceBox, false);
		reduceSection.setToolTipText("Special attacks that have already landed (DWH, Elder maul, BGS, Arclight): treated as guaranteed");
		reduceNote = () -> reduceSection.setNote(!meleeSpecsCanHit ? "(no melee)"
			: (int) dwh.getValue() + (int) elderMaul.getValue() + (int) bgs.getValue() + (int) arclight.getValue() > 0 ? "(active)" : "");
		for (JSpinner sp : new JSpinner[]{dwh, elderMaul, bgs, arclight})
		{
			sp.addChangeListener(e -> reduceNote.run());
		}
		top.add(boostSection);
		top.add(magicSection);
		top.add(raidPanel);
		top.add(reduceSection);
		top.add(overrides);
		Collapsible neverSection = new Collapsible("Never use", neverUse, false);
		neverSection.setToolTipText("Items you own but don't want in any setup");
		neverUse.setOnChange(() ->
		{
			int n = neverUse.names().size();
			neverSection.setNote(n == 0 ? "" : "(" + n + ")");
			saveState();
		});
		top.add(neverSection);
		JButton reset = new JButton("Reset All");
		reset.setFont(FontManager.getRunescapeSmallFont());
		colour(reset, RESET_RED);
		reset.setToolTipText("Clear the monster, boosts, reductions and overrides to start a fresh setup");
		reset.addActionListener(e -> confirmAndReset());
		JPanel resetRow = new JPanel(new BorderLayout());
		resetRow.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		resetRow.add(reset, BorderLayout.CENTER);
		resetRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
		top.add(resetRow);
		// full-width, taller button with a little space around it
		JPanel goRow = new JPanel(new BorderLayout());
		goRow.setBorder(BorderFactory.createEmptyBorder(6, 0, 4, 0));
		go.setPreferredSize(new Dimension(0, 34));
		goRow.add(go, BorderLayout.CENTER);
		goRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
		top.add(goRow);
		top.add(left(status));
		top.add(left(summary));
		status.setFont(FontManager.getRunescapeSmallFont());
		summary.setFont(FontManager.getRunescapeSmallFont());

		JPanel bottom = new JPanel(new BorderLayout(0, 4));
		bottom.add(tabs, BorderLayout.NORTH);
		bottom.add(results, BorderLayout.CENTER);

		add(top, BorderLayout.NORTH);
		add(bottom, BorderLayout.CENTER);
		add(footer(), BorderLayout.SOUTH);
		filter();
	}

	/** Special energy (%) already spent on defence-lowering specs, and a label for them. */
	static final class SpecPlan
	{
		final int used;
		final String label;

		SpecPlan(int used, String label)
		{
			this.used = used;
			this.label = label;
		}
	}

	/** The energy and a short label ("DWH ×2, BGS") for the defence reductions entered. */
	private static SpecPlan specPlan(Target.Reductions r)
	{
		List<String> parts = new ArrayList<>();
		if (r.dwh > 0)
		{
			parts.add("DWH \u00d7" + r.dwh);
		}
		if (r.elderMaul > 0)
		{
			parts.add("Elder maul \u00d7" + r.elderMaul);
		}
		if (r.bgsDamage > 0)
		{
			parts.add("BGS");
		}
		if (r.arclight > 0)
		{
			parts.add("Arclight \u00d7" + r.arclight);
		}
		return new SpecPlan(r.energyUsed(), String.join(", ", parts));
	}

	private static final String AUTO_SPELL = "Auto (best DPS)";

	/** The Spell dropdown's entries: the automatic choice first, then every spell. */
	private static String[] spellNames()
	{
		Spell[] all = Spell.values();
		String[] out = new String[all.length + 1];
		out[0] = AUTO_SPELL;
		for (int i = 0; i < all.length; i++)
		{
			out[i + 1] = all[i].displayName;
		}
		return out;
	}

	/** The goal the box had before its last change. */
	private Optimizer.Goal shownGoal = Optimizer.Goal.BALANCED;
	/** Shows a message with an OK button (replaced in the tests). */
	Consumer<Object[]> notice = message -> JOptionPane.showMessageDialog(this, message, "Max DPS", JOptionPane.INFORMATION_MESSAGE);

	private static final String MAX_DPS_NOTE = "<html><div style='width:240px'>"
		+ "Max DPS gives you the fastest kill, but not always the most kills per hour. It ignores the damage you take, and eating and banking "
		+ "take time too.<br><br>It's a great pick when prayer blocks almost everything, or when you take very little damage.<br><br>"
		+ "For most other monsters, Balanced is the better choice.</div></html>";

	/** Tells a player who picks Max DPS what it leaves out, until they don't want to see it again. */
	private void explainMaxDps()
	{
		JCheckBox never = new JCheckBox("Never show again");
		never.setFont(FontManager.getRunescapeSmallFont());
		notice.accept(new Object[]{MAX_DPS_NOTE, never});
		if (never.isSelected())
		{
			boostSave.accept("explainMaxDps", false);
		}
	}

	/** Searches again for another goal, staying on this combat style's tab. */
	private void showGoal(Optimizer.Goal wanted, Optimizer.Group group)
	{
		shownGoal = wanted; // they've just read what it changes
		goal.setSelectedItem(wanted);
		shownGroup = group;
		go.doClick();
	}

	/** Leaves an item out from now on and searches again, staying on this combat style's tab. */
	private void neverUse(Gear item, Optimizer.Group group)
	{
		neverUse.add(item.name());
		shownGroup = group;
		go.doClick();
	}

	/** Picks a monster (right-clicked in the game) and finds its setup. */
	public void find(Monster m)
	{
		pick(m);
		go.doClick();
	}

	/** Selects a monster, whatever the list is showing. */
	private void pick(Monster m)
	{
		search.setText("");
		onlyTask = false;
		if (!m.bo)
		{
			bossesOnly.setSelected(false);
		}
		settingsFor = null; // picked on purpose: set its ticks again, even if it was the one showing
		filter();
		monsterBox.setSelectedItem(m);
	}

	/** The Slayer task to offer in the Monster section (null for none). */
	public void setTask(String name)
	{
		task = name;
		if (name == null)
		{
			onlyTask = false;
		}
		taskLink.setText("<html><u>Pick your Slayer task: " + name + "</u></html>");
		taskRow.setVisible(name != null);
		revalidate();
	}

	/** Lists only the monsters that count for the task and picks the one it's named after. */
	private void pickTask()
	{
		List<Monster> covered = allMonsters.stream().filter(m -> SlayerTask.covers(task, m)).collect(Collectors.toList());
		if (covered.isEmpty())
		{
			setStatus("No monsters found for your " + task + " task. Search for one above.");
			return;
		}
		search.setText("");
		onlyTask = true;
		settingsFor = null;
		filter();
		monsterBox.setSelectedItem(SlayerTask.first(task, covered));
		setStatus(covered.size() == 1 ? "" : covered.size() + " monsters count for your task. Pick another in the Monster list if you like.");
		taskStatus = true;
	}

	private void clearTaskStatus()
	{
		if (taskStatus)
		{
			setStatus("");
		}
	}

	/** What the result tabs' "Show in bank" and "Inventory Setups" buttons do. */
	public void setResultActions(Consumer<Optimizer.Result> showInBank, BiConsumer<Monster, Optimizer.Result> export)
	{
		this.bankAction = showInBank;
		this.exportAction = export;
	}

	/** The weapon switch style picked, or null for "None". */
	private Optimizer.Group switchGroup()
	{
		Object s = weaponSwitch.getSelectedItem();
		for (Optimizer.Group g : Optimizer.Group.values())
		{
			if (g.label.equals(s))
			{
				return g;
			}
		}
		return null;
	}

	/** The spell picked in the dropdown, or null for the automatic choice. */
	private Spell selectedSpell()
	{
		int i = spell.getSelectedIndex();
		return i <= 0 ? null : Spell.values()[i - 1];
	}

	/**
	 * Shows only the potion rows that matter: attack / strength when Super combat is unticked, and none of the
	 * single-stat rows when Smelling salts or an Overload covers every stat.
	 */
	private void updatePotionRows()
	{
		boolean allStats = overload.isSelected() || smellingSalts.isSelected();
		boolean separate = !superCombat.isSelected() && !allStats;
		attackRow.setVisible(separate);
		strengthRow.setVisible(separate);
		if (rangedPotionRow != null)
		{
			rangedPotionRow.setVisible(!allStats);
			magicPotionRow.setVisible(!allStats);
		}
		revalidate();
	}

	private static final String HOW_TO_URL = "https://github.com/Sekzie/bis-finder/blob/main/docs/HOW-TO.md";
	private static final String FEEDBACK_URL = "https://forms.gle/gA3vfZt6hBVHGUHG8";

	/** Text of the About section (HTML, wrapped to the panel width). */
	private static final String ABOUT_TEXT = "<html><div style='width:" + WRAP_WIDTH + "px'>"
		+ "<b>What it does</b><br>"
		+ "BIS Finder looks at your bank, inventory and worn gear and finds the best setup against the monster you pick, "
		+ "using only items you own. Goals: Balanced (most kills per hour), Max DPS (fastest kill) or Max defence (least damage per second). "
		+ "The maths follows the OSRS Wiki DPS calculator.<br><br>"
		+ "<b>Careful when picking options</b><br>"
		+ "&bull; Open your bank once so your items are known (they're remembered after that).<br>"
		+ "&bull; Results assume a super combat, a ranging potion, your best magic boost and your best prayers, kept up for "
		+ "the whole fight. Change them in the Boosts section.<br>"
		+ "&bull; Tick Slayer task only if you're on task: it decides the slayer helm bonus.<br>"
		+ "&bull; Defence reduction assumes those specs all land before the fight starts.<br>"
		+ "&bull; Spec planner (Goal section) compares every way to spend your spec energy, up to Max specs, by average kill "
		+ "time, counting the chance each defence spec misses, and shows the time each spec saves. "
		+ "It starts each kill with the energy you set and uses the energy that comes back on longer kills. With Balanced and Max DPS, "
		+ "the setup shown is the best one on average with its plan, wearing a Lightbearer if you own one and "
		+ "it helps. Untick it for the plain best setup.<br>"
		+ "&bull; Check the Phase and Raid settings: they change the monster's stats.<br>"
		+ "&bull; Ticks like Mark of Darkness, Charge and the fragments only count if you really use or have them.<br><br>"
		+ "<b>Notes</b><br>"
		+ "&bull; Only gear you have the levels to wear is used (see the plugin settings).<br>"
		+ "&bull; Don't want an item suggested? Right-click it in your results, or add it under Never use.<br>"
		+ "&bull; Where a monster calls for protective gear (a mirror shield for basilisks, boots for Karuulm's floor), it's "
		+ "worn even though something else does more damage. To go without, fix that slot in Overrides.<br>"
		+ "&bull; Ammo and darts: the best you own is used. To save rare ammo, fix Ammo (used by weapons that can fire "
		+ "it, or Free/Charged ammo for weapons like the Bowfa that use none) or Darts (blowpipe) in Overrides. Tick "
		+ "\"Wear it on every style\" to keep that ammo on for a weapon switch.<br>"
		+ "&bull; With prayers on, a free ammo slot gets your best prayer blessing (a Rada's blessing first).<br>"
		+ "&bull; Weapon switch (Goal section) adds the best weapon of another style to swap to in the same armour.<br>"
		+ "&bull; Show in bank opens a bank tab with just the setup's items. Inventory Setups copies the setup for that "
		+ "plugin: choose Import there and paste.<br>"
		+ "&bull; Monster variants with identical stats are listed once (e.g. a wyrm idle or attacking). Boss phases are listed "
		+ "apart, and the times and spec plan then cover only that phase's HP.<br>"
		+ "&bull; Uncharged and broken items count as charged or repaired unless you turn that off in the settings.<br>"
		+ "&bull; Damage taken counts regular attacks, and minions like the God Wars bodyguards. Attacks you can dodge aren't "
		+ "counted. Two numbers mean the wiki doesn't say how often a monster uses each attack.<br>"
		+ "&bull; DPS after specs and TTK with specs show what the spec plan adds; the other numbers are without specs, "
		+ "like the wiki calculator.<br>"
		+ "&bull; This is a beta: if a number looks off, please use Send Feedback.<br><br>"
		+ "<b>Thanks</b><br>"
		+ "A big thank you to the <b>OSRS Wiki</b> and the <b>Wiki DPS calculator</b> team for the item and monster data "
		+ "and the formulas that make this plugin possible. Visit them:"
		+ "</div></html>";

	/** A clickable, underlined link that opens in the browser. */
	private static JPanel link(String text, String url)
	{
		JLabel l = small("<html><u>" + text + "</u></html>");
		l.setForeground(ColorScheme.BRAND_ORANGE);
		l.setToolTipText(url);
		l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		l.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				LinkBrowser.browse(url);
			}
		});
		JPanel row = left(l);
		row.setBorder(BorderFactory.createEmptyBorder(3, 6, 0, 0));
		return row;
	}

	/** A full-width button that opens a web page. */
	private static JPanel linkButton(String text, String tip, String url)
	{
		JButton b = new JButton(text);
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setToolTipText(tip);
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		b.addActionListener(e -> LinkBrowser.browse(url));
		JPanel row = new JPanel(new BorderLayout());
		row.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
		row.add(b, BorderLayout.CENTER);
		return row;
	}

	/** Bottom of the panel: version, the How-To button, an About section and the Send Feedback button, evenly stacked. */
	private static JPanel footer()
	{
		JPanel footer = new JPanel();
		footer.setLayout(new BoxLayout(footer, BoxLayout.Y_AXIS));
		footer.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(1, 0, 0, 0, ColorScheme.MEDIUM_GRAY_COLOR),
			BorderFactory.createEmptyBorder(6, 0, 0, 0)));

		JLabel version = small("Version: " + version() + " (beta)");
		version.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		JPanel versionRow = left(version);

		JLabel aboutText = small(ABOUT_TEXT);
		JPanel aboutPanel = new JPanel();
		aboutPanel.setLayout(new BoxLayout(aboutPanel, BoxLayout.Y_AXIS));
		aboutPanel.add(left(aboutText));
		aboutPanel.add(link("OSRS Wiki", "https://oldschool.runescape.wiki"));
		aboutPanel.add(link("Wiki DPS calculator", "https://tools.runescape.wiki/osrs-dps/"));
		aboutPanel.add(link("DPS calculator team (Weird Gloop)", "https://github.com/weirdgloop/osrs-dps-calc"));
		aboutText.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		Collapsible about = new Collapsible("About", aboutPanel, false);
		// a closed section keeps a gap under its title, which would show between these buttons
		((BorderLayout) about.getLayout()).setVgap(0);
		aboutPanel.setBorder(BorderFactory.createEmptyBorder(4, 2, 2, 2));
		about.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));

		JPanel howToRow = linkButton("Instructions / How-To", "How to use BIS Finder, with pictures (opens in your browser)", HOW_TO_URL);
		JPanel feedbackRow = linkButton("Send Feedback", "Report a bug or suggest an idea (opens a Google Form in your browser)", FEEDBACK_URL);

		for (JComponent c : new JComponent[]{versionRow, howToRow, about, feedbackRow})
		{
			c.setAlignmentX(LEFT_ALIGNMENT);
			footer.add(c);
		}
		return footer;
	}

	/** The plugin version from version.properties ("dev" if it can't be read). */
	private static String version()
	{
		try (InputStream in = BisFinderPanel.class.getResourceAsStream("/com/bisfinder/version.properties"))
		{
			if (in != null)
			{
				Properties pr = new Properties();
				pr.load(in);
				String v = pr.getProperty("version", "").trim();
				if (!v.isEmpty())
				{
					return v;
				}
			}
		}
		catch (IOException e)
		{
			// fall through
		}
		return "dev";
	}

	/** Red for the Reset All button, so it doesn't get pressed by mistake. */
	private static final Color RESET_RED = new Color(170, 40, 40);

	/** The settings a new install starts with. */
	private static final BisFinderConfig DEFAULTS = new BisFinderConfig()
	{
	};

	private static final String RESET_WARNING = "<html><div style='width:220px'>"
		+ "Resetting will set everything in the panel back to off / unselected: the monster, goal, spell and buffs, raid "
		+ "settings, defence reductions, overrides and the Never use list. The spec planner goes back on, and potions and prayers back to the best "
		+ "you can use. Your results will be cleared too.<br><br>"
		+ "Your saved bank items are kept.<br><br>Reset everything?</div></html>";

	/** Solid-coloured button with white text that lightens on hover. */
	private static void colour(JButton b, Color c)
	{
		b.setBackground(c);
		b.setForeground(Color.WHITE);
		b.setFocusPainted(false);
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		b.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				b.setBackground(c.brighter());
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				b.setBackground(c);
			}
		});
	}

	/** A label + dropdown row. */
	private static JPanel row(String label, JComboBox<?> box)
	{
		box.setFont(FontManager.getRunescapeSmallFont());
		JPanel p = new JPanel(new BorderLayout(4, 0));
		JLabel l = small(label);
		l.setPreferredSize(new Dimension(84, l.getPreferredSize().height));
		p.add(l, BorderLayout.WEST);
		p.add(box, BorderLayout.CENTER);
		p.setBorder(BorderFactory.createEmptyBorder(1, 0, 1, 0));
		return p;
	}

	/** A whole-number spinner starting at 0. */
	private static JSpinner spinner(int min, int max)
	{
		return new JSpinner(new SpinnerNumberModel(0, min, max, 1));
	}

	/** Adds a label and its number box to a grid with two of them on each line. */
	private static void addNumber(JPanel grid, int column, int line, String label, JSpinner box)
	{
		GridBagConstraints c = new GridBagConstraints();
		c.gridx = column * 2;
		c.gridy = line;
		c.anchor = GridBagConstraints.WEST;
		c.insets = new Insets(1, column * 8, 1, 4);
		grid.add(small(label), c);

		// less empty space around the number, so every one fits
		JFormattedTextField text = ((JSpinner.DefaultEditor) box.getEditor()).getTextField();
		text.putClientProperty("JTextField.padding", new Insets(0, 2, 0, 2));
		int digits = String.valueOf(((SpinnerNumberModel) box.getModel()).getMaximum()).length();
		FontMetrics font = text.getFontMetrics(text.getFont());
		int widest = "0123456789".chars().map(font::charWidth).max().orElse(0);
		Dimension size = new Dimension(digits * widest + SPINNER_EXTRA_WIDTH, box.getPreferredSize().height);
		box.setPreferredSize(size);
		box.setMinimumSize(size);
		c.gridx++;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(1, 0, 1, 0);
		grid.add(box, c);
	}

	/** A label in RuneLite's small font. */
	private static JLabel small(String s)
	{
		JLabel l = new JLabel(s);
		l.setFont(FontManager.getRunescapeSmallFont());
		return l;
	}

	/** Wraps a component so it sits at the left of its row. */
	private static JPanel left(Component c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.add(c, BorderLayout.WEST);
		return p;
	}

	/** Refills the monster list from the search text and Bosses only, keeping the selection if it's still listed. */
	private void filter()
	{
		String q = search.getText().trim().toLowerCase();
		Monster previous = (Monster) monsterBox.getSelectedItem();
		DefaultComboBoxModel<Monster> model = new DefaultComboBoxModel<>();
		for (Monster m : allMonsters)
		{
			if (onlyTask ? SlayerTask.covers(task, m)
				: (!bossesOnly.isSelected() || m.bo) && (q.isEmpty() || m.displayName().toLowerCase().contains(q)))
			{
				model.addElement(m);
			}
		}
		monsterBox.setModel(model);
		if (previous != null && model.getIndexOf(previous) >= 0)
		{
			monsterBox.setSelectedItem(previous);
		}
		else if (q.isEmpty() || model.getSize() == 0)
		{
			// nothing picked yet: start blank instead of on the first monster in the list
			monsterBox.setSelectedItem(null);
		}
		monsterChanged();
	}

	/** The monster the ticks and phase were last set for: the player's own choices stay until it's another one. */
	private Monster settingsFor;

	/** Updates everything that depends on the monster: header note, slayer / wilderness ticks, phases, melee specs. */
	private void monsterChanged()
	{
		Monster m = (Monster) monsterBox.getSelectedItem();
		if (monsterSection != null)
		{
			String name = m == null ? "(none selected)" : m.levelName().length() <= 22 ? m.levelName() : m.displayName();
			monsterBox.setToolTipText(m == null ? null : m.mergedNote());
			monsterSection.setClosedNote(name.length() > 22 ? name.substring(0, 21) + "..." : name);
			// no monster yet: say so even while the section is open
			monsterSection.setOpenNote(m == null ? "(none selected)" : "");
		}
		if (m != null && m == settingsFor)
		{
			return; // only the search changed
		}
		settingsFor = m;
		if (m == null)
		{
			onTask.setSelected(false);
			wilderness.setSelected(false);
			wilderness.setEnabled(false);
			forinthryRow.setVisible(false);
			raidPanel.setVisible(false);
			setPhases(m);
			setMeleeSpecs(true);
			saveState();
			return;
		}
		onTask.setSelected(taskCheck.test(m));
		onTask.setEnabled(m.sl);
		// only revenants are affected by Forinthry surge
		forinthryRow.setVisible(m.n.startsWith("Revenant"));
		wilderness.setSelected(wildernessCheck.test(m));
		// only monsters that can be fought in the Wilderness
		wilderness.setEnabled(m.inWilderness());
		if (!m.inWilderness())
		{
			wilderness.setSelected(false);
		}
		raidPanel.setVisible(m.isRaid());
		setPhases(m);
		setMeleeSpecs(DpsCalc.meleeSpecsCanHit(m));
		boolean toa = m.tagged("toa");
		invocation.setEnabled(toa);
		pathLevel.setEnabled(toa && m.tagged("toaPath"));
		challengeMode.setEnabled(m.has("xerician"));
		saveState();
	}

	/** Short "Max DPS, Auto prayer" text for the collapsed Goal header. */
	private String goalSummary()
	{
		Optimizer.Goal g = (Optimizer.Goal) goal.getSelectedItem();
		String gs = g == Optimizer.Goal.BALANCED ? "Balanced" : g == Optimizer.Goal.MAX_DEFENCE ? "Max defence" : "Max DPS";
		DefenceCalc.Protect pr = (DefenceCalc.Protect) protect.getSelectedItem();
		String ps;
		switch (pr == null ? DefenceCalc.Protect.AUTO : pr)
		{
			case NONE:
				ps = "no prayer";
				break;
			case MELEE:
				ps = "Melee";
				break;
			case RANGED:
				ps = "Missiles";
				break;
			case MAGIC:
				ps = "Magic";
				break;
			case SWITCH:
				ps = "switching";
				break;
			default:
				ps = "Auto prayer";
				break;
		}
		return gs + ", " + ps;
	}

	/** Greys out the defence reductions (and ignores them) for monsters melee specs can't hit. */
	private void setMeleeSpecs(boolean canHit)
	{
		meleeSpecsCanHit = canHit;
		for (JSpinner sp : new JSpinner[]{dwh, elderMaul, bgs, arclight})
		{
			sp.setEnabled(canHit);
		}
		if (reduceSection != null)
		{
			reduceSection.setToolTipText(canHit ? "Special attacks that have already landed (DWH, Elder maul, BGS, Arclight): treated as guaranteed"
				: "These melee special attacks can't hit this monster, so they're ignored");
		}
		reduceNote.run();
	}

	/** Fills the Phase dropdown for this monster (hidden when it has no phases). */
	private void setPhases(Monster m)
	{
		if (phaseRow == null)
		{
			return;
		}
		String keep = pendingPhase != null ? pendingPhase : (String) phase.getSelectedItem();
		String[] list = m == null ? new String[0] : Target.phasesFor(m);
		boolean was = restoring;
		restoring = true;
		phase.setModel(new DefaultComboBoxModel<>(list));
		if (keep != null && Arrays.asList(list).contains(keep))
		{
			phase.setSelectedItem(keep);
		}
		restoring = was;
		if (m != null)
		{
			pendingPhase = null;
		}
		phaseRow.setVisible(list.length > 0);
		revalidate();
	}

	/**
	 * Sets the prayer dropdowns from the saved settings; {@code save} stores a new choice
	 * (config key, value) so it's remembered next time.
	 */
	public void initPrayers(BisFinderConfig config, BiConsumer<String, Object> save)
	{
		this.boostSave = save;
		this.settings = config;
		meleePrayer.setSelectedItem(config.meleePrayer());
		rangedPrayer.setSelectedItem(config.rangedPrayer());
		magicPrayer.setSelectedItem(config.magicPrayer());
		superCombat.setSelected(config.superCombat());
		smellingSalts.setSelected(config.smellingSalts());
		overload.setSelected(config.overload() && !config.smellingSalts());
		if (smellingSalts.isSelected() || overload.isSelected())
		{
			superCombat.setSelected(false);
		}
		attackPotion.setSelectedItem(config.attackPotion());
		strengthPotion.setSelectedItem(config.strengthPotion());
		updatePotionRows();
		rangedPotion.setSelectedItem(config.rangedPotion());
		magicPotion.setSelectedItem(config.magicPotion());
		for (JCheckBox box : new JCheckBox[]{superCombat, smellingSalts, overload})
		{
			box.addActionListener(e ->
			{
				save.accept("superCombat", superCombat.isSelected());
				save.accept("smellingSalts", smellingSalts.isSelected());
				save.accept("overload", overload.isSelected());
			});
		}
		attackPotion.addActionListener(e -> save.accept("attackPotion", attackPotion.getSelectedItem()));
		strengthPotion.addActionListener(e -> save.accept("strengthPotion", strengthPotion.getSelectedItem()));
		rangedPotion.addActionListener(e -> save.accept("rangedPotion", rangedPotion.getSelectedItem()));
		magicPotion.addActionListener(e -> save.accept("magicPotion", magicPotion.getSelectedItem()));
		meleePrayer.addActionListener(e -> save.accept("meleePrayer", meleePrayer.getSelectedItem()));
		rangedPrayer.addActionListener(e -> save.accept("rangedPrayer", rangedPrayer.getSelectedItem()));
		magicPrayer.addActionListener(e -> save.accept("magicPrayer", magicPrayer.getSelectedItem()));
	}

	/**
	 * Restores the panel from the saved state and remembers every later change.
	 * The state is a small "key=value" list (see {@link #stateString()}).
	 */
	public void initState(String saved, Consumer<String> save)
	{
		restoring = true;
		try
		{
			Properties pr = new Properties();
			if (saved != null && !saved.isEmpty())
			{
				pr.load(new StringReader(saved));
			}
			bossesOnly.setSelected(Boolean.parseBoolean(pr.getProperty("bossesOnly", "true")));
			String savedPhase = pr.getProperty("phase", "");
			pendingPhase = savedPhase.isEmpty() ? null : savedPhase;
			search.setText("");
			filter();
			String monster = pr.getProperty("monster", "");
			if (!monster.isEmpty())
			{
				for (Monster m : allMonsters)
				{
					if (m.matches(monster))
					{
						if (!m.bo)
						{
							bossesOnly.setSelected(false);
							filter();
						}
						monsterBox.setSelectedItem(m);
						break;
					}
				}
			}
			onTask.setSelected(Boolean.parseBoolean(pr.getProperty("onTask", String.valueOf(onTask.isSelected()))));
			wilderness.setSelected(wilderness.isEnabled()
				&& Boolean.parseBoolean(pr.getProperty("wilderness", String.valueOf(wilderness.isSelected()))));
			goal.setSelectedItem(enumOr(Optimizer.Goal.class, pr.getProperty("goal"), Optimizer.Goal.BALANCED));
			protect.setSelectedItem(enumOr(DefenceCalc.Protect.class, pr.getProperty("protect"), DefenceCalc.Protect.AUTO));
			weaponSwitch.setSelectedItem(pr.getProperty("weaponSwitch", "None"));
			minDps.setValue(intOr(pr.getProperty("minDps"), 75));
			partySize.setValue(intOr(pr.getProperty("partySize"), 1));
			invocation.setValue(intOr(pr.getProperty("invocation"), 300));
			pathLevel.setValue(intOr(pr.getProperty("pathLevel"), 0));
			challengeMode.setSelected(Boolean.parseBoolean(pr.getProperty("cm", "false")));
			specPlanner.setSelected(Boolean.parseBoolean(pr.getProperty("specPlanner", "true")));
			int savedMax = intOr(pr.getProperty("maxSpecs"), START_SPECS);
			if (savedMax == 4 && pr.getProperty("specEnergy") == null)
			{
				savedMax = SpecPlanner.MAX_SPECS; // 4 was the highest (and the default) before energy came back during a kill
			}
			maxSpecs.setValue(Math.max(1, Math.min(SpecPlanner.MAX_SPECS, savedMax)));
			specEnergy.setValue(Math.max(0, Math.min(100, intOr(pr.getProperty("specEnergy"), 100))));
			dwh.setValue(intOr(pr.getProperty("dwh"), 0));
			elderMaul.setValue(intOr(pr.getProperty("elderMaul"), 0));
			bgs.setValue(intOr(pr.getProperty("bgs"), 0));
			arclight.setValue(intOr(pr.getProperty("arclight"), 0));
			Spell savedSpell = enumOr(Spell.class, pr.getProperty("spell"), null);
			// checkbox first: setting the dropdown refreshes the section's "(active)" note
			markOfDarkness.setSelected(Boolean.parseBoolean(pr.getProperty("markOfDarkness", "false")));
			charge.setSelected(Boolean.parseBoolean(pr.getProperty("charge", "false")));
			sunfireRunes.setSelected(Boolean.parseBoolean(pr.getProperty("sunfireRunes", "false")));
			fragmentWind.setSelected(Boolean.parseBoolean(pr.getProperty("fragmentWind", "false")));
			fragmentWater.setSelected(Boolean.parseBoolean(pr.getProperty("fragmentWater", "false")));
			fragmentEarth.setSelected(Boolean.parseBoolean(pr.getProperty("fragmentEarth", "false")));
			fragmentFire.setSelected(Boolean.parseBoolean(pr.getProperty("fragmentFire", "false")));
			forinthrySurge.setSelected(Boolean.parseBoolean(pr.getProperty("forinthrySurge", "false")));
			spell.setSelectedIndex(savedSpell == null ? 0 : savedSpell.ordinal() + 1);
			Map<Integer, Integer> locks = new HashMap<>();
			for (String part : pr.getProperty("locks", "").split(","))
			{
				String[] kv = part.split(":");
				if (kv.length == 2)
				{
					locks.put(intOr(kv[0], -1), intOr(kv[1], -1));
				}
			}
			overrides.setPendingLocks(locks);
			neverUse.setNames(Arrays.asList(pr.getProperty("neverUse", "").split("\\|")));
		}
		catch (IOException | RuntimeException e)
		{
			// a broken saved state just means starting blank
		}
		finally
		{
			restoring = false;
		}
		this.stateSave = save;

		// remember every change from now on
		ActionListener act = e -> saveState();
		for (AbstractButton b : new AbstractButton[]{bossesOnly, onTask, wilderness, challengeMode, specPlanner, markOfDarkness, charge, sunfireRunes,
			fragmentWind, fragmentWater, fragmentEarth, fragmentFire, forinthrySurge})
		{
			b.addActionListener(act);
		}
		goal.addActionListener(act);
		spell.addActionListener(act);
		phase.addActionListener(act);
		protect.addActionListener(act);
		weaponSwitch.addActionListener(act);
		for (JSpinner sp : new JSpinner[]{minDps, maxSpecs, specEnergy, partySize, invocation, pathLevel, dwh, elderMaul, bgs, arclight})
		{
			sp.addChangeListener(e -> saveState());
		}
		overrides.setOnChange(this::saveState);
	}

	/** A saved enum value, or the fallback if it's missing or no longer exists. */
	private static <E extends Enum<E>> E enumOr(Class<E> type, String name, E fallback)
	{
		try
		{
			return name == null ? fallback : Enum.valueOf(type, name);
		}
		catch (IllegalArgumentException e)
		{
			return fallback;
		}
	}

	/** A saved number, or the fallback if it's missing or unreadable. */
	private static int intOr(String s, int fallback)
	{
		try
		{
			return s == null ? fallback : Integer.parseInt(s.trim());
		}
		catch (NumberFormatException e)
		{
			return fallback;
		}
	}

	/** Every panel choice (except potions and prayers, saved separately) as a Properties string. */
	private String stateString()
	{
		Properties pr = new Properties();
		Monster m = (Monster) monsterBox.getSelectedItem();
		pr.setProperty("monster", m == null ? "" : m.key());
		pr.setProperty("bossesOnly", String.valueOf(bossesOnly.isSelected()));
		pr.setProperty("onTask", String.valueOf(onTask.isSelected()));
		pr.setProperty("wilderness", String.valueOf(wilderness.isSelected()));
		pr.setProperty("goal", ((Optimizer.Goal) goal.getSelectedItem()).name());
		pr.setProperty("protect", ((DefenceCalc.Protect) protect.getSelectedItem()).name());
		pr.setProperty("weaponSwitch", String.valueOf(weaponSwitch.getSelectedItem()));
		pr.setProperty("minDps", String.valueOf(minDps.getValue()));
		pr.setProperty("partySize", String.valueOf(partySize.getValue()));
		pr.setProperty("invocation", String.valueOf(invocation.getValue()));
		pr.setProperty("pathLevel", String.valueOf(pathLevel.getValue()));
		pr.setProperty("cm", String.valueOf(challengeMode.isSelected()));
		pr.setProperty("specPlanner", String.valueOf(specPlanner.isSelected()));
		pr.setProperty("maxSpecs", String.valueOf(maxSpecs.getValue()));
		pr.setProperty("specEnergy", String.valueOf(specEnergy.getValue()));
		pr.setProperty("dwh", String.valueOf(dwh.getValue()));
		pr.setProperty("elderMaul", String.valueOf(elderMaul.getValue()));
		pr.setProperty("bgs", String.valueOf(bgs.getValue()));
		pr.setProperty("arclight", String.valueOf(arclight.getValue()));
		pr.setProperty("spell", selectedSpell() == null ? "" : selectedSpell().name());
		pr.setProperty("markOfDarkness", String.valueOf(markOfDarkness.isSelected()));
		pr.setProperty("phase", phase.getSelectedItem() == null ? "" : (String) phase.getSelectedItem());
		pr.setProperty("charge", String.valueOf(charge.isSelected()));
		pr.setProperty("sunfireRunes", String.valueOf(sunfireRunes.isSelected()));
		pr.setProperty("fragmentWind", String.valueOf(fragmentWind.isSelected()));
		pr.setProperty("fragmentWater", String.valueOf(fragmentWater.isSelected()));
		pr.setProperty("fragmentEarth", String.valueOf(fragmentEarth.isSelected()));
		pr.setProperty("fragmentFire", String.valueOf(fragmentFire.isSelected()));
		pr.setProperty("forinthrySurge", String.valueOf(forinthrySurge.isSelected()));
		StringBuilder locks = new StringBuilder();
		overrides.lockIds().forEach((slot, id) -> locks.append(slot).append(':').append(id).append(','));
		pr.setProperty("locks", locks.toString());
		pr.setProperty("neverUse", String.join("|", neverUse.names()));
		StringWriter w = new StringWriter();
		try
		{
			pr.store(w, null);
		}
		catch (IOException e)
		{
			return "";
		}
		return w.toString();
	}

	/** Saves the panel's choices, unless they're being filled in by code. */
	private void saveState()
	{
		if (!restoring)
		{
			stateSave.accept(stateString());
		}
	}

	/**
	 * Asks before resetting, unless the player ticked "Don't show this again" (it can be turned back on in the
	 * plugin settings under "Ask before Reset All").
	 */
	private void confirmAndReset()
	{
		if (settings != null && !settings.confirmReset())
		{
			resetAll();
			return;
		}
		JCheckBox dontAsk = new JCheckBox("Don't show this again");
		dontAsk.setFont(FontManager.getRunescapeSmallFont());
		Object[] message = {RESET_WARNING, dontAsk};
		int answer = JOptionPane.showConfirmDialog(this, message, "Reset All",
			JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
		if (answer != JOptionPane.YES_OPTION)
		{
			return;
		}
		if (dontAsk.isSelected())
		{
			boostSave.accept("confirmReset", false);
		}
		resetAll();
	}

	/** Everything back to a fresh start: no monster, the default boosts, no reductions, no overrides, no results. */
	private void resetAll()
	{
		restoring = true;
		try
		{
			search.setText("");
			bossesOnly.setSelected(true);
			monsterBox.setSelectedItem(null);
			filter();
			onTask.setSelected(false);
			wilderness.setSelected(false);
			goal.setSelectedItem(Optimizer.Goal.BALANCED);
			protect.setSelectedItem(DefenceCalc.Protect.AUTO);
			weaponSwitch.setSelectedItem("None");
			minDps.setValue(75);
			superCombat.setSelected(DEFAULTS.superCombat());
			smellingSalts.setSelected(DEFAULTS.smellingSalts());
			overload.setSelected(DEFAULTS.overload());
			attackPotion.setSelectedItem(DEFAULTS.attackPotion());
			strengthPotion.setSelectedItem(DEFAULTS.strengthPotion());
			rangedPotion.setSelectedItem(DEFAULTS.rangedPotion());
			magicPotion.setSelectedItem(DEFAULTS.magicPotion());
			meleePrayer.setSelectedItem(DEFAULTS.meleePrayer());
			rangedPrayer.setSelectedItem(DEFAULTS.rangedPrayer());
			magicPrayer.setSelectedItem(DEFAULTS.magicPrayer());
			updatePotionRows();
			partySize.setValue(1);
			invocation.setValue(300);
			pathLevel.setValue(0);
			challengeMode.setSelected(false);
			specPlanner.setSelected(true);
			maxSpecs.setValue(START_SPECS);
			specEnergy.setValue(100);
			dwh.setValue(0);
			elderMaul.setValue(0);
			bgs.setValue(0);
			arclight.setValue(0);
			markOfDarkness.setSelected(false);
			charge.setSelected(false);
			sunfireRunes.setSelected(false);
			fragmentWind.setSelected(false);
			fragmentWater.setSelected(false);
			fragmentEarth.setSelected(false);
			fragmentFire.setSelected(false);
			forinthrySurge.setSelected(false);
			spell.setSelectedIndex(0);
			overrides.reset();
			neverUse.setNames(Collections.emptyList());
			onlyTask = false;
			tabs.removeAll();
			results.removeAll();
			shownGroup = null;
			summary.setText(" ");
		}
		finally
		{
			restoring = false;
		}
		// checkbox changes made in code don't notify listeners, so save the boosts explicitly
		boostSave.accept("superCombat", DEFAULTS.superCombat());
		boostSave.accept("smellingSalts", DEFAULTS.smellingSalts());
		boostSave.accept("overload", DEFAULTS.overload());
		saveState();
		revalidate();
		repaint();
	}

	/** Gives the slot-override and Never use dropdowns the player's current items. */
	public void setOwnedItems(List<Gear> owned)
	{
		overrides.setOwned(owned);
		neverUse.setOwned(owned);
	}

	/** The status line under the button (bank state, skipped items, ...). */
	public void setStatus(String text)
	{
		taskStatus = false;
		// wrapped to the panel width so long messages don't run off the side
		status.setText(text == null || text.trim().isEmpty() ? " "
			: "<html><div style='width:" + WRAP_WIDTH + "px'>" + text + "</div></html>");
	}

	/** A one-off message in place of the result summary, e.g. "Log in first.". */
	public void showMessage(String text)
	{
		summary.setText("<html><div style='width:" + WRAP_WIDTH + "px'>" + text + "</div></html>");
	}

	/**
	 * Shows one tab per combat style and opens the one with the highest DPS, or for the same monster as before, the one the
	 * player picked.
	 */
	public void showResults(Monster m, Map<Optimizer.Group, Optimizer.Result> byGroup, Map<Optimizer.Group, String> assumptions,
		Map<Integer, Gear> locks)
	{
		if (m != shownMonster)
		{
			shownGroup = null;
			shownMonster = m;
		}
		tabs.removeAll();
		results.removeAll();
		ButtonGroup group = new ButtonGroup();
		Optimizer.Group best = null;
		Map<Optimizer.Group, JToggleButton> buttons = new EnumMap<>(Optimizer.Group.class);
		for (Optimizer.Group g : Optimizer.Group.values())
		{
			Optimizer.Result r = byGroup.get(g);
			JToggleButton b = new JToggleButton(g.label);
			b.setFont(FontManager.getRunescapeSmallFont());
			group.add(b);
			tabs.add(b);
			buttons.put(g, b);
			if (r == null || r.eval.dps <= 0)
			{
				b.setEnabled(false);
				b.setToolTipText("No usable " + g.label.toLowerCase() + " setup");
				continue;
			}
			b.setToolTipText(String.format("%.3f DPS", r.eval.dps));
			results.add(new ResultView(r, assumptions.get(g), locks, specPlan.used, specPlan.label, itemManager, spriteManager,
				bankAction, r2 -> exportAction.accept(m, r2), other -> showGoal(other, g), item -> neverUse(item, g)), g.name());
			b.addActionListener(e ->
			{
				cards.show(results, g.name());
				shownGroup = g;
				// the area resizes to the newly shown tab
				results.revalidate();
				revalidate();
				repaint();
			});
			if (best == null || r.eval.dps > byGroup.get(best).eval.dps)
			{
				best = g;
			}
		}
		if (best == null)
		{
			showMessage("No usable setup found for " + m.displayName() + "." + (m.nt == null ? "" : " " + m.nt));
		}
		else
		{
			// same monster, other settings: stay on the tab you were looking at (e.g. Magic)
			Optimizer.Group show = best;
			Optimizer.Result kept = shownGroup == null ? null : byGroup.get(shownGroup);
			if (kept != null && kept.eval.dps > 0)
			{
				show = shownGroup;
			}
			buttons.get(show).setSelected(true);
			cards.show(results, show.name());
			// two lines, wrapped to the panel width, so long monster names don't run off the side
			summary.setText(String.format("<html><div style='width:%dpx'>Best vs %s:<br><font color='#4cd137'>%s, %.3f DPS</font></div></html>",
				WRAP_WIDTH, m.levelName(), best.label, byGroup.get(best).eval.dps));
		}
		tabs.revalidate();
		results.revalidate();
		repaint();
	}
}
