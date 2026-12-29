package com.banktoolkit;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.SwingUtilities;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;

/** Item icons for the UI. Used on the Swing thread only. */
final class Icons
{
	private final ItemManager itemManager;
	private final Map<Long, BufferedImage> cache = new HashMap<>();
	private final CopyOnWriteArrayList<Runnable> repaints = new CopyOnWriteArrayList<>();
	private boolean queued;

	Icons(ItemManager itemManager)
	{
		this.itemManager = itemManager;
	}

	void onLoaded(Runnable repaint)
	{
		repaints.add(repaint);
	}

	BufferedImage get(BankItem i)
	{
		// The amount picks the picture for coins, arrows and other growing piles
		int qty = Math.max(1, Math.min(i.qty, 10_000));
		return cache.computeIfAbsent(((long) i.id << 32) | qty, k ->
		{
			AsyncBufferedImage img = itemManager.getImage(i.id, qty, false);
			img.onLoaded(() -> SwingUtilities.invokeLater(this::queueRepaint));
			return img;
		});
	}

	private void queueRepaint()
	{
		if (!queued)
		{
			queued = true;
			SwingUtilities.invokeLater(() ->
			{
				queued = false;
				repaints.forEach(Runnable::run);
			});
		}
	}
}
