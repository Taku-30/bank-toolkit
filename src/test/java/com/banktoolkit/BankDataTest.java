package com.banktoolkit;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class BankDataTest
{
	private static BankItem item(int id, String name, int qty, int tab, int slot, long price)
	{
		return new BankItem(id, name, qty, BankItem.NORMAL, tab, slot, price, 0, price > 0);
	}

	/** Prayer potions stored as four-dose bottles worth 10,000 gp. Two-dose bottles don't exist here. */
	private static BankItem potion(int doses)
	{
		BankItem.Bottle[] bottles = {
			new BankItem.Bottle(143, "Prayer potion(1)", 2_000, 0, true),
			null,
			new BankItem.Bottle(139, "Prayer potion(3)", 7_000, 0, true),
			new BankItem.Bottle(2434, "Prayer potion(4)", 10_000, 0, true)};
		return BankItem.potion(bottles, 4, 2434, 0, doses);
	}

	private static BankState state(BankItem... items)
	{
		return new BankState(1, Arrays.asList(items));
	}

	@Test
	public void changesListGainsAndLossesByValue()
	{
		BankState before = state(item(1, "Shark", 10, 1, 0, 800), item(2, "Coal", 5, 1, 1, 100));
		BankState after = state(item(1, "Shark", 4, 1, 0, 800), item(3, "Whip", 1, 1, 1, 600_000));
		List<BankState.Change> changes = after.changesSince(before);
		assertEquals(3, changes.size());
		assertEquals("Whip", changes.get(0).item.name);
		assertEquals(-4_800, changes.get(1).value());
		assertEquals(-5, changes.get(2).delta);
	}

	@Test
	public void bottleSizeChangesTheViewButNotTheValue()
	{
		BankItem four = potion(115);
		BankItem three = four.withSize(3);
		assertEquals(28, four.qty);
		assertEquals(38, three.qty);
		assertEquals(139, three.id);
		assertEquals(287_500, four.value());
		assertEquals(four.value(), three.value());
		assertEquals(four.key(), three.key());
	}

	@Test
	public void missingBottleSizeFallsBackToSmaller()
	{
		assertEquals(143, potion(8).withSize(2).id);
		BankItem unchanged = potion(8);
		assertSame(unchanged, unchanged.withSize(4));
	}

	@Test
	public void historyKeepsOnePointAnHour()
	{
		AccountData d = new AccountData();
		d.addHistory(0, 1);
		d.addHistory(AccountData.HOUR / 2, 2);
		d.addHistory(AccountData.HOUR - 1, 3);
		d.addHistory(AccountData.HOUR * 2, 4);
		assertEquals(3, d.history.size());
		assertEquals(3, d.history.get(1).value);
	}

	@Test
	public void bankMemoryTextKeepsItsFormat() throws IOException
	{
		ExportSettings s = new ExportSettings();
		s.format = ExportSettings.Format.TXT;
		BankState b = state(item(556, "Air rune", 55636, 1, 0, 5), new BankItem(554, "Fire rune", 0, BankItem.PLACEHOLDER, 1, 1, 5, 0, true));
		AccountData d = new AccountData();
		String text = new Exporter(new Gson()).text(s.select(b, d, ""), s, d, 1, Collections.emptyMap());
		assertEquals("Item id\tItem name\tItem quantity\n556\tAir rune\t55636\n", text);
	}

	@Test
	public void csvQuotesTheSeparator() throws IOException
	{
		ExportSettings s = new ExportSettings();
		s.format = ExportSettings.Format.CSV;
		AccountData d = new AccountData();
		String text = new Exporter(new Gson()).text(state(item(1, "A;B", 1, 0, 0, 0)).items, s, d, 1, Collections.emptyMap());
		assertTrue(text, text.contains("1;\"A;B\";1;main;;"));
	}

	@Test
	public void numbersReadNaturally()
	{
		assertEquals("2,789,195", Fmt.num(2_789_195));
		assertEquals("2.7M", Fmt.shortNum(2_789_195));
		assertEquals("-33.3K", Fmt.shortNum(-33_386));
		assertEquals("1 dose", Fmt.count(1, "dose"));
		assertEquals("0 items", Fmt.count(0, "item"));
	}
}
