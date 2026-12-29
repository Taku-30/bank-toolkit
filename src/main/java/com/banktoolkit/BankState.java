package com.banktoolkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Contents of a bank at one moment, in container order (tabs 1-9, the main tab, then the potion storage). */
final class BankState
{
	final long time;
	final List<BankItem> items;

	BankState(long time, List<BankItem> items)
	{
		this.time = time;
		this.items = Collections.unmodifiableList(new ArrayList<>(items));
	}

	static long value(Collection<BankItem> items)
	{
		long sum = 0;
		for (BankItem i : items)
		{
			sum += i.value();
		}
		return sum;
	}

	long value()
	{
		return value(items);
	}

	long tabValue(int tab)
	{
		long sum = 0;
		for (BankItem i : items)
		{
			if (i.tab == tab)
			{
				sum += i.value();
			}
		}
		return sum;
	}

	int realCount()
	{
		int n = 0;
		for (BankItem i : items)
		{
			if (i.isReal())
			{
				n++;
			}
		}
		return n;
	}

	/** Amounts by {@link BankItem#key()}. */
	Map<Integer, Integer> quantities()
	{
		Map<Integer, Integer> map = new HashMap<>();
		for (BankItem i : items)
		{
			if (i.isReal())
			{
				map.merge(i.key(), i.amount(), Integer::sum);
			}
		}
		return map;
	}

	boolean sameLayout(BankState o)
	{
		if (o == null || o.items.size() != items.size())
		{
			return false;
		}
		for (int i = 0; i < items.size(); i++)
		{
			if (!items.get(i).sameSlot(o.items.get(i)))
			{
				return false;
			}
		}
		return true;
	}

	/** Item differences from an older state to this one, largest value first. */
	List<Change> changesSince(BankState old)
	{
		Map<Integer, Integer> before = old.quantities();
		Map<Integer, Integer> after = quantities();
		Map<Integer, BankItem> info = new LinkedHashMap<>();
		for (BankItem i : old.items)
		{
			if (i.isReal())
			{
				info.put(i.key(), i);
			}
		}
		// Prices come from the newer state whenever the item is still there
		for (BankItem i : items)
		{
			if (i.isReal())
			{
				info.put(i.key(), i);
			}
		}
		List<Change> out = new ArrayList<>();
		for (BankItem i : info.values())
		{
			int delta = after.getOrDefault(i.key(), 0) - before.getOrDefault(i.key(), 0);
			if (delta != 0)
			{
				out.add(new Change(i, delta));
			}
		}
		out.sort((a, b) -> Long.compare(Math.abs(b.value()), Math.abs(a.value())));
		return out;
	}

	static final class Change
	{
		final BankItem item;
		final int delta;

		Change(BankItem item, int delta)
		{
			this.item = item;
			this.delta = delta;
		}

		long value()
		{
			return item.valueOf(delta);
		}
	}
}
