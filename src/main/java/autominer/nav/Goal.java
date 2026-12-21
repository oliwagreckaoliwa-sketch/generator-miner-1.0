package autominer.nav;

/** Cel wyszukiwania trasy. */
public interface Goal {
    /** Czy stanie na (x,y,z) kończy trasę. */
    boolean isGoal(NavWorld w, int x, int y, int z);

    /** Oszacowanie kosztu dojścia (nie powinno być większe niż prawdziwy koszt). */
    double heuristic(int x, int y, int z);
}
