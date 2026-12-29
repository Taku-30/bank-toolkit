package com.banktoolkit;

import java.util.ArrayList;
import java.util.List;

/**
 * Bottle size used when showing stored potions: one for all, and optionally another for a single potion.
 * Only a view setting, it never touches the game's own choice.
 */
final class DoseView
{
	/** Follow the size chosen in the game. */
	static final int GAME = 0;
	private static final String ALL = "dose";

	private DoseView()
	{
	}

	static String label(int size)
	{
		return size == GAME ? "as in game" : "(" + size + ")";
	}

	private static int read(BankHost host, String key, int fallback)
	{
		String v = host.getPref(key, "");
		return v.matches("[0-4]") ? Integer.parseInt(v) : fallback;
	}

	static int all(BankHost host)
	{
		return read(host, ALL, GAME);
	}

	static int of(BankHost host, BankItem i)
	{
		return read(host, ALL + "." + i.baseId, all(host));
	}

	/** Sets every potion, including ones that had their own choice. */
	static void setAll(BankHost host, List<BankItem> items, int size)
	{
		for (BankItem i : items)
		{
			if (i.isPotion() && !host.getPref(ALL + "." + i.baseId, "").isEmpty())
			{
				host.setPref(ALL + "." + i.baseId, "");
			}
		}
		host.setPref(ALL, String.valueOf(size));
	}

	static void setOne(BankHost host, BankItem i, int size)
	{
		host.setPref(ALL + "." + i.baseId, String.valueOf(size));
	}

	static BankItem apply(BankHost host, BankItem i)
	{
		int size = i.isPotion() ? of(host, i) : GAME;
		return size == GAME ? i : i.withSize(size);
	}

	static BankState apply(BankHost host, BankState s)
	{
		List<BankItem> out = new ArrayList<>();
		for (BankItem i : s.items)
		{
			out.add(apply(host, i));
		}
		return new BankState(s.time, out);
	}
}
