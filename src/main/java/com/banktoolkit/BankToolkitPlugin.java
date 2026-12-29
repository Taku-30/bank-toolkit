package com.banktoolkit;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.inject.Provides;
import java.awt.Component;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.ScriptID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneScapeProfileType;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;
import okhttp3.OkHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Remembers the bank exactly as it is laid out, shows it outside the bank and exports it. Read only. */
@PluginDescriptor(
	name = "Bank Toolkit",
	description = "Browse your bank in its own window, laid out just like in the game, wherever you are. With search, snapshots, value history and export.",
	tags = {"bank", "export", "memory", "snapshot", "value", "html", "csv"},
	internalName = "bank-toolkit"
)
public class BankToolkitPlugin extends Plugin implements BankHost
{
	private static final Logger log = LoggerFactory.getLogger(BankToolkitPlugin.class);
	/** Shown in the sidebar and window. Keep the same as in build.gradle and runelite-plugin.properties. */
	static final String VERSION = "1.0.0";
	private static final String GROUP = BankToolkitConfig.GROUP;
	/** Varbits 4171-4179 hold the number of slots in tabs 1-9. */
	private static final int FIRST_TAB_VARBIT = 4171;
	private static final int TAB_COUNT = 9;
	private static final int ICONS_PER_TICK = 40;
	/** Account hash and profile type, such as "123-standard.json". */
	private static final Pattern ACCOUNT_FILE = Pattern.compile("(\\d+-[a-z_]+)\\.json");

	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ItemManager itemManager;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ConfigManager configManager;
	@Inject
	private ScheduledExecutorService executor;
	@Inject
	private Gson gson;
	@Inject
	private OkHttpClient http;

	/** Swapped as a whole, never edited in place. Written on the client thread or under the plugin's lock. */
	private volatile AccountData data;
	private volatile BankState sessionStart;
	private volatile String account;
	private volatile boolean running;

	// Client thread only
	private String loading;
	private boolean dirty;
	private boolean bankOpen;
	private boolean visitCounted;
	private boolean visitChanged;
	private boolean visitRead;
	private boolean priced;
	private final Map<Integer, BankItem> itemInfo = new HashMap<>();

	// Swing thread only
	private Icons icons;
	private BankPanel panel;
	private BankWindow window;
	private ExportDialog exportDialog;
	private PriceHistory priceHistory;
	private PriceCard priceCard;
	private NavigationButton navButton;
	private BufferedImage logo;

	@Provides
	BankToolkitConfig provideConfig(ConfigManager manager)
	{
		return manager.getConfig(BankToolkitConfig.class);
	}

	@Override
	protected void startUp()
	{
		running = true;
		logo = ImageUtil.loadImageResource(BankToolkitPlugin.class, "icon.png");
		SwingUtilities.invokeLater(() ->
		{
			if (!running)
			{
				return;
			}
			icons = new Icons(itemManager);
			priceHistory = new PriceHistory(http, gson);
			panel = new BankPanel(this);
			navButton = NavigationButton.builder().tooltip("Bank Toolkit").icon(logo).priority(7).panel(panel).build();
			clientToolbar.addNavigation(navButton);
		});
		executor.submit(() ->
		{
			String last = lastAccount();
			clientThread.invoke(() ->
			{
				// Before login, show the bank that was seen last
				if (running && last != null && account == null && loading == null)
				{
					load(last);
				}
			});
		});
	}

	@Override
	protected void shutDown()
	{
		running = false;
		save();
		SwingUtilities.invokeLater(() ->
		{
			if (navButton != null)
			{
				clientToolbar.removeNavigation(navButton);
			}
			if (exportDialog != null)
			{
				exportDialog.dispose();
			}
			if (priceCard != null)
			{
				priceCard.dispose();
			}
			if (window != null)
			{
				window.dispose();
			}
			navButton = null;
			panel = null;
			window = null;
			exportDialog = null;
			priceCard = null;
			priceHistory = null;
			icons = null;
		});
		clientThread.invoke(() ->
		{
			if (!running)
			{
				data = null;
				sessionStart = null;
				account = null;
				loading = null;
				bankOpen = false;
				itemInfo.clear();
			}
		});
	}

	// ---- Game events

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		if (e.getContainerId() == InventoryID.BANK)
		{
			dirty = true;
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged e)
	{
		// Tab sizes and stored potions both live in variables. A read that finds nothing new is dropped.
		if (bankOpen)
		{
			dirty = true;
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded e)
	{
		if (e.getGroupId() == InterfaceID.BANKMAIN)
		{
			bankOpen = true;
			visitCounted = false;
			visitChanged = false;
			visitRead = false;
			dirty = true;
		}
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed e)
	{
		if (e.getGroupId() == InterfaceID.BANKMAIN && bankOpen)
		{
			bankOpen = false;
			// The game may be running a script right now, and reading potions needs to run its own
			clientThread.invokeLater(() ->
			{
				String key = currentAccount();
				if (key == null || !key.equals(account))
				{
					// Logged out, or this account's file is still loading: never mix two banks
					return;
				}
				if (dirty)
				{
					readBank();
				}
				endVisit();
			});
		}
	}

	/** Item and tab changes arrive separately, so the bank is read once at the end of the tick. */
	@Subscribe
	public void onGameTick(GameTick e)
	{
		String key = currentAccount();
		if (key == null)
		{
			return;
		}
		if (!key.equals(account))
		{
			if (!key.equals(loading))
			{
				save();
				load(key);
			}
			return;
		}
		if (!priced && data != null)
		{
			priced = true;
			synchronized (this)
			{
				AccountData d = data.copy();
				reprice(d);
				data = d;
			}
			refreshUi(false);
		}
		if (sessionStart == null && data != null)
		{
			sessionStart = data.current;
		}
		if (dirty && bankOpen)
		{
			readBank();
		}
	}

	/** Name of the logged in account's file, or null. Leagues and other special modes get their own. */
	private String currentAccount()
	{
		long hash = client.getGameState() == GameState.LOGGED_IN ? client.getAccountHash() : -1;
		return hash == -1 ? null
			: Long.toUnsignedString(hash) + "-" + RuneScapeProfileType.getCurrent(client).name().toLowerCase(Locale.ROOT);
	}

	/** Turning the chart off closes an open one, so it cannot fetch anything more. */
	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (GROUP.equals(e.getGroup()) && BankToolkitConfig.PRICE_CHART.equals(e.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (priceCard != null && !priceChartOn())
				{
					priceCard.dispose();
					priceCard = null;
				}
			});
		}
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown e)
	{
		Future<?> f = save();
		if (f != null)
		{
			e.waitFor(f);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGIN_SCREEN)
		{
			// The next login starts a new session, a world hop does not
			sessionStart = null;
			bankOpen = false;
		}
	}

	// ---- Reading the bank (client thread)

	private void readBank()
	{
		ItemContainer container = client.getItemContainer(InventoryID.BANK);
		if (container == null || data == null || account == null)
		{
			return;
		}
		dirty = false;
		int[] ends = new int[TAB_COUNT];
		int end = 0;
		for (int t = 0; t < TAB_COUNT; t++)
		{
			end += client.getVarbitValue(FIRST_TAB_VARBIT + t);
			ends[t] = end;
		}
		List<BankItem> items = new ArrayList<>();
		Item[] slots = container.getItems();
		int tab = 1;
		int start = 0;
		for (int n = 0; n < slots.length; n++)
		{
			while (tab >= 1 && n >= ends[tab - 1])
			{
				start = ends[tab - 1];
				tab = tab == TAB_COUNT ? 0 : tab + 1;
			}
			if (slots[n].getId() >= 0)
			{
				items.add(item(slots[n], tab, n - start));
			}
		}
		items.addAll(readPotions());
		BankState now = new BankState(System.currentTimeMillis(), items);
		if (visitRead && now.sameLayout(data.current))
		{
			return;
		}
		visitRead = true;
		publish(now);
	}

	/** Potion storage, read the same way as RuneLite's own Bank Tags plugin does it. */
	private List<BankItem> readPotions()
	{
		List<BankItem> out = new ArrayList<>();
		try
		{
			for (int group : new int[]{EnumID.POTIONSTORE_POTIONS, EnumID.POTIONSTORE_UNFINISHED_POTIONS})
			{
				for (int potion : client.getEnum(group).getIntVals())
				{
					int doses = scriptValue(ScriptID.POTIONSTORE_DOSES, potion);
					if (doses <= 0)
					{
						continue;
					}
					EnumComposition sizes = client.getEnum(potion);
					BankItem.Bottle[] bottles = new BankItem.Bottle[4];
					int fullest = 0;
					for (int size = 1; size <= bottles.length; size++)
					{
						int id = sizes.getIntValue(size);
						if (id > 0)
						{
							BankItem b = info(id);
							bottles[size - 1] = new BankItem.Bottle(id, b.name, Math.max(0, itemManager.getItemPrice(id)), b.alch, b.tradeable);
							fullest = size;
						}
					}
					if (fullest == 0)
					{
						continue;
					}
					int size = scriptValue(ScriptID.POTIONSTORE_WITHDRAW_DOSES, potion);
					if (size < 1 || size > bottles.length || bottles[size - 1] == null)
					{
						size = fullest;
					}
					out.add(BankItem.potion(bottles, size, bottles[fullest - 1].id, out.size(), doses));
				}
			}
			int vials = client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS);
			if (vials > 0)
			{
				out.add(item(new Item(ItemID.VIAL_EMPTY, vials), BankItem.POTION_TAB, out.size()));
			}
			return out;
		}
		catch (RuntimeException ex)
		{
			// Keep the potions already known instead of making them look withdrawn
			log.warn("Potion storage could not be read", ex);
			out.clear();
			if (data.current != null)
			{
				for (BankItem i : data.current.items)
				{
					if (i.tab == BankItem.POTION_TAB)
					{
						out.add(i);
					}
				}
			}
			return out;
		}
	}

	private int scriptValue(int script, int argument)
	{
		client.runScript(script, argument);
		return client.getIntStack()[0];
	}

	/** Name, alch value and type never change during a session, so they are looked up once. */
	private BankItem info(int itemId)
	{
		return itemInfo.computeIfAbsent(itemId, id ->
		{
			ItemComposition c = itemManager.getItemComposition(id);
			if (id == ItemID.BANK_FILLER)
			{
				return new BankItem(id, "Bank filler", 0, BankItem.FILLER, 0, 0, 0, 0, false);
			}
			boolean placeholder = c.getPlaceholderTemplateId() != -1;
			int real = placeholder ? c.getPlaceholderId() : id;
			ItemComposition r = placeholder ? itemManager.getItemComposition(real) : c;
			// Free-to-play worlds add a suffix to members' items
			String name = r.getName().replace(" (Members)", "");
			return new BankItem(real, name, 0, placeholder ? BankItem.PLACEHOLDER : BankItem.NORMAL, 0, 0, 0, r.getHaPrice(), r.isTradeable());
		});
	}

	private BankItem item(Item slot, int tab, int pos)
	{
		BankItem info = info(slot.getId());
		int qty = info.type == BankItem.NORMAL ? slot.getQuantity() : 0;
		long price = info.type == BankItem.FILLER ? 0 : Math.max(0, itemManager.getItemPrice(info.id));
		return new BankItem(info.id, info.name, qty, info.type, tab, pos, price, info.alch, info.tradeable);
	}

	private void publish(BankState now)
	{
		synchronized (this)
		{
			AccountData d = data.copy();
			BankState old = d.current;
			boolean sameLayout = now.sameLayout(old);
			d.current = now;
			if (old == null)
			{
				visitChanged = true;
				sessionStart = now;
			}
			else if (!sameLayout)
			{
				visitChanged = true;
				Map<Integer, Integer> before = old.quantities();
				Map<Integer, Integer> after = now.quantities();
				if (!before.equals(after))
				{
					if (!visitCounted)
					{
						visitCounted = true;
						d.lastVisit = old;
					}
					after.forEach((id, qty) ->
					{
						if (qty > before.getOrDefault(id, 0))
						{
							d.deposits.put(id, now.time);
						}
					});
				}
			}
			data = d;
		}
		refreshUi(false);
	}

	private void endVisit()
	{
		if (data == null || data.current == null || account == null)
		{
			return;
		}
		synchronized (this)
		{
			AccountData d = data.copy();
			d.addHistory(System.currentTimeMillis(), d.current.value());
			data = d;
		}
		save();
		refreshUi(false);
		ExportSettings s = exportSettings();
		if (s.autoExport && visitChanged)
		{
			autoExport(s);
		}
	}

	// ---- Files (background thread)

	private Filepath directory() throws IOException
	{
		Filepath dir = getPluginDirectory();
		dir.createDirectories();
		return dir;
	}

	/** Account whose file was saved most recently, or null. Kept out of the config, which RuneLite may sync online. */
	private String lastAccount()
	{
		String newest = null;
		FileTime time = null;
		try (Stream<Filepath> files = directory().walk(1))
		{
			for (Filepath f : files.collect(Collectors.toList()))
			{
				Matcher m = ACCOUNT_FILE.matcher(f.getFileName());
				if (m.matches() && f.isFile() && (time == null || f.getLastModifiedTime().compareTo(time) > 0))
				{
					newest = m.group(1);
					time = f.getLastModifiedTime();
				}
			}
		}
		catch (IOException ex)
		{
			log.debug("Saved banks could not be listed", ex);
		}
		return newest;
	}

	private void load(String key)
	{
		loading = key;
		executor.submit(() ->
		{
			AccountData d = new AccountData();
			boolean broken = false;
			try
			{
				Filepath file = directory().join(key + ".json");
				if (file.exists())
				{
					try (BufferedReader in = file.openBufferedReader())
					{
						AccountData read = gson.fromJson(in, AccountData.class);
						d = read == null ? d : read.sanitize();
					}
					catch (RuntimeException ex)
					{
						log.warn("Saved bank could not be read, keeping it aside", ex);
						file.moveTo(directory().join(key + ".broken.json"), StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
			catch (IOException ex)
			{
				log.warn("Saved bank could not be opened", ex);
				broken = true;
			}
			AccountData result = d;
			boolean failed = broken;
			clientThread.invoke(() ->
			{
				if (!running || !key.equals(loading))
				{
					return;
				}
				if (failed)
				{
					// Starting empty here would overwrite a file that may still be fine.
					// "loading" stays set, so this is not retried every tick.
					return;
				}
				loading = null;
				priced = reprice(result);
				synchronized (this)
				{
					data = result;
					account = key;
					sessionStart = null;
				}
				visitCounted = false;
				visitRead = false;
				dirty = true;
				refreshUi(true);
			});
		});
	}

	/** Brings the prices of a loaded bank up to date. */
	private boolean reprice(AccountData d)
	{
		if (d.current == null || client.getGameState().getState() < GameState.LOGIN_SCREEN.getState())
		{
			return false;
		}
		List<BankItem> items = new ArrayList<>();
		for (BankItem i : d.current.items)
		{
			items.add(i.type == BankItem.FILLER ? i : i.repriced(id -> Math.max(0, itemManager.getItemPrice(id))));
		}
		d.current = new BankState(d.current.time, items);
		return true;
	}

	private Future<?> save()
	{
		AccountData d;
		String key;
		synchronized (this)
		{
			d = data;
			key = account;
		}
		if (d == null || key == null || d.current == null)
		{
			return null;
		}
		return executor.submit(() ->
		{
			try
			{
				Filepath dir = directory();
				// Write beside the old file first, so a crash cannot leave half a bank
				Filepath tmp = dir.join(key + ".tmp");
				tmp.write(gson.toJson(d));
				tmp.moveTo(dir.join(key + ".json"), StandardCopyOption.REPLACE_EXISTING);
			}
			catch (IOException ex)
			{
				log.warn("Bank could not be saved", ex);
			}
		});
	}

	private void autoExport(ExportSettings s)
	{
		// A search belongs to the moment it was typed, so automatic files take the whole bank
		if (s.scope == ExportSettings.Scope.SEARCH)
		{
			s.scope = ExportSettings.Scope.ALL;
		}
		AccountData d = data;
		String key = account;
		SwingUtilities.invokeLater(() -> ExportDialog.build(this, new Exporter(gson), s, DoseView.apply(this, d.current), d, "", bytes -> executor.submit(() ->
		{
			try
			{
				Filepath dir = directory().join("exports", key);
				dir.createDirectories();
				dir.join(s.fullName()).write(bytes);
			}
			catch (IOException | IllegalArgumentException ex)
			{
				log.warn("Automatic export failed", ex);
			}
		}), m -> log.warn("Automatic export failed: {}", m)));
	}

	// ---- User interface

	private void refreshUi(boolean accountChanged)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.refresh(accountChanged);
			}
			if (priceCard != null)
			{
				priceCard.applyTheme();
			}
			if (window != null && window.isVisible())
			{
				if (accountChanged)
				{
					window.accountChanged();
				}
				else
				{
					window.refresh(false);
				}
			}
		});
	}

	@Override
	public AccountData data()
	{
		return data;
	}

	@Override
	public BankState sessionStart()
	{
		return sessionStart;
	}

	@Override
	public Icons icons()
	{
		return icons;
	}

	@Override
	public void viewChanged()
	{
		refreshUi(false);
	}

	@Override
	public void saveSnapshot(String name)
	{
		synchronized (this)
		{
			if (data == null || data.current == null)
			{
				return;
			}
			AccountData d = data.copy();
			d.snapshots.add(new AccountData.Snapshot(name, d.current));
			data = d;
		}
		save();
		refreshUi(false);
	}

	@Override
	public void deleteSnapshot(AccountData.Snapshot snapshot)
	{
		synchronized (this)
		{
			if (data == null)
			{
				return;
			}
			AccountData d = data.copy();
			d.snapshots.remove(snapshot);
			data = d;
		}
		save();
		refreshUi(false);
	}

	@Override
	public void deleteAccountData()
	{
		String key;
		synchronized (this)
		{
			key = account;
			if (key == null)
			{
				return;
			}
			data = new AccountData();
			sessionStart = null;
		}
		// Runs after any save already waiting, so nothing brings the file back
		executor.submit(() ->
		{
			try
			{
				Filepath dir = directory();
				dir.join(key + ".json").deleteIfExists();
				dir.join(key + ".broken.json").deleteIfExists();
				dir.join(key + ".tmp").deleteIfExists();
			}
			catch (IOException ex)
			{
				log.warn("Saved bank could not be deleted", ex);
			}
		});
		refreshUi(true);
	}

	@Override
	public void openWindow()
	{
		if (window == null)
		{
			window = new BankWindow(this, logo);
			window.placeAsBefore(SwingUtilities.getWindowAncestor(panel));
		}
		window.refresh(false);
		window.setVisible(true);
		window.toFront();
	}

	@Override
	public void openExport(BankState state, String search, Component from)
	{
		if (state == null || data == null)
		{
			return;
		}
		if (exportDialog != null)
		{
			exportDialog.dispose();
		}
		String folder;
		try
		{
			folder = account == null ? getPluginDirectory().toString() : getPluginDirectory().join("exports", account).toString();
		}
		catch (IOException ex)
		{
			folder = "";
		}
		ExportDialog[] ref = new ExportDialog[1];
		ref[0] = new ExportDialog(SwingUtilities.getWindowAncestor(from), this, new Exporter(gson), exportSettings(),
			DoseView.apply(this, state), search, folder,
			s -> configManager.setConfiguration(GROUP, "export", gson.toJson(s)),
			(bytes, name) -> saveAs(ref[0], bytes, name));
		exportDialog = ref[0];
		exportDialog.setVisible(true);
	}

	/** Only the user can turn this on, in the plugin's settings, where RuneLite shows the third-party server warning. */
	@Override
	public boolean priceChartOn()
	{
		return "true".equals(getPref(BankToolkitConfig.PRICE_CHART, ""));
	}

	@Override
	public void openPriceCard(BankItem item, Component from, Point click)
	{
		if (!priceChartOn())
		{
			return;
		}
		if (priceCard != null)
		{
			priceCard.dispose();
		}
		priceCard = new PriceCard(SwingUtilities.getWindowAncestor(from), this, priceHistory, item);
		priceCard.placeNear(click);
		priceCard.setVisible(true);
	}

	private void saveAs(ExportDialog dialog, byte[] bytes, String name)
	{
		String ext = name.substring(name.lastIndexOf('.') + 1);
		List<Filepath> picked = new Filepath.Chooser()
			.setIsSave()
			.setDialogTitle("Save export")
			.addExtensionFilter(ext.toUpperCase(Locale.ROOT), ext)
			.setDefaultExtension(ext)
			.setFileName(name)
			.showDialog(dialog);
		if (picked == null || picked.isEmpty())
		{
			dialog.message(" ");
			return;
		}
		Filepath target = picked.get(0);
		executor.submit(() ->
		{
			String result;
			try
			{
				target.write(bytes);
				result = "Saved: " + target;
			}
			catch (IOException ex)
			{
				log.warn("Export could not be saved", ex);
				result = "Could not save: " + ex.getMessage();
			}
			String text = result;
			SwingUtilities.invokeLater(() -> dialog.message(text));
		});
	}

	private ExportSettings exportSettings()
	{
		String json = configManager.getConfiguration(GROUP, "export");
		if (json != null)
		{
			try
			{
				ExportSettings s = gson.fromJson(json, ExportSettings.class);
				if (s != null)
				{
					return s.sanitize();
				}
			}
			catch (JsonParseException ex)
			{
				log.debug("Export settings were unreadable, using defaults", ex);
			}
		}
		return new ExportSettings();
	}

	@Override
	public void loadIcons(Collection<BankItem> items, Consumer<Map<Integer, BufferedImage>> done)
	{
		Map<Integer, BufferedImage> out = new HashMap<>();
		if (items.isEmpty())
		{
			executor.submit(() -> done.accept(out));
			return;
		}
		List<CompletableFuture<Void>> waits = new ArrayList<>();
		Iterator<BankItem> it = new ArrayList<>(items).iterator();
		// A few at a time, so the game does not stutter
		clientThread.invokeLater(() ->
		{
			for (int n = 0; n < ICONS_PER_TICK && it.hasNext(); n++)
			{
				BankItem i = it.next();
				AsyncBufferedImage img = itemManager.getImage(i.id, Math.max(1, i.qty), false);
				CompletableFuture<Void> f = new CompletableFuture<>();
				img.onLoaded(() -> f.complete(null));
				waits.add(f);
				out.put(i.id, img);
			}
			if (it.hasNext())
			{
				return false;
			}
			CompletableFuture.allOf(waits.toArray(new CompletableFuture[0])).thenRunAsync(() -> done.accept(out), executor);
			return true;
		});
	}

	@Override
	public String getPref(String key, String fallback)
	{
		String v = configManager.getConfiguration(GROUP, key);
		return v == null ? fallback : v;
	}

	@Override
	public void setPref(String key, String value)
	{
		configManager.setConfiguration(GROUP, key, value);
	}
}
