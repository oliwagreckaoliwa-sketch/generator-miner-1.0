package autominer.nav;

/** Cel: stanąć w poziomym promieniu {@code horiz} i pionowej odległości {@code vert} od bloku. */
public final class GoalNear implements Goal {
    private final int tx, ty, tz, horiz, vert;

    public GoalNear(int tx, int ty, int tz, int horiz, int vert) {
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.horiz = horiz;
        this.vert = vert;
    }

    @Override
    public boolean isGoal(NavWorld w, int x, int y, int z) {
        int dx = x - tx, dz = z - tz;
        return dx * dx + dz * dz <= horiz * horiz && Math.abs(y - ty) <= vert;
    }

    @Override
    public double heuristic(int x, int y, int z) {
        double d = Math.sqrt((double) (x - tx) * (x - tx) + (double) (z - tz) * (z - tz));
        return Math.max(0.0, d - horiz) + Math.max(0, Math.abs(y - ty) - vert) * 0.8;
    }
}
