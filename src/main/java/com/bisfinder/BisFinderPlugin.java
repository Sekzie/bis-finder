package com.bisfinder;

import com.bisfinder.calc.Food;
import com.bisfinder.calc.Gear;
import com.bisfinder.calc.Optimizer;
import com.bisfinder.calc.PlayerSetup;
import com.bisfinder.calc.Slots;
import com.bisfinder.calc.Target;
import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.bisfinder.data.Monster;
import com.bisfinder.data.SlayerTask;
import com.bisfinder.ui.BisFinderPanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsConfig;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.banktags.BankTagsService;
import net.runelite.client.plugins.banktags.TagManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Text;

/**
 * BIS Finder: reads the player's bank, inventory and worn gear and works out the best loadout against a chosen
 * monster using only owned items. The maths lives in {@code calc}, the bundled item and monster data in
 * {@code data}, and the side panel in {@code ui}.
 */
@Slf4j
@PluginDependency(BankTagsPlugin.class)
@PluginDescriptor(
	name = "BIS Finder",
	description = "Best-in-slot gear for any monster, from your bank",
	tags = {"bis", "dps", "gear", "setup", "boss", "bank", "pvm", "loadout", "tank", "spec"}
)
public class BisFinderPlugin extends Plugin
{
	private static final String BANK_KEY = "bankItems";
	/** The bank tag that shows the setup sent with "Show in bank" (not saved: registered while the plugin runs). */
	/** Item params holding wear requirements: (skill, level) pairs. */
	private static final int[][] REQ_PARAMS = {{434, 436}, {435, 437}};
	/** Wiki slot names by RuneLite equipment slot index. */
	private static final String[] SLOT_NAMES = {"head", "cape", "neck", "weapon", "body", "shield", null, "legs", null,
		"hands", "feet", null, "ring", "ammo"};

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ItemManager itemManager;

	@Inject
	private SpriteManager spriteManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private BisFinderConfig config;

	@Inject
	private Gson gson;

	@Inject
	private BankTagsService bankTagsService;

	@Inject
	private TagManager tagManager;

	@Inject
	private PluginManager pluginManager;

	@Inject
	private EventBus eventBus;

	private GameData data;
	/** Own thread so a long search never blocks the client or other plugins. */
	private ExecutorService executor;
	/** Runs the three combat styles' searches at the same time. */
	private ExecutorService searchPool;
	private BisFinderPanel panel;
	private NavigationButton navButton;

	/** Item ids last seen in the bank (also saved per account so it survives restarts). */
	private final Set<Integer> bankIds = new LinkedHashSet<>();
	/** Items in the last calculation skipped because the player can't wear them yet. */
	private int lastSkipped;
	/** Items in the last calculation whose stats came from RuneLite (not in the bundled data yet). */
	private int lastFromRuneLite;
	/** The bank tab for "Show in bank" (client thread only, but for {@link BankTab#forget}). */
	private BankTab bankTab;
	/** Item ids the BIS Finder bank tag shows. */
	private volatile Set<Integer> bankTagItems = Collections.emptySet();
	/** "Show in bank" was pressed while the bank was closed: open the tag when the bank opens (client thread only). */
	private boolean openTagWhenBankOpens;
	/** Whether the bank interface is open (client thread only). */
	private boolean bankOpen;
	/** Logged in (or hopped) since the saved bank was last read (client thread only). */
	private boolean newLogin = true;
	/** Items the "Dude, Where's My Stuff?" plugin says are stored outside the bank, and where (client thread only). */
	private Map<Integer, String> storedItems = Collections.emptyMap();

	/** The plugin's settings, for injection. */
	@Provides
	BisFinderConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BisFinderConfig.class);
	}

	@Override
	protected void startUp()
	{
		data = new GameData(gson);
		executor = Executors.newSingleThreadExecutor(r ->
		{
			Thread t = new Thread(r, "bis-finder");
			t.setDaemon(true);
			return t;
		});
		searchPool = Executors.newFixedThreadPool(Optimizer.Group.values().length, r ->
		{
			Thread t = new Thread(r, "bis-finder-search");
			t.setDaemon(true);
			return t;
		});
		panel = new BisFinderPanel(data.getMonsters(), itemManager, spriteManager,
			this::isOnTask, Monster::wildernessOnly, this::calculate);
		turnOnDefaultBoosts();
		panel.initPrayers(config, (key, value) -> configManager.setConfiguration(BisFinderConfig.GROUP, key, value));
		panel.initState(config.panelState(), state -> configManager.setConfiguration(BisFinderConfig.GROUP, "panelState", state));
		panel.setResultActions(this::showInBank, this::exportSetup);
		bankTab = new BankTab(bankTagsService, configManager.getConfig(BankTagsConfig.class));
		bankTab.forget(); // saved as the tab to reopen by a version from before it was shown only once
		tagManager.registerTag(BankTab.TAG, id -> bankTagItems.contains(id));
		navButton = NavigationButton.builder()
			.tooltip("BIS Finder")
			.icon(makeIcon())
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		// turned on while already logged in (e.g. just installed): there's no login event to wait for
		clientThread.invokeLater(this::refreshFromSavedBank);
		showSlayerTask();
	}

	/**
	 * Boosts used to start switched off, which made every result too low. Players from back then who never picked any get
	 * the new defaults, once: switching them all off after that is respected.
	 */
	private void turnOnDefaultBoosts()
	{
		if (config.boostsOnByDefault())
		{
			return;
		}
		if (BisFinderConfig.noBoosts(config))
		{
			for (String key : new String[]{"superCombat", "rangedPotion", "magicPotion", "meleePrayer", "rangedPrayer", "magicPrayer"})
			{
				configManager.unsetConfiguration(BisFinderConfig.GROUP, key);
			}
			configManager.setDefaultConfiguration(config, false);
		}
		configManager.setConfiguration(BisFinderConfig.GROUP, "boostsOnByDefault", true);
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		tagManager.unregisterTag(BankTab.TAG);
		clientThread.invokeLater(bankTab::close);
		executor.shutdownNow();
		searchPool.shutdownNow();
		clientThread.invokeLater(() ->
		{
			bankIds.clear();
			storedItems = Collections.emptyMap();
			bankOpen = false;
			openTagWhenBankOpens = false;
			newLogin = true;
		});
	}

	/**
	 * On login, use the bank list saved last time so the panel doesn't wait for the bank to be opened. LOGGED_IN also
	 * comes up after every loading screen, which changes nothing here.
	 */
	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			newLogin = true;
			storedItems = Collections.emptyMap();
			bankOpen = false; // no close event when the connection drops with the bank open
		}
		else if (state == GameState.LOGGED_IN && newLogin)
		{
			clientThread.invokeLater(this::refreshFromSavedBank);
		}
	}

	/** Fires once RuneLite has switched to this account's saved settings. */
	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		clientThread.invokeLater(this::refreshFromSavedBank);
		showSlayerTask();
	}

	/** Loads this account's saved bank list (client thread) and shows it in the panel. */
	private void refreshFromSavedBank()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		newLogin = false;
		bankIds.clear();
		loadSavedBank();
		askForStoredItems();
		int count = bankIds.size();
		List<Gear> owned = collectOwnedGear();
		SwingUtilities.invokeLater(() ->
		{
			panel.setStatus(count > 0
				? "Bank loaded: " + count + " items (from your last visit)."
				: "Bank not loaded yet. Open your bank to include it.");
			panel.setOwnedItems(owned);
		});
	}

	/** Remembers the bank's contents each time it changes (and saves them for next time). */
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() != InventoryID.BANK)
		{
			return;
		}
		bankIds.clear();
		bankIds.addAll(idsOf(event.getItemContainer()));
		configManager.setRSProfileConfiguration(BisFinderConfig.GROUP, BANK_KEY,
			bankIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
		int count = bankIds.size();
		List<Gear> owned = collectOwnedGear();
		SwingUtilities.invokeLater(() ->
		{
			panel.setStatus("Bank loaded: " + count + " items.");
			panel.setOwnedItems(owned);
		});
	}

	// ------------------------------------------------------------------ gear stored outside the bank

	/** Asks the "Dude, Where's My Stuff?" plugin what's stored where. It answers later this tick, if it's there. */
	private void askForStoredItems()
	{
		if (config.storedGear())
		{
			eventBus.post(StoredItems.request());
		}
		else
		{
			storedItems = Collections.emptyMap();
		}
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		Map<Integer, String> places = StoredItems.read(message);
		if (places == null || places.equals(storedItems) || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		storedItems = places;
		List<Gear> owned = collectOwnedGear();
		SwingUtilities.invokeLater(() -> panel.setOwnedItems(owned));
	}

	// ------------------------------------------------------------------ right-clicking a monster

	/** Adds "Find BIS setup" for the monsters under the cursor. */
	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		if (!config.rightClickMonster())
		{
			return;
		}
		Set<Monster> offered = new HashSet<>();
		for (MenuEntry entry : event.getMenuEntries())
		{
			NPC npc = entry.getNpc();
			NPCComposition looks = npc == null ? null : npc.getTransformedComposition();
			if (looks == null || looks.getName() == null || looks.getActions() == null
				|| !Arrays.asList(looks.getActions()).contains("Attack"))
			{
				continue;
			}
			Monster m = data.forNpc(looks.getId(), Text.removeTags(looks.getName()), npc.getCombatLevel());
			if (m != null && offered.add(m))
			{
				// just above Cancel, out of the way of the usual options
				client.getMenu().createMenuEntry(1)
					.setOption("Find BIS setup")
					.setTarget(entry.getTarget())
					.setType(MenuAction.RUNELITE)
					.onClick(e -> SwingUtilities.invokeLater(() ->
					{
						clientToolbar.openPanel(navButton);
						panel.find(m);
					}));
			}
		}
	}

	// ------------------------------------------------------------------ bank tab and Inventory Setups

	/** Shows a result's items in a bank tab now, or the next time the bank is opened. Once: closing the bank ends it. */
	private void showInBank(Optimizer.Result r)
	{
		List<Gear> items = r.allItems();
		clientThread.invokeLater(() ->
		{
			// the item's own id and its base id (client thread only), so placeholders and variants match too
			Set<Integer> ids = new HashSet<>();
			for (Gear g : items)
			{
				ids.add(g.displayId);
				ids.add(itemManager.canonicalize(g.displayId));
			}
			bankTagItems = ids;
			if (bankOpen)
			{
				long away = items.stream().filter(g -> g.storedAt != null).count();
				String status = openBankTag() ? "Showing the setup's " + (items.size() - away) + " items in your bank."
					+ (away > 0 ? " " + away + " more " + (away > 1 ? "are" : "is") + " stored elsewhere." : "")
					: "Turn on RuneLite's Bank Tags plugin to use Show in bank.";
				SwingUtilities.invokeLater(() -> panel.setStatus(status));
			}
			else
			{
				openTagWhenBankOpens = true;
				SwingUtilities.invokeLater(() -> panel.setStatus("Open your bank: the setup's items will be shown there."));
			}
		});
	}

	/** Notes the bank opening, and opens the tab asked for by "Show in bank" while it was closed. */
	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() != InterfaceID.BANKMAIN)
		{
			return;
		}
		bankOpen = true;
		bankTab.forget(); // in case another computer's settings still had it saved
		if (openTagWhenBankOpens)
		{
			openTagWhenBankOpens = false;
			clientThread.invokeLater(() ->
			{
				if (!openBankTag())
				{
					SwingUtilities.invokeLater(() -> panel.setStatus("Turn on RuneLite's Bank Tags plugin to use Show in bank."));
				}
			});
		}
	}

	/** Notes the bank closing. */
	@Subscribe
	public void onWidgetClosed(WidgetClosed event)
	{
		if (event.getGroupId() == InterfaceID.BANKMAIN)
		{
			bankOpen = false;
			bankTab.forget(); // the next time the bank opens, it's the player's own bank again
		}
	}

	/** Opens the BIS Finder bank tab (client thread); false if RuneLite's Bank Tags plugin is turned off. */
	private boolean openBankTag()
	{
		// opening a tag "works" even while Bank Tags is off, but then nothing filters the bank
		boolean bankTagsOn = pluginManager.getPlugins().stream()
			.anyMatch(pl -> pl instanceof BankTagsPlugin && pluginManager.isPluginActive(pl));
		if (bankTagsOn)
		{
			bankTab.show();
		}
		return bankTagsOn;
	}

	/** Copies a result to the clipboard in Inventory Setups' import format. */
	private void exportSetup(Monster m, Optimizer.Result r)
	{
		String name = "BIS: " + m.displayName() + " (" + r.group.label + ")";
		String notes = "Made by BIS Finder against " + m.levelName() + ".";
		Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new StringSelection(SetupExport.inventorySetups(gson, name, notes, r)), null);
		panel.setStatus("Copied for Inventory Setups: in that plugin, choose Import and paste (Ctrl+V).");
	}

	// ------------------------------------------------------------------ slayer task

	/** Whether the Slayer plugin's current task covers this monster. */
	private boolean isOnTask(Monster m)
	{
		return SlayerTask.covers(slayerTask(), m);
	}

	/** The current Slayer task's name from RuneLite's Slayer plugin, or null. */
	private String slayerTask()
	{
		String task = configManager.getRSProfileConfiguration("slayer", "taskName");
		String amount = configManager.getRSProfileConfiguration("slayer", "amount");
		return task == null || task.isEmpty() || amount == null || "0".equals(amount) ? null : task;
	}

	/** Shows the current task in the panel. */
	private void showSlayerTask()
	{
		String task = slayerTask();
		SwingUtilities.invokeLater(() -> panel.setTask(task));
	}

	/** A new task, a kill, or a finished task. */
	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if ("slayer".equals(event.getGroup()) && ("taskName".equals(event.getKey()) || "amount".equals(event.getKey())))
		{
			showSlayerTask();
		}
	}

	// ------------------------------------------------------------------ calculation

	/** Reads the player's state on the client thread, then runs the search on {@link #executor}. */
	private void calculate(BisFinderPanel.Request req)
	{
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() != GameState.LOGGED_IN)
			{
				SwingUtilities.invokeLater(() -> panel.showMessage("Log in first."));
				return;
			}
			askForStoredItems();
			search(req);
		});
	}

	/** The second half of {@link #calculate}: queued behind the answer about stored items, which comes the same way. */
	private void search(BisFinderPanel.Request req)
	{
		clientThread.invokeLater(() ->
		{
			loadSavedBank();
			List<Gear> owned = collectOwnedGear();
			int skipped = lastSkipped;
			int newItems = lastFromRuneLite;
			List<Gear> usable = owned.stream().filter(g -> !req.neverUse.contains(g.name())).collect(Collectors.toList());
			if (Optimizer.needsWeight(req.monster))
			{
				for (Gear g : usable)
				{
					ItemStats stats = itemManager.getItemStats(g.displayId);
					g.weight = stats == null ? 0 : stats.getWeight();
				}
			}
			PlayerSetup p = playerSetup(req);
			if (client.getLocalPlayer() != null)
			{
				req.raid.partyMaxCombat = client.getLocalPlayer().getCombatLevel();
			}
			req.raid.partyMaxHp = client.getRealSkillLevel(Skill.HITPOINTS);
			req.raid.mining = client.getRealSkillLevel(Skill.MINING);
			req.food = bestFood();
			Target target = new Target(req.monster, req.reductions, req.raid, req.phase);
			boolean bankKnown = !bankIds.isEmpty();

			executor.execute(() ->
			{
				try
				{
					long start = System.currentTimeMillis();
					// one search per combat style, run side by side (each has its own optimizer: nothing is shared)
					Map<Optimizer.Group, Future<Optimizer.Result>> running = new EnumMap<>(Optimizer.Group.class);
					Optimizer opt = null;
					for (Optimizer.Group g : Optimizer.Group.values())
					{
						Optimizer o = optimizer(usable, p, target, req);
						opt = o;
						running.put(g, searchPool.submit(() -> o.best(g)));
					}
					Map<Optimizer.Group, Optimizer.Result> results = new EnumMap<>(Optimizer.Group.class);
					for (Map.Entry<Optimizer.Group, Future<Optimizer.Result>> e : running.entrySet())
					{
						results.put(e.getKey(), e.getValue().get());
					}
					log.debug("BIS Finder: {} took {} ms over {} items", req.monster.displayName(),
						System.currentTimeMillis() - start, owned.size());
					Map<Optimizer.Group, String> assumed = assumptions(req, opt.forcedSpellUsable(), target.noPrayers);
					SwingUtilities.invokeLater(() ->
					{
						panel.showResults(req.monster, results, assumed, req.locks);
						panel.setOwnedItems(owned);
						if (!bankKnown)
						{
							panel.setStatus("Bank not loaded yet: only inventory and worn gear used. Open your bank to include it.");
						}
						else
						{
							List<String> parts = new ArrayList<>();
							if (skipped > 0)
							{
								parts.add("Skipped " + skipped + " item" + (skipped > 1 ? "s" : "") + " you can't wear yet.");
							}
							if (newItems > 0)
							{
								parts.add(newItems + " newer item" + (newItems > 1 ? "s use" : " uses")
									+ " RuneLite's stats (special effects not included yet).");
							}
							if (!parts.isEmpty())
							{
								panel.setStatus(String.join(" ", parts));
							}
						}
					});
				}
				catch (Exception e)
				{
					log.warn("BIS Finder calculation failed", e);
					SwingUtilities.invokeLater(() -> panel.showMessage("Calculation failed: " + e.getMessage()));
				}
			});
		});
	}

	/** The food in the bank or inventory that costs the fewest attacks for what it heals, or a shark when there's none. Client thread only. */
	private Food bestFood()
	{
		Food best = null;
		Set<Integer> ids = new HashSet<>(bankIds);
		ids.addAll(idsOf(client.getItemContainer(InventoryID.INV)));
		for (int id : ids)
		{
			Food f = Food.named(itemManager.getItemComposition(id).getName(), client.getRealSkillLevel(Skill.HITPOINTS));
			if (f != null && (best == null || f.fasterThan(best)))
			{
				best = f;
			}
		}
		return best == null ? Food.SHARK : best;
	}

	/** A search over the owned gear, set up with every choice in the request. */
	private static Optimizer optimizer(List<Gear> owned, PlayerSetup p, Target target, BisFinderPanel.Request req)
	{
		Optimizer o = new Optimizer(owned, p, target);
		req.locks.forEach(o::lock);
		o.setGoal(req.goal, req.protect);
		o.setFood(req.food);
		o.setMinDpsFraction(req.minDpsPct / 100.0);
		o.setSpecPlanner(req.specPlanner);
		o.setMaxSpecs(req.maxSpecs);
		o.setStartEnergy(req.specEnergy);
		o.setFreeAmmoOnly(req.freeAmmo);
		o.setAmmoEverywhere(req.ammoEverywhere);
		o.setWeaponSwitch(req.weaponSwitch);
		return o;
	}

	/** Human-readable list of the boosts and situational settings each style was calculated with. */
	private Map<Optimizer.Group, String> assumptions(BisFinderPanel.Request req, boolean spellUsable, boolean noPrayers)
	{
		List<String> common = new ArrayList<>();
		common.add(req.onTask ? "on slayer task" : "not on task");
		String[] phases = Target.phasesFor(req.monster);
		if (phases.length > 0)
		{
			common.add(0, "phase: " + (req.phase != null ? req.phase : phases[0]));
		}
		if (req.inWilderness)
		{
			common.add("in Wilderness");
		}
		Target.Reductions r = req.reductions;
		if (r.dwh > 0)
		{
			common.add(r.dwh + " DWH spec" + (r.dwh > 1 ? "s" : ""));
		}
		if (r.elderMaul > 0)
		{
			common.add(r.elderMaul + " Elder maul spec" + (r.elderMaul > 1 ? "s" : ""));
		}
		if (r.bgsDamage > 0)
		{
			common.add(r.bgsDamage + " BGS damage");
		}
		if (r.arclight > 0)
		{
			common.add(r.arclight + " Arclight hit" + (r.arclight > 1 ? "s" : ""));
		}
		if (req.monster.isRaid())
		{
			common.add("party of " + req.raid.partySize);
			if (req.monster.tagged("toa"))
			{
				common.add(req.raid.toaInvocation + " invocation");
			}
			if (req.raid.coxChallengeMode && req.monster.has("xerician"))
			{
				common.add("challenge mode");
			}
		}
		// worn items the player fixed; fixed ammo and darts only matter on the ranged tab (added there below)
		String fixedGear = req.locks.entrySet().stream()
			.filter(e -> e.getKey() != Slots.AMMO && e.getKey() != Slots.DARTS)
			.map(e -> e.getValue().displayName).collect(Collectors.joining(", "));
		if (!fixedGear.isEmpty())
		{
			common.add("fixed: " + fixedGear);
		}
		if (!req.neverUse.isEmpty())
		{
			common.add(req.neverUse.size() > 2 ? "never using " + req.neverUse.size() + " items" : "never using " + String.join(" or ", req.neverUse));
		}
		if (req.ammoEverywhere && req.locks.containsKey(Slots.AMMO))
		{
			common.add("ammo: " + req.locks.get(Slots.AMMO).displayName + ", worn on every style");
		}
		if (req.goal != Optimizer.Goal.MAX_DPS)
		{
			common.add(0, "goal: " + (req.goal == Optimizer.Goal.BALANCED ? String.format("balanced (%.1fs to eat each %s)", req.food.seconds(), req.food.name.toLowerCase())
				: "max defence (least damage per second), keeping " + req.minDpsPct + "% of max DPS"));
		}
		if (noPrayers)
		{
			req.meleePrayer = BisFinderConfig.MeleePrayer.NONE;
			req.rangedPrayer = BisFinderConfig.RangedPrayer.NONE;
			req.magicPrayer = BisFinderConfig.MagicPrayer.NONE;
			req.meleeAuto = req.rangedAuto = req.magicAuto = false;
		}
		String tail = String.join(", ", common);
		Map<Optimizer.Group, String> out = new EnumMap<>(Optimizer.Group.class);
		out.put(Optimizer.Group.MELEE, meleePotionText(req) + ", "
			+ prayerText(req.meleePrayer) + (req.meleeAuto ? " (auto)" : "") + ", " + tail);
		String ammo = "";
		if (req.freeAmmo)
		{
			ammo += ", ammo: free/charged weapons only";
		}
		if (req.locks.containsKey(Slots.AMMO) && !req.ammoEverywhere)
		{
			ammo += ", ammo: " + req.locks.get(Slots.AMMO).displayName + " (weapons that fire it)";
		}
		if (req.locks.containsKey(Slots.DARTS))
		{
			ammo += ", darts: " + req.locks.get(Slots.DARTS).displayName;
		}
		out.put(Optimizer.Group.RANGED, (allStatPotion(req) != null ? allStatPotion(req) : potionText(req.rangedPotion != null ? req.rangedPotion : config.rangedPotion())) + ", "
			+ prayerText(req.rangedPrayer) + (req.rangedAuto ? " (auto)" : "") + ammo + ", " + tail);
		out.put(Optimizer.Group.MAGIC, (allStatPotion(req) != null ? allStatPotion(req) : potionText(req.magicPotion != null ? req.magicPotion : config.magicPotion())) + ", "
			+ prayerText(req.magicPrayer) + (req.magicAuto ? " (auto)" : "") + magicText(req, spellUsable) + ", " + tail);
		return out;
	}

	/** The magic tab's "Assumes" text: potion, prayer, spell and magic buffs. */
	private static String magicText(BisFinderPanel.Request req, boolean spellUsable)
	{
		String out = "";
		if (req.spell != null)
		{
			out += spellUsable ? ", autocasting " + req.spell.displayName
				: ", " + req.spell.displayName + " can't be used here (level, quest, settings or monster), so the best spell is used";
		}
		if (req.markOfDarkness)
		{
			out += ", Mark of Darkness";
		}
		if (req.charge)
		{
			out += ", Charge";
		}
		if (req.sunfireRunes)
		{
			out += ", Sunfire runes";
		}
		List<String> frags = new ArrayList<>();
		if (req.fragmentWind)
		{
			frags.add("wind");
		}
		if (req.fragmentWater)
		{
			frags.add("water");
		}
		if (req.fragmentEarth)
		{
			frags.add("earth");
		}
		if (req.fragmentFire)
		{
			frags.add("fire");
		}
		if (!frags.isEmpty())
		{
			out += ", fragments: " + String.join(", ", frags);
		}
		return out;
	}

	/** Smelling salts or Overload (+) if ticked: they boost every style. Null otherwise. */
	private static String allStatPotion(BisFinderPanel.Request req)
	{
		return req.smellingSalts ? "Smelling salts" : req.overload ? "Overload (+)" : null;
	}

	/** The melee tab's potion text. */
	private String meleePotionText(BisFinderPanel.Request req)
	{
		if (allStatPotion(req) != null)
		{
			return allStatPotion(req);
		}
		if (req.superCombat)
		{
			return "Super combat";
		}
		Object a = req.attackPotion != null ? req.attackPotion : config.attackPotion();
		Object s = req.strengthPotion != null ? req.strengthPotion : config.strengthPotion();
		boolean noA = a.toString().equals("None");
		boolean noS = s.toString().equals("None");
		if (noA && noS)
		{
			return "no potion";
		}
		return noA ? s.toString() : noS ? a.toString() : a + " + " + s;
	}

	/** A potion's name, or "no potion". */
	private static String potionText(Object potion)
	{
		return potion == null || potion.toString().equals("None") ? "no potion" : potion.toString();
	}

	/** A prayer's name, or "no prayer". */
	private static String prayerText(Object prayer)
	{
		return prayer == null || prayer.toString().equals("None") ? "no prayer" : prayer.toString();
	}

	/** Whether a prayer unlock varbit (Rigour, Augury, ...) is set. */
	private boolean unlocked(int varbit)
	{
		return client.getVarbitValue(varbit) > 0;
	}

	/** Whether the player has finished this quest. Client thread only. */
	private boolean done(Quest quest)
	{
		return quest.getState(client) == QuestState.FINISHED;
	}

	/** Knight Waves training done (needed for Chivalry and Piety). */
	private boolean knightWaves()
	{
		return client.getVarbitValue(VarbitID.KR_KNIGHTWAVES_STATE) >= 8;
	}

	/** Best melee prayer this account can use: its prayer and combat levels plus quest / scroll unlocks. */
	private BisFinderConfig.MeleePrayer bestMeleePrayer()
	{
		int pray = client.getRealSkillLevel(Skill.PRAYER);
		int def = client.getRealSkillLevel(Skill.DEFENCE);
		if (pray >= 84 && def >= 70 && client.getRealSkillLevel(Skill.ATTACK) >= 75 && client.getRealSkillLevel(Skill.STRENGTH) >= 75
			&& unlocked(VarbitID.PRAYER_ZEAL_UNLOCKED))
		{
			return BisFinderConfig.MeleePrayer.ZEAL;
		}
		if (pray >= 70 && def >= 70 && knightWaves())
		{
			return BisFinderConfig.MeleePrayer.PIETY;
		}
		if (pray >= 60 && def >= 65 && knightWaves())
		{
			return BisFinderConfig.MeleePrayer.CHIVALRY;
		}
		return pray >= 34 ? BisFinderConfig.MeleePrayer.ULTIMATE : BisFinderConfig.MeleePrayer.NONE;
	}

	/** Best ranged prayer this account can use: its prayer and defence levels and unlocks. */
	private BisFinderConfig.RangedPrayer bestRangedPrayer()
	{
		int pray = client.getRealSkillLevel(Skill.PRAYER);
		if (pray >= 74 && client.getRealSkillLevel(Skill.DEFENCE) >= 70 && unlocked(VarbitID.PRAYER_RIGOUR_UNLOCKED))
		{
			return BisFinderConfig.RangedPrayer.RIGOUR;
		}
		if (pray >= 62 && unlocked(VarbitID.PRAYER_DEADEYE_UNLOCKED))
		{
			return BisFinderConfig.RangedPrayer.DEADEYE;
		}
		return pray >= 44 ? BisFinderConfig.RangedPrayer.EAGLE_EYE : BisFinderConfig.RangedPrayer.NONE;
	}

	/** Best magic prayer this account can use: its prayer and defence levels and unlocks. */
	private BisFinderConfig.MagicPrayer bestMagicPrayer()
	{
		int pray = client.getRealSkillLevel(Skill.PRAYER);
		if (pray >= 77 && client.getRealSkillLevel(Skill.DEFENCE) >= 70 && unlocked(VarbitID.PRAYER_AUGURY_UNLOCKED))
		{
			return BisFinderConfig.MagicPrayer.AUGURY;
		}
		if (pray >= 63 && unlocked(VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED))
		{
			return BisFinderConfig.MagicPrayer.MYSTIC_VIGOUR;
		}
		return pray >= 45 ? BisFinderConfig.MagicPrayer.MYSTIC_MIGHT : BisFinderConfig.MagicPrayer.NONE;
	}

	/** The strongest magic boost available: a heart if the player has one, else a magic potion. Client thread only. */
	private BisFinderConfig.MagicPotion bestMagicBoost(int level)
	{
		Set<Integer> ids = new HashSet<>(bankIds);
		ids.addAll(idsOf(client.getItemContainer(InventoryID.INV)));
		BisFinderConfig.MagicPotion best = BisFinderConfig.MagicPotion.MAGIC_POTION;
		if (ids.contains(ItemID.IMBUED_HEART) && best.boost(level) < BisFinderConfig.MagicPotion.IMBUED_HEART.boost(level))
		{
			best = BisFinderConfig.MagicPotion.IMBUED_HEART;
		}
		if (ids.contains(ItemID.SATURATED_HEART) && best.boost(level) < BisFinderConfig.MagicPotion.SATURATED_HEART.boost(level))
		{
			best = BisFinderConfig.MagicPotion.SATURATED_HEART;
		}
		return best;
	}

	/** The player's boosted levels, prayers and situational settings for this request. Client thread only. */
	private PlayerSetup playerSetup(BisFinderPanel.Request req)
	{
		PlayerSetup p = new PlayerSetup();
		int atk = client.getRealSkillLevel(Skill.ATTACK);
		int str = client.getRealSkillLevel(Skill.STRENGTH);
		int rng = client.getRealSkillLevel(Skill.RANGED);
		int mag = client.getRealSkillLevel(Skill.MAGIC);
		BisFinderConfig.AttackPotion ap = req.superCombat ? BisFinderConfig.AttackPotion.SUPER_ATTACK
			: (req.attackPotion != null ? req.attackPotion : config.attackPotion());
		BisFinderConfig.StrengthPotion sp = req.superCombat ? BisFinderConfig.StrengthPotion.SUPER_STRENGTH
			: (req.strengthPotion != null ? req.strengthPotion : config.strengthPotion());
		BisFinderConfig.RangedPotion rp = req.rangedPotion != null ? req.rangedPotion : config.rangedPotion();
		BisFinderConfig.MagicPotion gp = req.magicPotion != null ? req.magicPotion : config.magicPotion();
		if (gp == BisFinderConfig.MagicPotion.AUTO)
		{
			gp = bestMagicBoost(mag);
		}
		req.magicPotion = gp;
		p.attack = atk + ap.flat + atk * ap.pct / 100;
		p.strength = str + sp.flat + str * sp.pct / 100;
		p.ranged = rng + rp.flat + rng * rp.pct / 100;
		p.magic = mag + gp.flat + mag * gp.pct / 100;
		if (req.smellingSalts || req.overload)
		{
			// boosts every combat stat, replacing the other potions
			int flat = req.smellingSalts ? 11 : 6;
			p.attack = atk + flat + atk * 16 / 100;
			p.strength = str + flat + str * 16 / 100;
			p.ranged = rng + flat + rng * 16 / 100;
			p.magic = mag + flat + mag * 16 / 100;
		}
		p.baseMagic = mag;
		int def = client.getRealSkillLevel(Skill.DEFENCE);
		p.defence = def;
		if (req.smellingSalts || req.overload)
		{
			p.defence = def + (req.smellingSalts ? 11 : 6) + def * 16 / 100;
		}
		else if (req.superCombat)
		{
			p.defence = def + 5 + def * 15 / 100;
		}

		BisFinderConfig.MeleePrayer mpr = req.meleePrayer != null ? req.meleePrayer : config.meleePrayer();
		BisFinderConfig.RangedPrayer rpr = req.rangedPrayer != null ? req.rangedPrayer : config.rangedPrayer();
		BisFinderConfig.MagicPrayer gpr = req.magicPrayer != null ? req.magicPrayer : config.magicPrayer();
		// "Auto": the best prayer this account can use right now (levels + unlocks)
		req.meleeAuto = mpr == BisFinderConfig.MeleePrayer.AUTO;
		req.rangedAuto = rpr == BisFinderConfig.RangedPrayer.AUTO;
		req.magicAuto = gpr == BisFinderConfig.MagicPrayer.AUTO;
		if (req.meleeAuto)
		{
			mpr = bestMeleePrayer();
		}
		if (req.rangedAuto)
		{
			rpr = bestRangedPrayer();
		}
		if (req.magicAuto)
		{
			gpr = bestMagicPrayer();
		}
		req.meleePrayer = mpr;
		req.rangedPrayer = rpr;
		req.magicPrayer = gpr;
		p.meleeAccuracyPct = mpr.accuracy;
		p.meleeStrengthPct = mpr.strength;
		p.rangedAccuracyPct = rpr.accuracy;
		p.rangedStrengthPct = rpr.strength;
		p.magicAccuracyPct = gpr.accuracy;
		p.magicDamagePrayer = gpr.damage;
		p.meleeDefencePct = mpr.defence;
		p.rangedDefencePct = rpr.defence;
		p.magicDefencePct = gpr.defence;
		p.magicMagicDefencePct = gpr.magicDefence;
		p.soulreaperStacks = config.soulreaperStacks();

		p.onSlayerTask = req.onTask;
		p.inWilderness = req.inWilderness;
		p.kandarinDiary = client.getVarbitValue(VarbitID.KANDARIN_DIARY_HARD_COMPLETE) == 1;
		p.karuulmSafe = client.getVarbitValue(VarbitID.KOUREND_DIARY_ELITE_COMPLETE) == 1;
		p.ancients = config.ancients() && done(Quest.DESERT_TREASURE_I);
		p.arceuus = config.arceuus();
		p.kingdomDivided = done(Quest.A_KINGDOM_DIVIDED);
		p.spell = req.spell;
		p.markOfDarkness = req.markOfDarkness;
		p.charge = req.charge;
		p.sunfireRunes = req.sunfireRunes;
		p.fragmentWind = req.fragmentWind;
		p.fragmentWater = req.fragmentWater;
		p.fragmentEarth = req.fragmentEarth;
		p.fragmentFire = req.fragmentFire;
		p.forinthrySurge = req.forinthrySurge;
		p.mining = client.getRealSkillLevel(Skill.MINING);
		return p;
	}

	/** Fills {@link #bankIds} from this account's saved list if the bank hasn't been seen this session. */
	private void loadSavedBank()
	{
		if (!bankIds.isEmpty())
		{
			return;
		}
		String saved = configManager.getRSProfileConfiguration(BisFinderConfig.GROUP, BANK_KEY);
		if (saved == null || saved.isEmpty())
		{
			return;
		}
		for (String s : saved.split(","))
		{
			try
			{
				bankIds.add(Integer.parseInt(s.trim()));
			}
			catch (NumberFormatException ignored)
			{
			}
		}
	}

	/** Item ids in a container, as their base item (noted and placeholder forms canonicalised, placeholders skipped). */
	private Set<Integer> idsOf(ItemContainer container)
	{
		Set<Integer> ids = new LinkedHashSet<>();
		if (container == null)
		{
			return ids;
		}
		for (Item item : container.getItems())
		{
			// Quantity 0 = bank placeholder.
			if (item.getId() > 0 && item.getQuantity() > 0)
			{
				ids.add(itemManager.canonicalize(item.getId()));
			}
		}
		return ids;
	}

	/** Whether the player meets the item's skill requirements. Must run on the client thread. */
	private boolean canWear(int itemId)
	{
		ItemComposition comp = itemManager.getItemComposition(itemId);
		Skill[] skills = Skill.values();
		for (int[] pr : REQ_PARAMS)
		{
			int skill = comp.getIntValue(pr[0]);
			int level = comp.getIntValue(pr[1]);
			if (level <= 1 || skill < 0 || skill >= skills.length)
			{
				continue;
			}
			if (client.getRealSkillLevel(skills[skill]) < level)
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * Every wearable item in the bank, inventory and worn equipment (and stored elsewhere, if that's known), one entry per distinct set of stats.
	 * Must run on the client thread.
	 */
	private List<Gear> collectOwnedGear()
	{
		Set<Integer> ids = new LinkedHashSet<>(bankIds);
		ids.addAll(idsOf(client.getItemContainer(InventoryID.INV)));
		ids.addAll(idsOf(client.getItemContainer(InventoryID.WORN)));
		// arrows or bolts kept inside Dizana's quiver are in none of those
		int quiverAmmo = client.getVarpValue(VarPlayerID.DIZANAS_QUIVER_TEMP_AMMO);
		if (quiverAmmo > 0)
		{
			ids.add(quiverAmmo);
		}
		// last, so the copy in the bank is used when there's one in both
		Set<Integer> atHand = new HashSet<>(ids);
		if (config.storedGear())
		{
			ids.addAll(storedItems.keySet());
		}

		boolean charge = config.assumeCharged();
		boolean onlyWearable = config.onlyWearable();
		int skipped = 0;
		int fromRuneLite = 0;
		Map<Integer, Gear> byStats = new LinkedHashMap<>();
		for (int id : ids)
		{
			Equip e = data.item(id);
			if (e == null)
			{
				// not in the bundled data yet (e.g. released after the last data update)
				e = newItem(id);
				if (e == null)
				{
					continue;
				}
				if (e.fromRuneLite)
				{
					fromRuneLite++;
				}
			}
			if (e.pvpOnly())
			{
				continue;
			}
			Equip stats = charge ? data.charged(e) : e;
			String name = itemManager.getItemComposition(id).getName();
			Gear g = atHand.contains(id) ? new Gear(id, name, stats) : Gear.stored(id, name, stats, storedItems.get(id));
			if (g.slot < 0)
			{
				continue;
			}
			if (onlyWearable && !canWear(id))
			{
				skipped++;
				continue;
			}
			// several variants with identical stats (e.g. cosmetic recolours) only need trying once
			byStats.putIfAbsent(stats.id, g);
		}
		lastSkipped = skipped;
		lastFromRuneLite = fromRuneLite;
		if (byStats.values().stream().anyMatch(g -> g.name().contains("blowpipe")))
		{
			// darts kept in a blowpipe don't show up anywhere, so offer every kind
			for (Equip dart : data.blowpipeDarts())
			{
				byStats.putIfAbsent(dart.id, Gear.maybeLoaded(dart));
			}
		}
		return new ArrayList<>(byStats.values());
	}

	/**
	 * Stats for an item missing from the bundled data. A new variant of a known item (same name, or a name with
	 * " (or)", " (l)", ... added) uses that item's data in full. Other new armour, jewellery, capes and shields use
	 * RuneLite's own item stats, without special effects. New weapons and ammo are skipped: their attack styles
	 * and which weapons fire them aren't known until the data is updated.
	 */
	private Equip newItem(int id)
	{
		ItemStats stats = itemManager.getItemStats(id);
		if (stats == null || !stats.isEquipable() || stats.getEquipment() == null)
		{
			return null;
		}
		String name = itemManager.getItemComposition(id).getName();
		if (name == null || name.isEmpty() || name.equals("null"))
		{
			return null;
		}
		Equip known = data.byName(name);
		if (known != null)
		{
			return known;
		}
		ItemEquipmentStats s = stats.getEquipment();
		int slot = s.getSlot();
		String wikiSlot = slot >= 0 && slot < SLOT_NAMES.length ? SLOT_NAMES[slot] : null;
		if (wikiSlot == null || wikiSlot.equals("weapon") || wikiSlot.equals("ammo"))
		{
			return null;
		}
		Equip e = new Equip();
		e.id = id;
		e.n = name;
		e.s = wikiSlot;
		e.o = new int[]{s.getAstab(), s.getAslash(), s.getAcrush(), s.getAmagic(), s.getArange()};
		e.b = new int[]{s.getStr(), s.getRstr(), Math.round(s.getMdmg() * 10), s.getPrayer()};
		e.d = new int[]{s.getDstab(), s.getDslash(), s.getDcrush(), s.getDmagic(), s.getDrange()};
		e.h = s.isTwoHanded() ? 1 : 0;
		e.fromRuneLite = true;
		return e;
	}

	/** 16x16 sidebar icon: "BIS" in a pixel font on a gold tile. */
	private static BufferedImage makeIcon()
	{
		String[][] glyphs = {
			{"110", "101", "101", "110", "101", "101", "110"}, // B
			{"111", "010", "010", "010", "010", "010", "111"}, // I
			{"011", "100", "100", "010", "001", "001", "110"}, // S
		};
		int gold = new Color(200, 160, 60).getRGB();
		int edge = new Color(110, 80, 20).getRGB();
		int ink = new Color(30, 24, 16).getRGB();
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++)
		{
			for (int x = 0; x < 16; x++)
			{
				boolean corner = (x == 0 || x == 15) && (y == 0 || y == 15);
				if (!corner)
				{
					img.setRGB(x, y, x == 0 || x == 15 || y == 0 || y == 15 ? edge : gold);
				}
			}
		}
		for (int g = 0; g < glyphs.length; g++)
		{
			for (int row = 0; row < 7; row++)
			{
				for (int col = 0; col < 3; col++)
				{
					if (glyphs[g][row].charAt(col) == '1')
					{
						img.setRGB(2 + g * 4 + col, 4 + row, ink);
					}
				}
			}
		}
		return img;
	}
}
