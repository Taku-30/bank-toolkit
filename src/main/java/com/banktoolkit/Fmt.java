package com.banktoolkit;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class Fmt
{
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

	private Fmt()
	{
	}

	/** 1234567 becomes "1,234,567". */
	static String num(long n)
	{
		return String.format(Locale.US, "%,d", n);
	}

	/** 1234567 becomes "1.2M". */
	static String shortNum(long n)
	{
		long a = Math.abs(n);
		if (a < 10_000)
		{
			return num(n);
		}
		double div = a >= 1_000_000_000L ? 1e9 : a >= 1_000_000L ? 1e6 : 1e3;
		String unit = div == 1e9 ? "B" : div == 1e6 ? "M" : "K";
		double v = Math.floor(a / div * 10) / 10;
		String s = v >= 100 || v == Math.floor(v)
			? String.valueOf((long) v)
			: String.format(Locale.US, "%.1f", v);
		return (n < 0 ? "-" : "") + s + unit;
	}

	static String signed(long n)
	{
		return (n > 0 ? "+" : "") + num(n);
	}

	static String signedShort(long n)
	{
		return (n > 0 ? "+" : "") + shortNum(n);
	}

	/** Stack size the way the game writes it. */
	static String gameQty(int q)
	{
		return q >= 10_000_000 ? q / 1_000_000 + "M" : q >= 100_000 ? q / 1_000 + "K" : String.valueOf(q);
	}

	static String date(long time)
	{
		return at(time).format(DAY);
	}

	static String dateTime(long time)
	{
		ZonedDateTime t = at(time);
		return t.toLocalDate().equals(LocalDate.now()) ? "today " + t.format(TIME) : t.format(DAY) + " " + t.format(TIME);
	}

	static String iso(long time)
	{
		return Instant.ofEpochMilli(time).toString();
	}

	private static ZonedDateTime at(long time)
	{
		return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault());
	}

	/** Date and time in full, such as "29 Dec 2026 15:45". */
	static String stamp(long time)
	{
		return date(time) + " " + at(time).format(TIME);
	}

	/** "1 item", "2 items". */
	static String count(long n, String noun)
	{
		return num(n) + " " + noun + (Math.abs(n) == 1 ? "" : "s");
	}
}
