package com.banktoolkit;

import java.util.function.IntToLongFunction;

/** One bank slot. Immutable, so it can be shared between threads. */
final class BankItem
{
	static final int NORMAL = 0;
	static final int PLACEHOLDER = 1;
	static final int FILLER = 2;
	/** Potion in the potion storage, counted in doses. */
	static final int POTION = 3;
	/** Tab number used for the potion storage. */
	static final int POTION_TAB = 10;

	final int id;
	final String name;
	final int qty;
	final int type;
	/** 0 is the main tab, 1-9 are the numbered tabs, 10 is the potion storage. */
	final int tab;
	/** Position inside the tab. */
	final int slot;
	/** GE price for one item, 0 when there is none. */
	final long price;
	final int alch;
	final boolean tradeable;
	/** Potions only: all stored doses, doses in one bottle, and the fullest bottle's id. */
	final int doses;
	final int perBottle;
	final int baseId;
	private final Bottle[] bottles;
	private final int gameSize;

	BankItem(int id, String name, int qty, int type, int tab, int slot, long price, int alch, boolean tradeable)
	{
		this(id, name, qty, type, tab, slot, price, alch, tradeable, 0, 0, 0, null, 0);
	}

	private BankItem(int id, String name, int qty, int type, int tab, int slot, long price, int alch, boolean tradeable,
		int doses, int perBottle, int baseId, Bottle[] bottles, int gameSize)
	{
		this.id = id;
		this.name = name;
		this.qty = qty;
		this.type = type;
		this.tab = tab;
		this.slot = slot;
		this.price = price;
		this.alch = alch;
		this.tradeable = tradeable;
		this.doses = doses;
		this.perBottle = perBottle;
		this.baseId = baseId;
		this.bottles = bottles;
		this.gameSize = gameSize;
	}

	/**
	 * @param bottles every bottle size, index 0 is one dose. Null where a size does not exist.
	 * @param gameSize size chosen in the game
	 */
	static BankItem potion(Bottle[] bottles, int gameSize, int baseId, int slot, int doses)
	{
		Bottle b = bottles[gameSize - 1];
		return new BankItem(b.id, b.name, doses / gameSize, POTION, POTION_TAB, slot, b.price, b.alch, b.tradeable,
			doses, gameSize, baseId, bottles, gameSize);
	}

	boolean hasSize(int size)
	{
		return isPotion() && bottles != null && size >= 1 && size <= bottles.length && bottles[size - 1] != null;
	}

	/** The same doses shown in another bottle size, or in the closest smaller one that exists. The value stays the same. */
	BankItem withSize(int size)
	{
		int n = size;
		while (n > 0 && !hasSize(n))
		{
			n--;
		}
		if (n == 0 || n == perBottle)
		{
			return this;
		}
		Bottle b = bottles[n - 1];
		return new BankItem(b.id, b.name, doses / n, type, tab, slot, b.price, b.alch, b.tradeable, doses, n, baseId, bottles, gameSize);
	}

	BankItem repriced(IntToLongFunction prices)
	{
		if (!isPotion() || bottles == null)
		{
			return new BankItem(id, name, qty, type, tab, slot, prices.applyAsLong(id), alch, tradeable, doses, perBottle, baseId, bottles, gameSize);
		}
		Bottle[] fresh = new Bottle[bottles.length];
		for (int n = 0; n < fresh.length; n++)
		{
			Bottle b = bottles[n];
			fresh[n] = b == null ? null : new Bottle(b.id, b.name, prices.applyAsLong(b.id), b.alch, b.tradeable);
		}
		return potion(fresh, gameSize, baseId, slot, doses);
	}

	long value()
	{
		return valueOf(amount());
	}

	/** Value of an amount given in doses for potions and in items for everything else. */
	long valueOf(long amount)
	{
		if (!isPotion())
		{
			return price * amount;
		}
		// Always priced by the size chosen in the game, so changing the view never changes the bank's value
		return hasSize(gameSize) ? bottles[gameSize - 1].price * amount / gameSize : price * amount / perBottle;
	}

	boolean isPotion()
	{
		return type == POTION && perBottle > 0;
	}

	/** What to follow between two banks: doses for potions, so partly used bottles count too. */
	int amount()
	{
		return isPotion() ? doses : qty;
	}

	/** Same for every bottle size of a stored potion, and never the same as a bank item's. */
	int key()
	{
		return isPotion() ? -baseId : id;
	}

	boolean isReal()
	{
		return type == NORMAL || type == POTION;
	}

	boolean sameSlot(BankItem o)
	{
		return id == o.id && qty == o.qty && type == o.type && tab == o.tab && slot == o.slot && doses == o.doses;
	}

	static final class Bottle
	{
		final int id;
		final String name;
		final long price;
		final int alch;
		final boolean tradeable;

		Bottle(int id, String name, long price, int alch, boolean tradeable)
		{
			this.id = id;
			this.name = name;
			this.price = price;
			this.alch = alch;
			this.tradeable = tradeable;
		}
	}
}
