# Test jądra pathfindingu (bez Minecrafta)

Czysta Java, JDK 21:

```
mkdir out
javac -d out src/main/java/autominer/nav/{Move,PathNode,Goal,GoalNear,NavWorld,AStar}.java tools/navtest/NavTest.java
java -cp out NavTest
```
Scenariusze: równina, ściana z dziurą, schody, zeskok, lawa, drabina, labirynt 31x31, cel zamknięty, jezioro, kaktusy, cel poza zasięgiem.
