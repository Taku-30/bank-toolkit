package com.banktoolkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToLongFunction;

enum ItemSort
{
	BANK("Bank order", "bank"),
	STACK_VALUE("Highest stack value", "value"),
	ITEM_VALUE("Highest item price", "price"),
	NAME("Name A–Z", "name"),
	RECENT("Last deposited", "recent");

	private final String label;
	/** Name of the same order in the exported HTML page. */
	final String key;

	ItemSort(String label, String key)
	{
		this.label = label;
		this.key = key;
	}

	List<BankItem> sorted(List<BankItem> in, ToLongFunction<BankItem> deposited)
	{
		List<BankItem> out = new ArrayList<>(in);
		// List.sort is stable, so ties stay in bank order
		switch (this)
		{
			case STACK_VALUE:
				out.sort(Comparator.comparingLong(BankItem::value).reversed());
				break;
			case ITEM_VALUE:
				out.sort(Comparator.comparingLong((BankItem i) -> i.price).reversed());
				break;
			case NAME:
				out.sort(Comparator.comparing(i -> i.name, String.CASE_INSENSITIVE_ORDER));
				break;
			case RECENT:
				out.sort(Comparator.comparingLong(deposited).reversed());
				break;
			default:
				break;
		}
		return out;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
