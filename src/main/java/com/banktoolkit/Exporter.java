package com.banktoolkit;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;

/** Turns selected items into file contents. Has no RuneLite dependencies. */
final class Exporter
{
	static final int[] TAB_ORDER = {1, 2, 3, 4, 5, 6, 7, 8, 9, 0, BankItem.POTION_TAB};

	private final Gson gson;

	Exporter(Gson gson)
	{
		this.gson = gson;
	}

	static String tabName(int tab)
	{
		return tab == 0 ? "Main tab" : tab == BankItem.POTION_TAB ? "Potion storage" : "Tab " + tab;
	}

	private static String tabKey(int tab)
	{
		return tab == 0 ? "main" : tab == BankItem.POTION_TAB ? "potions" : String.valueOf(tab);
	}

	/** Text formats only. Icons are needed only for HTML with embedded pictures. */
	String text(List<BankItem> items, ExportSettings s, AccountData data, long time, Map<Integer, BufferedImage> icons) throws IOException
	{
		switch (s.format)
		{
			case HTML:
				return html(items, s, data, time, icons);
			case CSV:
				return csv(items, s, data);
			case JSON:
				return json(items, s, data, time);
			default:
				return s.bankMemoryStyle ? bankMemory(items) : table(items, s, data);
		}
	}

	private static String bankMemory(List<BankItem> items)
	{
		StringBuilder b = new StringBuilder("Item id\tItem name\tItem quantity\n");
		for (BankItem i : items)
		{
			b.append(i.id).append('\t').append(i.name).append('\t').append(i.qty).append('\n');
		}
		return b.toString();
	}

	private static Object field(ExportSettings.Field f, BankItem i, AccountData data)
	{
		switch (f)
		{
			case ID:
				return i.id;
			case NAME:
				return i.name;
			case QTY:
				return i.qty;
			case TAB:
				return tabKey(i.tab);
			case DOSES:
				return i.isPotion() ? i.doses : null;
			case POS:
				return (i.slot / 8 + 1) + ":" + (i.slot % 8 + 1);
			case PRICE:
				return i.price > 0 ? i.price : null;
			case TOTAL:
				return i.price > 0 ? i.value() : null;
			case ALCH:
				return i.alch > 0 ? i.alch : null;
			default:
				long t = data.deposited(i);
				return t > 0 ? Fmt.iso(t) : null;
		}
	}

	private static String csv(List<BankItem> items, ExportSettings s, AccountData data)
	{
		List<String> lines = new ArrayList<>();
		List<String> row = new ArrayList<>();
		for (ExportSettings.Field f : s.fields)
		{
			row.add(quote(f.label, s.delimiter.c));
		}
		String d = String.valueOf(s.delimiter.c);
		lines.add(String.join(d, row));
		for (BankItem i : items)
		{
			row.clear();
			for (ExportSettings.Field f : s.fields)
			{
				Object v = field(f, i, data);
				row.add(v == null ? "" : quote(v.toString(), s.delimiter.c));
			}
			lines.add(String.join(d, row));
		}
		return String.join("\r\n", lines) + "\r\n";
	}

	private static String quote(String v, char delimiter)
	{
		return v.indexOf(delimiter) >= 0 || v.indexOf('"') >= 0 ? '"' + v.replace("\"", "\"\"") + '"' : v;
	}

	private String json(List<BankItem> items, ExportSettings s, AccountData data, long time)
	{
		JsonObject root = new JsonObject();
		root.addProperty("bankTime", Fmt.iso(time));
		if (s.group)
		{
			JsonArray tabs = new JsonArray();
			for (int t : TAB_ORDER)
			{
				List<BankItem> in = inTab(items, t);
				if (!in.isEmpty())
				{
					JsonObject o = new JsonObject();
					o.addProperty("tab", tabKey(t));
					o.addProperty("value", BankState.value(in));
					o.add("items", jsonItems(in, s, data));
					tabs.add(o);
				}
			}
			root.add("tabs", tabs);
		}
		else
		{
			root.add("items", jsonItems(items, s, data));
		}
		return gson.newBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
	}

	private static JsonArray jsonItems(List<BankItem> items, ExportSettings s, AccountData data)
	{
		JsonArray out = new JsonArray();
		for (BankItem i : items)
		{
			JsonObject o = new JsonObject();
			for (ExportSettings.Field f : s.fields)
			{
				Object v = field(f, i, data);
				if (v instanceof Number)
				{
					o.add(f.json, new JsonPrimitive((Number) v));
				}
				else if (v != null)
				{
					o.addProperty(f.json, v.toString());
				}
			}
			out.add(o);
		}
		return out;
	}

	private static String table(List<BankItem> items, ExportSettings s, AccountData data)
	{
		if (!s.group)
		{
			return tableOf(items, s, data);
		}
		List<String> parts = new ArrayList<>();
		for (int t : TAB_ORDER)
		{
			List<BankItem> in = inTab(items, t);
			if (!in.isEmpty())
			{
				parts.add(tabName(t) + ", " + Fmt.num(BankState.value(in)) + " gp\n" + tableOf(in, s, data));
			}
		}
		return String.join("\n", parts);
	}

	private static String tableOf(List<BankItem> items, ExportSettings s, AccountData data)
	{
		List<ExportSettings.Field> fields = new ArrayList<>(s.fields);
		int n = fields.size();
		int[] width = new int[n];
		boolean[] right = new boolean[n];
		List<String[]> rows = new ArrayList<>();
		String[] head = new String[n];
		for (int c = 0; c < n; c++)
		{
			head[c] = fields.get(c).label;
			width[c] = head[c].length();
		}
		rows.add(head);
		for (BankItem i : items)
		{
			String[] r = new String[n];
			for (int c = 0; c < n; c++)
			{
				Object v = field(fields.get(c), i, data);
				boolean number = v instanceof Number;
				right[c] |= number;
				r[c] = v == null ? "-" : number && fields.get(c) != ExportSettings.Field.ID ? Fmt.num(((Number) v).longValue()) : v.toString();
				width[c] = Math.max(width[c], r[c].length());
			}
			rows.add(r);
		}
		StringBuilder out = new StringBuilder();
		for (int k = 0; k < rows.size(); k++)
		{
			StringBuilder line = new StringBuilder();
			for (int c = 0; c < n; c++)
			{
				String v = rows.get(k)[c];
				String pad = " ".repeat(width[c] - v.length());
				line.append(c == 0 ? "" : "  ").append(right[c] ? pad + v : v + pad);
			}
			out.append(line.toString().replaceAll("\\s+$", "")).append('\n');
			if (k == 0)
			{
				out.append("-".repeat(Arrays.stream(width).sum() + 2 * (n - 1))).append('\n');
			}
		}
		return out.toString();
	}

	private static List<BankItem> inTab(List<BankItem> items, int tab)
	{
		List<BankItem> out = new ArrayList<>();
		for (BankItem i : items)
		{
			if (i.tab == tab)
			{
				out.add(i);
			}
		}
		return out;
	}

	private String html(List<BankItem> items, ExportSettings s, AccountData data, long time, Map<Integer, BufferedImage> icons) throws IOException
	{
		String page;
		try (InputStream in = Exporter.class.getResourceAsStream("bank.html"))
		{
			if (in == null)
			{
				throw new IOException("bank.html is missing");
			}
			page = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		JsonArray tabs = new JsonArray();
		JsonObject prices = new JsonObject();
		JsonObject alch = new JsonObject();
		for (int t = 0; t <= BankItem.POTION_TAB; t++)
		{
			JsonObject tab = new JsonObject();
			tab.addProperty("name", tabName(t));
			JsonArray list = new JsonArray();
			// The page sorts by itself, so hand it over in bank order
			List<BankItem> in = inTab(items, t);
			in.sort((a, b) -> Integer.compare(a.slot, b.slot));
			for (BankItem i : in)
			{
				JsonArray a = new JsonArray();
				a.add(i.id);
				a.add(i.name);
				a.add(i.qty);
				a.add(data.deposited(i));
				a.add(i.type);
				a.add(i.doses);
				a.add(i.perBottle);
				list.add(a);
				if (i.price > 0)
				{
					JsonObject p = new JsonObject();
					p.addProperty("high", i.price);
					prices.add(String.valueOf(i.id), p);
				}
				if (i.alch > 0)
				{
					alch.addProperty(String.valueOf(i.id), i.alch);
				}
			}
			tab.add("items", list);
			tabs.add(tab);
		}
		JsonObject cfg = new JsonObject();
		cfg.addProperty("theme", s.theme.key);
		cfg.addProperty("sort", s.sort.key);
		cfg.addProperty("live", s.livePrices);
		cfg.addProperty("key", "e" + System.currentTimeMillis());
		cfg.addProperty("time", time);
		cfg.add("prices", prices);
		cfg.addProperty("stamp", time);
		cfg.add("alch", alch);
		JsonObject pics = new JsonObject();
		if (s.embedIcons)
		{
			for (Map.Entry<Integer, BufferedImage> e : icons.entrySet())
			{
				pics.addProperty(String.valueOf(e.getKey()), "data:image/png;base64," + Base64.getEncoder().encodeToString(png(e.getValue())));
			}
		}
		cfg.add("icons", pics);
		Gson safe = gson.newBuilder().create(); // HTML escaping stays on: the data sits inside a script tag
		return page.replace("/*DATA*/", safe.toJson(tabs)).replace("/*CFG*/", safe.toJson(cfg));
	}

	static byte[] png(BufferedImage img) throws IOException
	{
		// Copying gives a plain image even when RuneLite hands out its own subclass
		BufferedImage plain = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = plain.createGraphics();
		g.drawImage(img, 0, 0, null);
		g.dispose();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		if (!ImageIO.write(plain, "png", out))
		{
			throw new IOException("the PNG image could not be created");
		}
		return out.toByteArray();
	}

	/** Picture of the whole selection, one section for each tab. */
	static byte[] picture(List<BankItem> items, ExportSettings s, Map<Integer, BufferedImage> icons) throws IOException
	{
		GridPainter p = new GridPainter(i -> icons.get(i.id));
		p.theme = s.theme;
		p.setSections(GridPainter.sections(items, s.sort, -1));
		int pad = 10;
		int width = 8 * 58;
		Dimension d = p.layout(width);
		BufferedImage img = new BufferedImage(width + 2 * pad, d.height + 2 * pad + 24, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(s.theme.slot);
		g.fillRect(0, 0, img.getWidth(), img.getHeight());
		g.translate(pad, pad);
		p.paint(g, null, null);
		g.setFont(p.font());
		g.setColor(s.theme.head);
		g.drawString("Total: " + Fmt.num(BankState.value(items)) + " gp", 0, d.height + 18);
		g.dispose();
		return png(img);
	}

	static Set<BankItem> needIcons(List<BankItem> items, ExportSettings s)
	{
		if (s.format == ExportSettings.Format.PNG || s.format == ExportSettings.Format.HTML && s.embedIcons)
		{
			Set<BankItem> out = new LinkedHashSet<>();
			for (BankItem i : items)
			{
				if (i.type != BankItem.FILLER)
				{
					out.add(i);
				}
			}
			return out;
		}
		return Collections.emptySet();
	}
}
