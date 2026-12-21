package autominer.nav;

/** Pozycja stóp gracza (komórka bloku) i sposób dotarcia do niej. */
public record PathNode(int x, int y, int z, Move move) {}
