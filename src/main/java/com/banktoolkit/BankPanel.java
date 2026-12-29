package com.banktoolkit;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;

/** Sidebar: quick search through the remembered bank. */
final class BankPanel extends PluginPanel
{
	private static final Color QTY = new Color(0xffe45c);

	private final BankHost host;
	private final JLabel status = new JLabel();
	private final JLabel value = new JLabel();
	private final JLabel change = new JLabel();
	private final JLabel hint = new JLabel();
	private final JTextField search = new JTextField();
	private final JComboBox<ItemSort> sort = new JComboBox<>(ItemSort.values());
	private final JButton window = new JButton("Open window");
	private final JButton export = new JButton("Export");
	private final ItemRows rows;
	private final JScrollPane scroll;

	BankPanel(BankHost host)
	{
		super(false);
		this.host = host;
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Bank Toolkit");
		title.setForeground(Color.WHITE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
		JLabel version = new JLabel("v" + BankToolkitPlugin.VERSION);
		version.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		version.setToolTipText("Bank Toolkit " + BankToolkitPlugin.VERSION);
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setOpaque(false);
		titleRow.add(title, BorderLayout.WEST);
		titleRow.add(version, BorderLayout.EAST);
		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		value.setForeground(ColorScheme.BRAND_ORANGE);

		JPanel buttons = new JPanel(new GridLayout(1, 2, 6, 0));
		buttons.setOpaque(false);
		buttons.add(window);
		buttons.add(export);
		window.setMargin(new Insets(4, 2, 4, 2));
		export.setMargin(new Insets(4, 2, 4, 2));
		window.addActionListener(e -> host.openWindow());
		export.addActionListener(e -> host.openExport(host.data().current, search.getText(), this));

		search.setToolTipText("Search items by name");
		search.getAccessibleContext().setAccessibleName("Search items");
		sort.setSelectedItem(sortPref());
		sort.addActionListener(e ->
		{
			host.setPref("panelSort", ((ItemSort) sort.getSelectedItem()).name());
			refresh(true);
		});
		search.getDocument().addDocumentListener(onEdit(() -> refresh(true)));

		JPanel top = new JPanel();
		top.setOpaque(false);
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		JPanel find = new JPanel(new BorderLayout(6, 0));
		find.setOpaque(false);
		JLabel findLabel = new JLabel("Search");
		findLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		find.add(findLabel, BorderLayout.WEST);
		find.add(search, BorderLayout.CENTER);
		for (JComponent c : new JComponent[]{titleRow, status, value, change, buttons, find, sort, hint})
		{
			c.setAlignmentX(LEFT_ALIGNMENT);
			top.add(c);
			if (c == change || c == buttons || c == find)
			{
				top.add(Box.createVerticalStrut(6));
			}
		}
		add(top, BorderLayout.NORTH);

		rows = new ItemRows(host);
		rows.colors(ColorScheme.DARK_GRAY_COLOR, ColorScheme.DARKER_GRAY_COLOR, ColorScheme.DARKER_GRAY_HOVER_COLOR, Color.WHITE, ColorScheme.LIGHT_GRAY_COLOR);
		scroll = new JScrollPane(rows, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(null);
		add(scroll, BorderLayout.CENTER);
		refresh(true);
	}

	static DocumentListener onEdit(Runnable r)
	{
		return new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				r.run();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				r.run();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				r.run();
			}
		};
	}

	private ItemSort sortPref()
	{
		String s = host.getPref("panelSort", "");
		for (ItemSort i : ItemSort.values())
		{
			if (i.name().equals(s))
			{
				return i;
			}
		}
		return ItemSort.BANK;
	}

	void refresh(boolean toTop)
	{
		AccountData d = host.data();
		boolean has = d != null && d.current != null;
		window.setEnabled(has);
		export.setEnabled(has);
		List<ItemRows.Row> out = new ArrayList<>();
		ItemSort s = (ItemSort) sort.getSelectedItem();
		String note = "";
		if (!has)
		{
			status.setText("No bank saved yet");
			value.setText(" ");
			change.setText(" ");
			note = "Log in and open your bank once.";
		}
		else
		{
			status.setText("Saved " + Fmt.dateTime(d.current.time));
			value.setText(Fmt.num(d.current.value()) + " gp");
			long delta = d.lastVisit == null ? 0 : d.current.changesSince(d.lastVisit).stream().mapToLong(BankState.Change::value).sum();
			change.setText(d.lastVisit == null ? " " : "Last visit: " + Fmt.signedShort(delta) + " gp");
			change.setForeground(delta < 0 ? Theme.DARK.loss : delta > 0 ? Theme.DARK.gain : ColorScheme.LIGHT_GRAY_COLOR);
			String q = search.getText().trim().toLowerCase(Locale.ROOT);
			for (BankItem i : s.sorted(DoseView.apply(host, d.current).items, d::deposited))
			{
				if (i.isReal() && i.name.toLowerCase(Locale.ROOT).contains(q))
				{
					out.add(new ItemRows.Row(i, i.isPotion() ? "× " + Fmt.num(i.qty) + ", " + Fmt.count(i.doses, "dose") : "× " + Fmt.num(i.qty), right(i, s, d), QTY));
				}
			}
			if (out.isEmpty())
			{
				note = "No items found.";
			}
			else if (s == ItemSort.RECENT && d.deposits.isEmpty())
			{
				note = "No deposits seen yet.";
			}
		}
		hint.setText(note);
		hint.setVisible(!note.isEmpty());
		int at = scroll.getVerticalScrollBar().getValue();
		rows.show(out);
		SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(toTop ? 0 : at));
	}

	private static String right(BankItem i, ItemSort s, AccountData d)
	{
		long t = d.deposited(i);
		if (s == ItemSort.RECENT && t > 0)
		{
			return Fmt.dateTime(t);
		}
		if (i.price <= 0)
		{
			return "no GE price";
		}
		return s == ItemSort.ITEM_VALUE ? Fmt.shortNum(i.price) + " each" : Fmt.shortNum(i.value()) + " gp";
	}
}
