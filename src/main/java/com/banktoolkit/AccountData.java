package com.banktoolkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything saved for one account. Treated as frozen once published:
 * the plugin changes a copy and then swaps it in.
 */
final class AccountData
{
	static final long HOUR = 60 * 60 * 1000L;
	private static final int MAX_HISTORY = 5000;

	int version = 1;
	BankState current;
	/** Bank as it was before the latest visit that changed something. */
	BankState lastVisit;
	List<Snapshot> snapshots = new ArrayList<>();
	List<Point> history = new ArrayList<>();
	/** Item key to the time its amount was last seen to grow. */
	Map<Integer, Long> deposits = new HashMap<>();

	AccountData copy()
	{
		AccountData c = new AccountData();
		c.current = current;
		c.lastVisit = lastVisit;
		c.snapshots = new ArrayList<>(snapshots);
		c.history = new ArrayList<>(history);
		c.deposits = new HashMap<>(deposits);
		return c;
	}

	/** Fills anything missing from an old or hand-edited file. */
	AccountData sanitize()
	{
		if (snapshots == null)
		{
			snapshots = new ArrayList<>();
		}
		snapshots.removeIf(s -> s == null || s.state == null || s.state.items == null);
		if (history == null)
		{
			history = new ArrayList<>();
		}
		if (deposits == null)
		{
			deposits = new HashMap<>();
		}
		if (current != null && current.items == null)
		{
			current = null;
		}
		if (lastVisit != null && lastVisit.items == null)
		{
			lastVisit = null;
		}
		return this;
	}

	/** Keeps at most one point an hour, always the newest. */
	void addHistory(long time, long value)
	{
		int n = history.size();
		if (n > 1 && time - history.get(n - 2).time < HOUR)
		{
			history.remove(n - 1);
		}
		history.add(new Point(time, value));
		if (history.size() > MAX_HISTORY)
		{
			history.remove(0);
		}
	}

	long deposited(BankItem i)
	{
		Long t = i.isReal() ? deposits.get(i.key()) : null;
		return t == null ? 0 : t;
	}

	static final class Snapshot
	{
		final String name;
		final BankState state;

		Snapshot(String name, BankState state)
		{
			this.name = name;
			this.state = state;
		}
	}

	static final class Point
	{
		final long time;
		final long value;

		Point(long time, long value)
		{
			this.time = time;
			this.value = value;
		}
	}
}
