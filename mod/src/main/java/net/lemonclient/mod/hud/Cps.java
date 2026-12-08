package net.lemonclient.mod.hud;

import java.util.ArrayDeque;

/** Click timestamps from the mouse mixin; counts the last second. */
public final class Cps {
	private static final ArrayDeque<Long> L = new ArrayDeque<>(), R = new ArrayDeque<>();

	public static synchronized void click(int button) {
		long now = System.currentTimeMillis();
		if (button == 0) L.addLast(now); else if (button == 1) R.addLast(now);
	}
	private static int count(ArrayDeque<Long> q) {
		long cut = System.currentTimeMillis() - 1000;
		while (!q.isEmpty() && q.peekFirst() < cut) q.pollFirst();
		return q.size();
	}
	public static synchronized int left() { return count(L); }
	public static synchronized int right() { return count(R); }
}
