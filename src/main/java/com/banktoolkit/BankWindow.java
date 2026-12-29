package com.banktoolkit;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Separate window: bank view, changes, value curve and snapshots. */
final class BankWindow extends JFrame
{
	private static final String[] VIEWS = {"Bank", "Changes", "Value", "Snapshots"};
	private static final int ALL = -1;

	/** A saved bank the user can look at or compare with. Null state means the live bank. */
	private static final class Source
	{
		final String label;
		final AccountData.Snapshot snapshot;

		Source(String label, AccountData.Snapshot snapshot)
		{
			this.label = label;
			this.snapshot = snapshot;
		}
	}

	private static final Source LIVE = new Source("Current bank", null);
	private static final Source LAST_VISIT = new Source("Before last visit", null);
	private static final Source SESSION = new Source("Start of session", null);

	private final BankHost host;
	private final JPanel root = new JPanel(new BorderLayout());
	private final CardLayout cards = new CardLayout();
	private final JPanel center = new JPanel(cards);
	private final List<FlatButton> themed = new ArrayList<>();
	private final List<FlatButton> nav = new ArrayList<>();
	private final List<JLabel> dimLabels = new ArrayList<>();
	private final List<JScrollPane> scrolls = new ArrayList<>();

	private final Dropdown<Source> source;
	private final Dropdown<Theme> themePick;
	private final Dropdown<ItemSort> sort;
	private final Dropdown<Source> compare;
	private final Dropdown<Integer> doses;
	private final JPanel tabs = panel(new GridLayout(1, 10, 2, 0));
	private final BankGrid grid;
	private final JScrollPane gridScroll;
	private final JTextField search = new JTextField();
	private final JLabel searchLabel = new JLabel("Search");
	private final Dropdown<GridPainter.Prices> prices;
	private final FlatButton big = button("2x");
	private final JLabel tabValue = new JLabel();
	private final JLabel bankValue = new JLabel();
	private final ItemRows changes;
	private final JLabel changeSum = new JLabel();
	private final ValueChart chart = new ValueChart();
	private final JLabel chartSum = new JLabel();
	private final List<FlatButton> ranges = new ArrayList<>();
	private final JPanel snapshots = panel(null);
	private int days = 30;
	private int tab = ALL;
	private String view = VIEWS[0];
	private Theme theme;

	BankWindow(BankHost host, BufferedImage icon)
	{
		super("Bank Toolkit " + BankToolkitPlugin.VERSION);
		this.host = host;
		setIconImage(icon);
		setDefaultCloseOperation(HIDE_ON_CLOSE);
		setMinimumSize(new Dimension(500, 420));
		theme = pick(Theme.values(), host.getPref("theme", ""), Theme.NATIVE);

		source = add(new Dropdown<>(this::sources, LIVE, s -> s.label, s -> refresh(true)));
		themePick = add(new Dropdown<>(() -> Arrays.asList(Theme.values()), theme, Theme::toString, this::setTheme));
		sort = add(new Dropdown<>(() -> Arrays.asList(ItemSort.values()), ItemSort.BANK, ItemSort::toString, s -> refresh(true)));
		compare = add(new Dropdown<>(this::compareSources, LAST_VISIT, s -> s.label, s -> refresh(true)));

		doses = add(new Dropdown<>(() -> Arrays.asList(DoseView.GAME, 4, 3, 2, 1), DoseView.all(host), n -> "Dose: " + DoseView.label(n), n ->
		{
			if (host.data() != null && host.data().current != null)
			{
				DoseView.setAll(host, host.data().current.items, n);
				host.viewChanged();
			}
		}));
		doses.setToolTipText("Dose size shown for stored potions. Right-click a potion to change only that one.");

		prices = add(new Dropdown<>(() -> Arrays.asList(GridPainter.Prices.values()), GridPainter.Prices.OFF, GridPainter.Prices::toString, this::setPrices));
		prices.setToolTipText("GE price shown under each item: for one item or for the whole stack");

		FlatButton snap = button("Save snapshot");
		snap.addActionListener(e -> askSnapshot());
		FlatButton export = button("Export");
		export.addActionListener(e -> host.openExport(shown(), search.getText(), root));

		JPanel head = panel(new BorderLayout());
		JPanel left = panel(new FlowLayout(FlowLayout.LEFT, 6, 6));
		left.add(source);
		left.add(snap);
		left.add(export);
		JPanel right = panel(new FlowLayout(FlowLayout.RIGHT, 6, 6));
		right.add(themePick);
		head.add(left, BorderLayout.WEST);
		head.add(right, BorderLayout.EAST);

		JPanel navRow = panel(new GridLayout(1, VIEWS.length, 4, 0));
		navRow.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
		for (String v : VIEWS)
		{
			FlatButton b = button(v);
			b.addActionListener(e -> showView(v));
			nav.add(b);
			navRow.add(b);
		}
		JPanel north = panel(new BorderLayout());
		north.add(head, BorderLayout.NORTH);
		north.add(navRow, BorderLayout.SOUTH);

		// Bank view
		grid = new BankGrid(host, i -> host.data() == null ? 0 : host.data().deposited(i));
		gridScroll = scroll(grid);
		// Copying old pixels while scrolling would smear the item info box
		gridScroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
		JPanel controls = panel(new BorderLayout(6, 0));
		controls.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
		searchLabel.setLabelFor(search);
		dimLabels.add(searchLabel);
		controls.add(searchLabel, BorderLayout.WEST);
		controls.add(search, BorderLayout.CENTER);
		JPanel controlsRight = panel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
		controlsRight.add(doses);
		controlsRight.add(sort);
		controlsRight.add(prices);
		controlsRight.add(big);
		controls.add(controlsRight, BorderLayout.EAST);
		search.getDocument().addDocumentListener(BankPanel.onEdit(() -> refresh(true)));
		grid.painter.prices = pick(GridPainter.Prices.values(), host.getPref("prices", ""), GridPainter.Prices.OFF);
		prices.set(grid.painter.prices);
		grid.painter.scale = "true".equals(host.getPref("big", "")) ? 2 : 1;
		big.setToolTipText("Double size");
		big.addActionListener(e ->
		{
			grid.painter.scale = 3 - grid.painter.scale;
			host.setPref("big", String.valueOf(grid.painter.scale == 2));
			refresh(false);
			if (grid.painter.scale == 2 && getWidth() < 860 && getExtendedState() == NORMAL)
			{
				setSize(860, getHeight());
			}
		});
		JPanel bank = panel(new BorderLayout());
		tabs.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		bank.add(tabs, BorderLayout.NORTH);
		bank.add(gridScroll, BorderLayout.CENTER);
		bank.add(controls, BorderLayout.SOUTH);
		center.add(bank, VIEWS[0]);

		// Changes view
		changes = new ItemRows(host);
		JPanel diff = panel(new BorderLayout(0, 6));
		JPanel diffHead = panel(new BorderLayout());
		JPanel diffLeft = panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
		JLabel since = new JLabel("Compare with:");
		dimLabels.add(since);
		diffLeft.add(since);
		diffLeft.add(compare);
		diffHead.add(diffLeft, BorderLayout.WEST);
		diffHead.add(changeSum, BorderLayout.EAST);
		diff.add(diffHead, BorderLayout.NORTH);
		diff.add(scroll(changes), BorderLayout.CENTER);
		center.add(diff, VIEWS[1]);

		// Value view
		JPanel worth = panel(new BorderLayout(0, 6));
		JPanel worthHead = panel(new BorderLayout());
		JPanel rangeRow = panel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		int[] dayOptions = {7, 30, 365, 0};
		String[] dayNames = {"7 days", "30 days", "1 year", "All"};
		for (int i = 0; i < dayOptions.length; i++)
		{
			int d = dayOptions[i];
			FlatButton b = button(dayNames[i]);
			b.putClientProperty("days", d);
			b.addActionListener(e ->
			{
				days = d;
				refresh(false);
			});
			ranges.add(b);
			rangeRow.add(b);
		}
		worthHead.add(rangeRow, BorderLayout.WEST);
		worthHead.add(chartSum, BorderLayout.EAST);
		worth.add(worthHead, BorderLayout.NORTH);
		worth.add(chart, BorderLayout.CENTER);
		center.add(worth, VIEWS[2]);

		// Snapshots view
		snapshots.setLayout(new BoxLayout(snapshots, BoxLayout.Y_AXIS));
		JPanel holder = panel(new BorderLayout());
		holder.add(snapshots, BorderLayout.NORTH);
		center.add(scroll(holder), VIEWS[3]);

		center.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 6));
		JPanel foot = panel(new BorderLayout());
		foot.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		foot.add(tabValue, BorderLayout.WEST);
		foot.add(bankValue, BorderLayout.EAST);

		root.add(north, BorderLayout.NORTH);
		root.add(center, BorderLayout.CENTER);
		root.add(foot, BorderLayout.SOUTH);
		setContentPane(root);
		// Tab icons arrive late as well, not only the ones in the grid
		host.icons().onLoaded(tabs::repaint);
		setSize(560, 720);
		rememberBounds();
		applyTheme();
		refresh(true);
	}

	/** Restores the last position and size, unless that screen is no longer there. */
	void placeAsBefore(Component fallback)
	{
		Matcher m = Pattern.compile("(-?\\d{1,5}),(-?\\d{1,5}),(\\d{3,5}),(\\d{3,5})").matcher(host.getPref("bounds", ""));
		if (m.matches())
		{
			Rectangle r = new Rectangle(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)));
			// The title bar has to be reachable, or the window could not be moved back
			Rectangle grip = new Rectangle(r.x + 40, r.y, r.width - 80, 24);
			for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices())
			{
				Rectangle seen = d.getDefaultConfiguration().getBounds().intersection(grip);
				if (seen.width >= 60 && seen.height >= 12)
				{
					setBounds(r);
					return;
				}
			}
			setSize(r.width, r.height);
		}
		setLocationRelativeTo(fallback);
	}

	private void rememberBounds()
	{
		// Moving fires many events, so only the place where the window stops is saved
		Timer wait = new Timer(400, e ->
		{
			if (isVisible() && getExtendedState() == NORMAL)
			{
				host.setPref("bounds", getX() + "," + getY() + "," + getWidth() + "," + getHeight());
			}
		});
		wait.setRepeats(false);
		addComponentListener(new ComponentAdapter()
		{
			@Override
			public void componentMoved(ComponentEvent e)
			{
				wait.restart();
			}

			@Override
			public void componentResized(ComponentEvent e)
			{
				wait.restart();
			}
		});
	}

	private static <E extends Enum<E>> E pick(E[] all, String name, E fallback)
	{
		for (E e : all)
		{
			if (e.name().equals(name))
			{
				return e;
			}
		}
		return fallback;
	}

	private <B extends FlatButton> B add(B b)
	{
		themed.add(b);
		return b;
	}

	private FlatButton button(String text)
	{
		return add(new FlatButton(text));
	}

	private JPanel panel(LayoutManager layout)
	{
		JPanel p = new JPanel(layout);
		p.setOpaque(false);
		return p;
	}

	private JScrollPane scroll(Component c)
	{
		JScrollPane s = new JScrollPane(c, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		s.getVerticalScrollBar().setUnitIncrement(42);
		scrolls.add(s);
		return s;
	}

	private void setPrices(GridPainter.Prices p)
	{
		grid.painter.prices = p;
		host.setPref("prices", p.name());
		refresh(false);
	}

	private void setTheme(Theme t)
	{
		theme = t;
		host.setPref("theme", t.name());
		applyTheme();
		host.viewChanged();
	}

	private void applyTheme()
	{
		root.setBackground(theme.panel);
		center.setBackground(theme.panel);
		themed.forEach(b -> b.theme(theme));
		dimLabels.forEach(l -> l.setForeground(theme.dim));
		for (JScrollPane s : scrolls)
		{
			s.setBorder(BorderFactory.createLineBorder(theme.edge));
			s.setBackground(theme.slot);
			s.getViewport().setBackground(theme.slot);
			s.getVerticalScrollBar().setBackground(theme.field);
		}
		search.setBackground(theme.field);
		search.setForeground(theme.text);
		search.setCaretColor(theme.text);
		search.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(theme.edge), BorderFactory.createEmptyBorder(4, 6, 4, 6)));
		tabValue.setForeground(theme.text);
		bankValue.setForeground(theme.head);
		chartSum.setForeground(theme.text);
		changeSum.setForeground(theme.text);
		changes.colors(theme.slot, theme.slot, theme.hover, theme.text, theme.dim);
		grid.painter.theme = theme;
		root.repaint();
	}

	private List<Source> sources()
	{
		List<Source> out = new ArrayList<>();
		out.add(LIVE);
		out.addAll(snapshotSources());
		return out;
	}

	private List<Source> compareSources()
	{
		List<Source> out = new ArrayList<>();
		out.add(LAST_VISIT);
		out.add(SESSION);
		out.addAll(snapshotSources());
		return out;
	}

	private List<Source> snapshotSources()
	{
		List<Source> out = new ArrayList<>();
		AccountData d = host.data();
		if (d != null)
		{
			for (AccountData.Snapshot s : d.snapshots)
			{
				// Keep the same object for the picked one so the menu can mark it
				Source picked = source.get().snapshot == s ? source.get() : compare != null && compare.get().snapshot == s ? compare.get() : null;
				out.add(picked != null ? picked : new Source(s.name, s));
			}
		}
		return out;
	}

	/** The bank being looked at: live, or a snapshot. */
	private BankState shown()
	{
		AccountData d = host.data();
		BankState s = source.get().snapshot != null ? source.get().snapshot.state : d == null ? null : d.current;
		return s == null ? null : DoseView.apply(host, s);
	}

	private void showView(String v)
	{
		view = v;
		refresh(false);
	}

	/** Resets choices that belong to another account. */
	void accountChanged()
	{
		source.set(LIVE);
		compare.set(LAST_VISIT);
		tab = ALL;
		refresh(true);
	}

	void refresh(boolean toTop)
	{
		AccountData d = host.data();
		if (source.get().snapshot != null && (d == null || !d.snapshots.contains(source.get().snapshot)))
		{
			source.set(LIVE);
		}
		if (compare.get().snapshot != null && (d == null || !d.snapshots.contains(compare.get().snapshot)))
		{
			compare.set(LAST_VISIT);
		}
		BankState s = shown();
		for (FlatButton b : nav)
		{
			b.setOn(b.getText().equals(view));
		}
		cards.show(center, view);
		if (d == null || s == null)
		{
			tabs.removeAll();
			grid.show(new ArrayList<>());
			changes.show(new ArrayList<>());
			chart.show(new ArrayList<>(), theme);
			snapshots.removeAll();
			tabValue.setText("Open your bank once to see it here.");
			bankValue.setText("");
			root.repaint();
			return;
		}
		boolean fromSnapshot = source.get().snapshot != null;
		if (tab != ALL && s.items.stream().noneMatch(i -> i.tab == tab))
		{
			tab = ALL;
		}
		String q = search.getText().trim().toLowerCase(Locale.ROOT);
		refreshTabs(s, !q.isEmpty());
		doses.setVisible((tab == ALL || tab == BankItem.POTION_TAB) && s.items.stream().anyMatch(BankItem::isPotion));

		List<BankItem> items = new ArrayList<>();
		for (BankItem i : s.items)
		{
			boolean match = q.isEmpty() ? tab == ALL || i.tab == tab : i.type != BankItem.FILLER && i.name.toLowerCase(Locale.ROOT).contains(q);
			if (match && (sort.get() == ItemSort.BANK || i.isReal()))
			{
				items.add(i);
			}
		}
		int at = gridScroll.getVerticalScrollBar().getValue();
		grid.show(GridPainter.sections(sort.get().sorted(items, d::deposited), sort.get(), q.isEmpty() ? tab : ALL));
		SwingUtilities.invokeLater(() -> gridScroll.getVerticalScrollBar().setValue(toTop ? 0 : at));
		prices.setOn(grid.painter.prices != GridPainter.Prices.OFF);
		big.setOn(grid.painter.scale == 2);

		long total = s.value();
		bankValue.setText((fromSnapshot ? "Whole snapshot: " : "Whole bank: ") + Fmt.num(total) + " gp");
		if (!view.equals(VIEWS[0]))
		{
			tabValue.setText("Saved " + Fmt.dateTime(s.time));
		}
		else if (!q.isEmpty())
		{
			tabValue.setText("Search: " + Fmt.num(BankState.value(items)) + " gp, " + Fmt.count(items.size(), "item"));
		}
		else if (tab == ALL)
		{
			tabValue.setText(Fmt.count(s.realCount(), "item"));
		}
		else
		{
			tabValue.setText(Exporter.tabName(tab) + ": " + Fmt.num(s.tabValue(tab)) + " gp");
		}

		refreshChanges(d, s);
		refreshChart(d);
		refreshSnapshots(d);
		root.revalidate();
		root.repaint();
	}

	private void refreshTabs(BankState s, boolean searching)
	{
		tabs.removeAll();
		tabs.add(new TabButton(ALL, null, "Whole bank: " + Fmt.num(s.value()) + " gp", !searching));
		for (int t = 1; t <= 9; t++)
		{
			for (BankItem i : s.items)
			{
				if (i.tab == t && i.type != BankItem.FILLER)
				{
					tabs.add(new TabButton(t, i, Exporter.tabName(t) + ": " + Fmt.num(s.tabValue(t)) + " gp", !searching));
					break;
				}
			}
		}
		// The main tab and the potion storage get their own buttons so their value can be seen alone
		for (int t : new int[]{0, BankItem.POTION_TAB})
		{
			for (BankItem i : s.items)
			{
				if (i.tab == t && i.type != BankItem.FILLER)
				{
					tabs.add(new TabButton(t, i, Exporter.tabName(t) + ": " + Fmt.num(s.tabValue(t)) + " gp", !searching));
					break;
				}
			}
		}
	}

	private void refreshChanges(AccountData d, BankState s)
	{
		Source c = compare.get();
		BankState old = c == LAST_VISIT ? d.lastVisit : c == SESSION ? host.sessionStart() : c.snapshot.state;
		List<ItemRows.Row> rows = new ArrayList<>();
		if (old == null)
		{
			changeSum.setText("Nothing to compare with yet");
			changes.show(rows);
			return;
		}
		long in = 0;
		long out = 0;
		for (BankState.Change ch : s.changesSince(old))
		{
			if (ch.value() > 0)
			{
				in += ch.value();
			}
			else
			{
				out += ch.value();
			}
			String amount = ch.item.isPotion() ? (ch.delta > 0 ? "+" : "") + Fmt.count(ch.delta, "dose") : Fmt.signed(ch.delta);
			String worth = ch.item.price > 0 ? Fmt.signed(ch.value()) + " gp" : "no GE price";
			rows.add(new ItemRows.Row(ch.item, amount, worth, ch.delta > 0 ? theme.gain : theme.loss));
		}
		changeSum.setText(rows.isEmpty() ? "No changes"
			: "Added " + Fmt.signedShort(in) + "   Removed " + Fmt.shortNum(out) + "   Net " + Fmt.signedShort(in + out) + " gp ");
		changes.show(rows);
	}

	private void refreshChart(AccountData d)
	{
		long from = days == 0 ? 0 : System.currentTimeMillis() - days * 24 * AccountData.HOUR;
		List<AccountData.Point> pts = new ArrayList<>();
		for (AccountData.Point p : d.history)
		{
			if (p.time >= from)
			{
				pts.add(p);
			}
		}
		for (FlatButton b : ranges)
		{
			b.setOn((int) b.getClientProperty("days") == days);
		}
		chartSum.setText(pts.size() < 2 ? "" : "Change " + Fmt.signedShort(pts.get(pts.size() - 1).value - pts.get(0).value) + " gp ");
		chart.show(pts, theme);
	}

	private void refreshSnapshots(AccountData d)
	{
		// Buttons made for old rows must not pile up in the theme list
		themed.removeIf(b -> Boolean.TRUE.equals(b.getClientProperty("row")));
		snapshots.removeAll();
		if (d.snapshots.isEmpty())
		{
			JLabel l = new JLabel("No snapshots yet. Save one to view it or compare it with your bank later.");
			l.setForeground(theme.dim);
			l.setBorder(BorderFactory.createEmptyBorder(14, 10, 14, 10));
			snapshots.add(l);
		}
		for (int k = d.snapshots.size() - 1; k >= 0; k--)
		{
			AccountData.Snapshot snap = d.snapshots.get(k);
			JPanel row = new JPanel(new BorderLayout());
			row.setOpaque(false);
			row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, theme.edge), BorderFactory.createEmptyBorder(6, 10, 6, 4)));
			JPanel text = new JPanel(new GridLayout(2, 1));
			text.setOpaque(false);
			JLabel name = new JLabel(snap.name);
			name.setForeground(theme.text);
			JLabel info = new JLabel("Saved " + Fmt.dateTime(snap.state.time) + ", " + Fmt.shortNum(snap.state.value()) + " gp");
			info.setForeground(theme.dim);
			text.add(name);
			text.add(info);
			JPanel act = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 3));
			act.setOpaque(false);
			act.add(rowButton("View", () ->
			{
				source.set(new Source(snap.name, snap));
				view = VIEWS[0];
				refresh(true);
			}));
			act.add(rowButton("Compare", () ->
			{
				source.set(LIVE);
				compare.set(new Source(snap.name, snap));
				view = VIEWS[1];
				refresh(true);
			}));
			act.add(rowButton("Delete", () ->
			{
				int ok = JOptionPane.showConfirmDialog(this, "Delete the snapshot \"" + snap.name + "\"? This can't be undone.",
					"Delete snapshot", JOptionPane.OK_CANCEL_OPTION);
				if (ok == JOptionPane.OK_OPTION)
				{
					host.deleteSnapshot(snap);
				}
			}));
			row.add(text, BorderLayout.CENTER);
			row.add(act, BorderLayout.EAST);
			snapshots.add(row);
		}
		JPanel danger = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 14));
		danger.setOpaque(false);
		danger.add(rowButton("Delete all saved data", this::askDeleteAll));
		snapshots.add(danger);
	}

	private void askDeleteAll()
	{
		Object[] options = {"Delete", "Cancel"};
		int pick = JOptionPane.showOptionDialog(this,
			"Delete the saved bank, all snapshots and the value history of the account shown here?\n"
				+ "Files you have exported are kept, and your bank in the game is not affected.\n\nThis can't be undone.",
			"Delete all saved data", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1]);
		if (pick == 0)
		{
			host.deleteAccountData();
		}
	}

	private FlatButton rowButton(String text, Runnable action)
	{
		FlatButton b = button(text);
		b.putClientProperty("row", true);
		b.theme(theme);
		b.addActionListener(e -> action.run());
		return b;
	}

	private void askSnapshot()
	{
		AccountData d = host.data();
		if (d == null || d.current == null)
		{
			return;
		}
		Object name = JOptionPane.showInputDialog(this, "Snapshot name:", "Save snapshot",
			JOptionPane.PLAIN_MESSAGE, null, null, Fmt.stamp(System.currentTimeMillis()));
		if (name != null && !name.toString().trim().isEmpty())
		{
			host.saveSnapshot(name.toString().trim());
		}
	}

	private final class TabButton extends FlatButton
	{
		private final BankItem item;

		TabButton(int which, BankItem item, String tip, boolean markable)
		{
			super(item == null ? "∞" : "");
			this.item = item;
			theme(BankWindow.this.theme);
			setOn(markable && tab == which);
			setToolTipText(tip);
			getAccessibleContext().setAccessibleName(tip);
			setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
			addActionListener(e ->
			{
				tab = which;
				search.setText("");
				refresh(true);
			});
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(40, 40);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);
			if (item != null)
			{
				((Graphics2D) g).drawImage(host.icons().get(item), (getWidth() - 36) / 2, (getHeight() - 32) / 2, null);
				if (item.tab == 0)
				{
					Color c = BankWindow.this.theme.dim;
					g.setColor(c);
					g.fillRect(getWidth() / 2 - 8, getHeight() - 4, 16, 2);
				}
			}
		}
	}
}
