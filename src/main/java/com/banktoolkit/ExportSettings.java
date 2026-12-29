package com.banktoolkit;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Export choices. Saved as JSON in the plugin's configuration. */
final class ExportSettings
{
	enum Format
	{
		HTML, PNG, TXT, CSV, JSON;

		String ext()
		{
			return name().toLowerCase(Locale.ROOT);
		}
	}

	enum Scope
	{
		ALL, SEARCH, TABS
	}

	enum Delimiter
	{
		SEMICOLON("Semicolon (European Excel)", ';'), COMMA("Comma", ','), TAB("Tab", '\t');

		private final String label;
		final char c;

		Delimiter(String label, char c)
		{
			this.label = label;
			this.c = c;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	enum Field
	{
		ID("Item ID", "id"), NAME("Name", "name"), QTY("Quantity", "quantity"), TAB("Tab", "tab"),
		DOSES("Doses", "doses"), POS("Row and column", "position"), PRICE("GE price", "price"), TOTAL("Stack value", "value"),
		ALCH("High alch", "highAlch"), DEPOSITED("Last deposited", "deposited");

		final String label;
		final String json;

		Field(String label, String json)
		{
			this.label = label;
			this.json = json;
		}
	}

	Format format = Format.HTML;
	Theme theme = Theme.NATIVE;
	/** Off by default: opening the file then contacts no one. */
	boolean livePrices;
	boolean embedIcons = true;
	boolean bankMemoryStyle = true;
	Delimiter delimiter = Delimiter.SEMICOLON;
	boolean group;
	Scope scope = Scope.ALL;
	Set<Integer> tabs = new TreeSet<>(Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, BankItem.POTION_TAB));
	boolean placeholders = true;
	boolean tradeableOnly;
	long minValue;
	ItemSort sort = ItemSort.BANK;
	Set<Field> fields = EnumSet.of(Field.ID, Field.NAME, Field.QTY, Field.TAB, Field.PRICE, Field.TOTAL);
	String fileName = "bank";
	boolean dateInName = true;
	boolean autoExport;

	ExportSettings sanitize()
	{
		ExportSettings d = new ExportSettings();
		format = format == null ? d.format : format;
		theme = theme == null ? d.theme : theme;
		delimiter = delimiter == null ? d.delimiter : delimiter;
		scope = scope == null ? d.scope : scope;
		sort = sort == null ? d.sort : sort;
		tabs = tabs == null ? d.tabs : new TreeSet<>(tabs);
		fileName = fileName == null ? d.fileName : fileName;
		if (fields == null)
		{
			fields = d.fields;
		}
		else
		{
			Set<Field> f = EnumSet.noneOf(Field.class);
			fields.stream().filter(x -> x != null).forEach(f::add);
			fields = f;
		}
		return this;
	}

	String fullName()
	{
		String base = fileName.replaceAll("[^\\p{L}\\p{N} ._()-]", "").trim().replaceAll("^\\.+|\\.+$", "");
		return (base.isEmpty() ? "bank" : base)
			+ (dateInName ? "-" + LocalDate.now() : "") + "." + format.ext();
	}

	/** True when the format always writes a fixed set of columns. */
	boolean fixedFields()
	{
		return format == Format.HTML || format == Format.PNG || format == Format.TXT && bankMemoryStyle;
	}

	List<BankItem> select(BankState state, AccountData data, String search)
	{
		String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
		boolean picture = format == Format.HTML || format == Format.PNG;
		boolean filtered = tradeableOnly || minValue > 0;
		List<BankItem> out = new ArrayList<>();
		for (BankItem i : state.items)
		{
			if (!i.isReal() && (!placeholders || filtered || i.type == BankItem.FILLER && !picture || format == Format.TXT && bankMemoryStyle)
				|| scope == Scope.TABS && !tabs.contains(i.tab)
				|| scope == Scope.SEARCH && !q.isEmpty() && !(i.type != BankItem.FILLER && i.name.toLowerCase(Locale.ROOT).contains(q))
				|| tradeableOnly && !i.tradeable
				|| i.value() < minValue)
			{
				continue;
			}
			out.add(i);
		}
		return sort.sorted(out, data::deposited);
	}
}
