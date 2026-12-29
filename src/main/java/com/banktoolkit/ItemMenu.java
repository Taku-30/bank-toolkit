package com.banktoolkit;

import java.awt.Component;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;
import net.runelite.client.util.LinkBrowser;

/** Click actions shared by every item list. */
final class ItemMenu
{
	private ItemMenu()
	{
	}

	static void openWiki(BankItem i)
	{
		LinkBrowser.browse("https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + i.id
			+ "&name=" + URLEncoder.encode(i.name, StandardCharsets.UTF_8));
	}

	static void openPrices(BankItem i)
	{
		LinkBrowser.browse("https://prices.runescape.wiki/osrs/item/" + i.id);
	}

	static void copy(String text)
	{
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
	}

	static void show(BankItem i, BankHost host, Component on, int x, int y)
	{
		JPopupMenu menu = new JPopupMenu();
		if (i.isPotion())
		{
			JMenu sizes = new JMenu("Dose size");
			for (int size = DoseView.GAME; size <= 4; size++)
			{
				if (size == DoseView.GAME || i.hasSize(size))
				{
					int picked = size;
					JRadioButtonMenuItem item = new JRadioButtonMenuItem(DoseView.label(size), DoseView.of(host, i) == size);
					item.addActionListener(e ->
					{
						DoseView.setOne(host, i, picked);
						host.viewChanged();
					});
					sizes.add(item);
				}
			}
			menu.add(sizes);
			menu.addSeparator();
		}
		add(menu, "Open OSRS Wiki", () -> openWiki(i));
		if (i.tradeable)
		{
			Point at = new Point(x, y);
			SwingUtilities.convertPointToScreen(at, on);
			if (host.priceChartOn())
			{
				add(menu, "Show price chart", () -> host.openPriceCard(i, on, at));
			}
			else
			{
				JMenuItem off = new JMenuItem("Price chart (turn on in settings)");
				off.setEnabled(false);
				menu.add(off);
			}
			add(menu, "Open price page in browser", () -> openPrices(i));
		}
		menu.addSeparator();
		add(menu, "Copy name", () -> copy(i.name));
		add(menu, "Copy ID", () -> copy(String.valueOf(i.id)));
		menu.show(on, x, y);
	}

	private static void add(JPopupMenu menu, String text, Runnable action)
	{
		JMenuItem item = new JMenuItem(text);
		item.addActionListener(e -> action.run());
		menu.add(item);
	}
}
