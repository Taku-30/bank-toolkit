package com.banktoolkit;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Price history from the OSRS Wiki's real-time prices. Used on the Swing thread, fetches in the background. */
final class PriceHistory
{
	private static final String URL = "https://prices.runescape.wiki/api/v2/osrs/timeseries?lookback=%s&id=%d";
	private static final long KEEP = 5 * 60 * 1000L;

	/** One time step. A side is null when nothing was traded on it. */
	static final class Point
	{
		long timestamp;
		Double avgHighPrice;
		Double avgLowPrice;
	}

	private static final class Reply
	{
		List<Point> data;
	}

	private static final class Saved
	{
		final long time = System.currentTimeMillis();
		final List<Point> points;

		Saved(List<Point> points)
		{
			this.points = points;
		}
	}

	private final OkHttpClient http;
	private final Gson gson;
	private final Map<String, Saved> cache = new HashMap<>();

	PriceHistory(OkHttpClient http, Gson gson)
	{
		this.http = http;
		this.gson = gson;
	}

	/** Hands over the points, or null when they could not be fetched. */
	void get(int itemId, String lookback, Consumer<List<Point>> done)
	{
		String key = itemId + " " + lookback;
		cache.values().removeIf(s -> System.currentTimeMillis() - s.time > KEEP);
		Saved saved = cache.get(key);
		if (saved != null)
		{
			done.accept(saved.points);
			return;
		}
		Request request = new Request.Builder()
			.url(String.format(Locale.ROOT, URL, lookback, itemId))
			.header("User-Agent", "Bank Toolkit RuneLite plugin - item price chart")
			.build();
		http.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				finish(null);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				List<Point> points = null;
				try (Response r = response)
				{
					if (r.isSuccessful() && r.body() != null)
					{
						Reply reply = gson.fromJson(r.body().charStream(), Reply.class);
						points = new ArrayList<>();
						if (reply != null && reply.data != null)
						{
							for (Point p : reply.data)
							{
								if (p != null && (p.avgHighPrice != null || p.avgLowPrice != null))
								{
									points.add(p);
								}
							}
						}
					}
				}
				catch (JsonParseException ex)
				{
					points = null;
				}
				finish(points);
			}

			private void finish(List<Point> points)
			{
				SwingUtilities.invokeLater(() ->
				{
					if (points != null)
					{
						cache.put(key, new Saved(points));
					}
					done.accept(points);
				});
			}
		});
	}
}
