package autominer.nav;

import java.util.HashMap;

/**
 * Widok świata dla pathfindera: klasyfikacja bloków (z pamięcią podręczną na czas jednego wyszukiwania)
 * oraz reguły "czy tu można stanąć". Czysta Java - świat dostarcza {@link Source}.
 */
public final class NavWorld {
    public static final int UNLOADED = 1;   // brak chunka / poza światem
    public static final int LAVA = 2;
    public static final int DANGER = 4;     // ogień, kaktus, magma, pajęczyna...
    public static final int NOCOLL = 8;     // brak kolizji (powietrze, trawa, otwarte drzwi)
    public static final int FLOOR = 16;     // pełna powierzchnia do stania (góra 0.8 - 1.0)
    public static final int LOW = 32;       // niska kolizja (płyta, dywan) - można po niej przejść
    public static final int WATER = 64;
    public static final int CLIMB = 128;    // drabina, winorośl
    public static final int SLOW = 256;     // soul sand, miód
    public static final int BAD = UNLOADED | LAVA | DANGER;

    public interface Source {
        int classify(int x, int y, int z);
    }

    private final Source src;
    private final HashMap<Long, Integer> cache = new HashMap<>(2048);

    public NavWorld(Source src) {
        this.src = src;
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFFL);
    }

    public int at(int x, int y, int z) {
        long k = key(x, y, z);
        Integer v = cache.get(k);
        if (v == null) {
            v = src.classify(x, y, z);
            cache.put(k, v);
        }
        return v;
    }

    /** Komórka, przez którą ciało może przelecieć/przejść (bez kolizji, bez zagrożeń). */
    public boolean free(int x, int y, int z) {
        int f = at(x, y, z);
        return (f & NOCOLL) != 0 && (f & BAD) == 0;
    }

    /** Czy stopy gracza mogą być w komórce (x,y,z) i gracz się tam utrzyma / pływa / wisi na drabinie. */
    public boolean standable(int x, int y, int z) {
        int f = at(x, y, z);
        int h = at(x, y + 1, z);
        if (((f | h) & BAD) != 0) return false;
        if ((f & (NOCOLL | CLIMB | LOW)) == 0) return false;
        if ((h & (NOCOLL | CLIMB)) == 0) return false;
        if ((f & LOW) != 0 && (f & (NOCOLL | CLIMB)) == 0) {
            int t = at(x, y + 2, z);       // stojąc na płycie głowa wystaje wyżej
            if ((t & NOCOLL) == 0 || (t & BAD) != 0) return false;
        }
        if (((f | h) & CLIMB) != 0) return true;
        if ((f & WATER) != 0) return true;
        int g = at(x, y - 1, z);
        return (g & FLOOR) != 0 && (g & BAD) == 0;
    }

    /** Dodatkowy koszt przebywania w komórce (woda, wolne bloki, sąsiedztwo lawy). */
    public double penalty(int x, int y, int z) {
        double c = 0;
        int f = at(x, y, z);
        if ((f & WATER) != 0) c += 2.0;
        if ((at(x, y - 1, z) & SLOW) != 0) c += 1.5;
        if ((at(x + 1, y, z) & LAVA) != 0 || (at(x - 1, y, z) & LAVA) != 0
                || (at(x, y, z + 1) & LAVA) != 0 || (at(x, y, z - 1) & LAVA) != 0
                || (at(x + 1, y - 1, z) & LAVA) != 0 || (at(x - 1, y - 1, z) & LAVA) != 0
                || (at(x, y - 1, z + 1) & LAVA) != 0 || (at(x, y - 1, z - 1) & LAVA) != 0) {
            c += 6.0;
        }
        return c;
    }
}
