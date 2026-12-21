package autominer.nav;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Wyszukiwanie trasy A* po komórkach "stóp gracza".
 *
 * Ruchy: krok w 4 kierunkach, przekątne (bez ścinania rogów), wejście o 1 w górę (skok),
 * zejście/zeskok do 3 bloków, drabiny/winorośl, pływanie. Omija lawę, ogień, kaktusy, magmę itp.
 * Gdy celu nie da się osiągnąć w budżecie, zwraca trasę częściową do najbliższego znalezionego punktu.
 * Gotowa trasa jest wygładzana (ścinanie zbędnych zakrętów na prostych odcinkach).
 */
public final class AStar {
    public static final int MAX_NODES = 30000;
    public static final long TIME_BUDGET_NS = 45_000_000L;
    public static final int MAX_FALL = 3;
    private static final int H_LIMIT = 64;
    private static final int V_LIMIT = 40;
    private static final double WEIGHT = 1.25;
    private static final int[][] CARD = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAG = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** @param nodes trasa bez punktu startowego; @param complete czy dochodzi do celu */
    public record Result(List<PathNode> nodes, boolean complete) {}

    private static final class Node {
        final int x, y, z;
        double g = Double.MAX_VALUE, f, h;
        Node parent;
        Move move = Move.WALK;
        boolean closed;

        Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private record Entry(Node n, double f, double h) {}

    private final NavWorld w;
    private final Goal goal;
    private final int sx, sy, sz;
    private final HashMap<Long, Node> nodes = new HashMap<>(4096);
    private final PriorityQueue<Entry> open = new PriorityQueue<>((a, b) -> {
        int c = Double.compare(a.f(), b.f());
        return c != 0 ? c : Double.compare(a.h(), b.h());
    });

    private AStar(NavWorld w, Goal goal, int sx, int sy, int sz) {
        this.w = w;
        this.goal = goal;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
    }

    public static Result search(NavWorld w, int sx, int sy, int sz, Goal goal) {
        return new AStar(w, goal, sx, sy, sz).run();
    }

    private Result run() {
        Node s = new Node(sx, sy, sz);
        s.g = 0;
        s.h = goal.heuristic(sx, sy, sz);
        s.f = WEIGHT * s.h;
        nodes.put(NavWorld.key(sx, sy, sz), s);
        open.add(new Entry(s, s.f, s.h));

        Node best = s;
        Node goalNode = null;
        int expanded = 0;
        long deadline = System.nanoTime() + TIME_BUDGET_NS;

        while (!open.isEmpty()) {
            Entry e = open.poll();
            Node cur = e.n();
            if (cur.closed || e.f() > cur.f + 1e-9) continue;
            cur.closed = true;
            if (goal.isGoal(w, cur.x, cur.y, cur.z)) {
                goalNode = cur;
                break;
            }
            if (cur.h < best.h - 1e-9) best = cur;
            if (++expanded >= MAX_NODES) break;
            if ((expanded & 63) == 0 && System.nanoTime() > deadline) break;
            expand(cur);
        }

        boolean complete = goalNode != null;
        Node end = complete ? goalNode : best;
        if (end == s) return new Result(List.of(), complete);
        if (!complete && s.h - end.h < 1.0) return new Result(List.of(), false);

        ArrayList<PathNode> raw = new ArrayList<>();
        for (Node n = end; n != null && n != s; n = n.parent) {
            raw.add(new PathNode(n.x, n.y, n.z, n.move));
        }
        Collections.reverse(raw);
        return new Result(smooth(raw), complete);
    }

    // ------------------------------------------------------------------ ruchy

    private void expand(Node cur) {
        int x = cur.x, y = cur.y, z = cur.z;
        int here = w.at(x, y, z);
        int head = w.at(x, y + 1, z);
        boolean climbing = ((here | head) & NavWorld.CLIMB) != 0;
        boolean inWater = (here & NavWorld.WATER) != 0;
        boolean headroom = w.free(x, y + 2, z);

        for (int[] d : CARD) {
            int nx = x + d[0], nz = z + d[1];
            if (w.standable(nx, y, nz)) {
                relax(cur, nx, y, nz, 1.0 + w.penalty(nx, y, nz), flat(nx, y, nz));
                continue;
            }
            // wejście o 1 w górę
            if (headroom && w.standable(nx, y + 1, nz)) {
                relax(cur, nx, y + 1, nz, 2.0 + w.penalty(nx, y + 1, nz), Move.JUMP);
            }
            // zejście / zeskok
            if (w.free(nx, y, nz) && w.free(nx, y + 1, nz)) {
                for (int dd = 1; dd <= MAX_FALL; dd++) {
                    int ny = y - dd;
                    if (w.standable(nx, ny, nz)) {
                        relax(cur, nx, ny, nz, 1.0 + 0.55 * dd + w.penalty(nx, ny, nz),
                                dd == 1 ? flat(nx, ny, nz) : Move.FALL);
                        break;
                    }
                    if (!w.free(nx, ny, nz)) break;
                }
            }
        }

        for (int[] d : DIAG) {
            int nx = x + d[0], nz = z + d[1];
            if (!w.standable(nx, y, nz)) continue;
            if (!(w.free(x + d[0], y, z) && w.free(x + d[0], y + 1, z)
                    && w.free(x, y, z + d[1]) && w.free(x, y + 1, z + d[1]))) continue;
            relax(cur, nx, y, nz, 1.4142 + w.penalty(nx, y, nz), flat(nx, y, nz));
        }

        if (climbing || inWater) {
            Move m = climbing ? Move.CLIMB : Move.SWIM;
            if (w.standable(x, y + 1, z)) relax(cur, x, y + 1, z, climbing ? 1.5 : 2.2, m);
            if (w.standable(x, y - 1, z)) relax(cur, x, y - 1, z, climbing ? 1.1 : 1.6, m);
        }
    }

    private Move flat(int x, int y, int z) {
        return (w.at(x, y, z) & NavWorld.WATER) != 0 ? Move.SWIM : Move.WALK;
    }

    private void relax(Node from, int x, int y, int z, double cost, Move mv) {
        if (Math.abs(x - sx) > H_LIMIT || Math.abs(z - sz) > H_LIMIT || Math.abs(y - sy) > V_LIMIT) return;
        long k = NavWorld.key(x, y, z);
        Node n = nodes.get(k);
        if (n == null) {
            n = new Node(x, y, z);
            n.h = goal.heuristic(x, y, z);
            nodes.put(k, n);
        } else if (n.closed) {
            return;
        }
        double g = from.g + cost;
        if (g >= n.g) return;
        n.g = g;
        n.f = g + WEIGHT * n.h;
        n.parent = from;
        n.move = mv;
        open.add(new Entry(n, n.f, n.h));
    }

    // ------------------------------------------------------------------ wygładzanie

    private List<PathNode> smooth(List<PathNode> raw) {
        int n = raw.size();
        if (n < 2) return raw;
        int[] px = new int[n + 1], py = new int[n + 1], pz = new int[n + 1];
        Move[] mv = new Move[n + 1];
        px[0] = sx;
        py[0] = sy;
        pz[0] = sz;
        mv[0] = Move.WALK;
        for (int i = 0; i < n; i++) {
            PathNode p = raw.get(i);
            px[i + 1] = p.x();
            py[i + 1] = p.y();
            pz[i + 1] = p.z();
            mv[i + 1] = p.move();
        }

        ArrayList<PathNode> out = new ArrayList<>();
        int i = 0;
        while (i < n) {
            int best = i + 1;
            for (int j = i + 2; j <= Math.min(n, i + 30); j++) {
                if (mv[j - 1] != Move.WALK || mv[j] != Move.WALK || py[j - 1] != py[i] || py[j] != py[i]) break;
                if (lineClear(px[i], pz[i], px[j], pz[j], py[i])) best = j;
            }
            out.add(raw.get(best - 1));
            i = best;
        }
        return out;
    }

    /** Czy gracz (szerokość 0.6) przejdzie po prostej między środkami komórek na stałej wysokości. */
    private boolean lineClear(int ax, int az, int bx, int bz, int y) {
        double x0 = ax + 0.5, z0 = az + 0.5, x1 = bx + 0.5, z1 = bz + 0.5;
        double dist = Math.hypot(x1 - x0, z1 - z0);
        int steps = Math.max(1, (int) Math.ceil(dist / 0.2));
        for (int s = 1; s <= steps; s++) {
            double t = (double) s / steps;
            double px = x0 + (x1 - x0) * t, pz = z0 + (z1 - z0) * t;
            for (int ox = -1; ox <= 1; ox += 2) {
                for (int oz = -1; oz <= 1; oz += 2) {
                    int cx = (int) Math.floor(px + ox * 0.31), cz = (int) Math.floor(pz + oz * 0.31);
                    if (!w.standable(cx, y, cz)) return false;
                    if ((w.at(cx, y, cz) & NavWorld.WATER) != 0) return false;
                }
            }
        }
        return true;
    }
}
