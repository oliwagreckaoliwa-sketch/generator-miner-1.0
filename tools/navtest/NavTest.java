import autominer.nav.*;
import java.util.*;
import java.util.function.*;

public class NavTest {
    static final int NOCOLL = NavWorld.NOCOLL, FLOOR = NavWorld.FLOOR;
    // znaki: '#' kamień, '.' powietrze, 'L' lawa, 'w' woda, 'H' drabina, 's' płyta(low), 'k' kaktus
    static int flags(char c) {
        switch (c) {
            case '#': return FLOOR;
            case '.': return NOCOLL;
            case 'L': return NavWorld.LAVA | NOCOLL;
            case 'w': return NOCOLL | NavWorld.WATER;
            case 'H': return NavWorld.CLIMB;
            case 's': return NavWorld.LOW;
            case 'k': return NavWorld.DANGER;
            default: return NavWorld.UNLOADED;
        }
    }
    static int fails = 0;
    static void check(boolean ok, String msg) { if (!ok) { fails++; System.out.println("  FAIL: " + msg); } }

    interface W { char get(int x, int y, int z); }

    static void run(String name, W world, int[] start, Goal goal, boolean expectComplete, int minNodes) {
        NavWorld nw = new NavWorld((x, y, z) -> flags(world.get(x, y, z)));
        long t0 = System.nanoTime();
        AStar.Result r = AStar.search(nw, start[0], start[1], start[2], goal);
        double ms = (System.nanoTime() - t0) / 1e6;
        System.out.printf("%s: nodes=%d complete=%b %.1fms%n", name, r.nodes().size(), r.complete(), ms);
        check(r.complete() == expectComplete, "complete=" + r.complete() + " expected " + expectComplete);
        if (r.nodes().isEmpty()) { check(minNodes == 0, "empty path"); return; }
        NavWorld v = new NavWorld((x, y, z) -> flags(world.get(x, y, z)));
        int px = start[0], py = start[1], pz = start[2];
        for (PathNode n : r.nodes()) {
            check(v.standable(n.x(), n.y(), n.z()), "node not standable " + n);
            int dx = Math.abs(n.x() - px), dz = Math.abs(n.z() - pz), dy = n.y() - py;
            check(dy <= 1 && dy >= -3, "bad dy " + dy + " at " + n);
            if (n.move() == Move.WALK && dy == 0) {
                // segment sampling (ogarnia wygładzone odcinki): wszystkie próbki muszą być standable
                double dist = Math.hypot(dx, dz); int steps = Math.max(1, (int) Math.ceil(dist / 0.2));
                for (int s = 1; s <= steps; s++) {
                    double t = (double) s / steps;
                    double sx = px + 0.5 + (n.x() - px) * t, sz = pz + 0.5 + (n.z() - pz) * t;
                    check(v.standable((int) Math.floor(sx), py, (int) Math.floor(sz)), "line not clear to " + n);
                }
            } else if (n.move() == Move.JUMP || n.move() == Move.FALL || dy != 0) {
                check(Math.max(dx, dz) <= 1 || n.move() == Move.WALK, "non-adjacent special move " + n + " from " + px + "," + py + "," + pz);
            }
            px = n.x(); py = n.y(); pz = n.z();
        }
        if (expectComplete) check(goal.isGoal(v, px, py, pz), "path does not end in goal, ends at " + px + "," + py + "," + pz);
    }

    public static void main(String[] a) {
        // 1) płaska równina, ground y=0 => stopy y=1
        W flat = (x, y, z) -> y <= 0 ? '#' : '.';
        run("flat 40 blocks", flat, new int[]{0, 1, 0}, new GoalNear(40, 1, 25, 0, 0), true, 1);

        // 2) ściana z jedną dziurą
        W wall = (x, y, z) -> {
            if (y <= 0) return '#';
            if (x == 10 && y <= 3 && z != 12) return '#';
            return '.';
        };
        run("wall detour", wall, new int[]{0, 1, 0}, new GoalNear(20, 1, 0, 0, 0), true, 1);

        // 3) schody w górę (bloki wysokości rosnącej)
        W stairs = (x, y, z) -> {
            if (y <= 0) return '#';
            if (x >= 5 && y <= (x - 4) / 3 + 0 && x < 40) return '#';
            return '.';
        };
        run("steps up", stairs, new int[]{0, 1, 0}, new GoalNear(30, 9, 0, 0, 0), true, 1);

        // 4) zeskok z 3 bloków, a potem 4 (zbyt wysoko -> musi znaleźć obejście/drabinę lub częściową)
        W drop = (x, y, z) -> {
            if (x < 5) return y <= 3 ? '#' : '.';
            return y <= 0 ? '#' : '.';
        };
        run("drop 3", drop, new int[]{0, 4, 0}, new GoalNear(15, 1, 0, 0, 0), true, 1);

        // 5) lawa blokuje drogę do celu, jest wąski mostek obok lawy (koszt) i dłuższe obejście
        W lava = (x, y, z) -> {
            if (y == 0) return (x >= 8 && x <= 12 && z >= -3 && z <= 3) ? 'L' : '#';
            if (y == 1 && x >= 8 && x <= 12 && z >= -3 && z <= 3) return '.';
            return '.';
        };
        run("lava lake (nie wchodzi w lawe)", lava, new int[]{0, 1, 0}, new GoalNear(20, 1, 0, 0, 0), true, 1);
        {
            NavWorld nw = new NavWorld((x, y, z) -> flags(lava.get(x, y, z)));
            AStar.Result r = AStar.search(nw, 0, 1, 0, new GoalNear(20, 1, 0, 0, 0));
            for (PathNode n : r.nodes()) check(!(n.x() >= 8 && n.x() <= 12 && Math.abs(n.z()) <= 3 && n.y() == 1) || false, "path over lava " + n);
        }

        // 6) drabina na wieżę
        W ladder = (x, y, z) -> {
            if (y <= 0) return '#';
            if (x == 10 && z == 0 && y >= 1 && y <= 8) return 'H';
            if (x == 11 && z == 0 && y <= 8) return '#';      // ściana za drabiną
            if (x >= 11 && x <= 20 && y <= 8 && z >= -3 && z <= 3) return '#'; // wieża platforma y=9
            return '.';
        };
        run("ladder up", ladder, new int[]{0, 1, 0}, new GoalNear(15, 9, 0, 0, 0), true, 1);

        // 7) labirynt 31x31
        final int N = 31;
        boolean[][] wallm = new boolean[N][N];
        Random rnd = new Random(7);
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) wallm[i][j] = (i % 2 == 1 && j % 2 == 1) || i == 0 || j == 0 || i == N - 1 || j == N - 1;
        // iteracyjny DFS
        boolean[][] seen = new boolean[N][N];
        Deque<int[]> st = new ArrayDeque<>(); st.push(new int[]{1, 1}); seen[1][1] = true; boolean[][] open = new boolean[N][N];
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) open[i][j] = false;
        open[1][1] = true;
        while (!st.isEmpty()) {
            int[] c = st.peek(); List<int[]> nb = new ArrayList<>();
            int[][] ds = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}};
            for (int[] d : ds) { int nx = c[0] + d[0], nz = c[1] + d[1]; if (nx > 0 && nz > 0 && nx < N - 1 && nz < N - 1 && !seen[nx][nz]) nb.add(new int[]{nx, nz, d[0] / 2, d[1] / 2}); }
            if (nb.isEmpty()) { st.pop(); continue; }
            int[] pick = nb.get(rnd.nextInt(nb.size())); seen[pick[0]][pick[1]] = true; open[pick[0]][pick[1]] = true; open[c[0] + pick[2]][c[1] + pick[3]] = true; st.push(new int[]{pick[0], pick[1]});
        }
        W maze = (x, y, z) -> {
            if (y <= 0) return '#';
            if (x >= 0 && z >= 0 && x < N && z < N && y <= 3 && !open[x][z]) return '#';
            return '.';
        };
        run("maze 31x31", maze, new int[]{1, 1, 1}, new GoalNear(N - 2, 1, N - 2, 0, 0), true, 1);

        // 8) cel nieosiągalny (zamknięty pokój) -> trasa częściowa lub pusta, bez wywrotki, w czasie
        W sealed = (x, y, z) -> {
            if (y <= 0) return '#';
            if (Math.abs(x - 30) <= 3 && Math.abs(z) <= 3 && y <= 4 && (Math.abs(x - 30) == 3 || Math.abs(z) == 3)) return '#';
            if (Math.abs(x - 30) <= 3 && Math.abs(z) <= 3 && y == 5) return '#';
            return '.';
        };
        run("sealed goal (partial)", sealed, new int[]{0, 1, 0}, new GoalNear(30, 1, 0, 0, 0), false, 0);

        // 9) woda: jezioro 6 szerokości, głęb. 3
        W lake = (x, y, z) -> {
            if (y <= -3) return '#';
            if (x >= 8 && x <= 14 && y <= 0 && y >= -2) return 'w';
            if (y <= 0 && !(x >= 8 && x <= 14)) return '#';
            return '.';
        };
        // brzeg: y<=0 '#' poza jeziorem => stopy y=1; woda zajmuje y -2..0 w jeziorze
        run("lake", lake, new int[]{0, 1, 0}, new GoalNear(22, 1, 0, 0, 0), true, 1);

        // 10) kaktusy na drodze (omijaj)
        W cact = (x, y, z) -> {
            if (y <= 0) return '#';
            if (x == 10 && y == 1 && z >= -5 && z <= 5 && z != 2) return 'k';
            return '.';
        };
        run("cactus row", cact, new int[]{0, 1, 0}, new GoalNear(20, 1, 0, 0, 0), true, 1);

        // 11) wydajność: duża otwarta przestrzeń cel 60 bloków
        run("flat 60 diag", flat, new int[]{0, 1, 0}, new GoalNear(60, 1, 60, 0, 0), true, 1);

        // 12) cel poza zasięgiem H_LIMIT - trasa częściowa
        run("far goal partial", flat, new int[]{0, 1, 0}, new GoalNear(300, 1, 0, 0, 0), false, 1);

        System.out.println(fails == 0 ? "ALL OK" : ("FAILS: " + fails));
        System.exit(fails == 0 ? 0 : 1);
    }
}
