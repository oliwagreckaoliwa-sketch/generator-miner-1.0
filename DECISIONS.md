# DECISIONS

- 2026-12-21: Osobny mod bez zależności od Auto Minera (domyślny wybór, użytkownik nie wskazał innego).
- Wspólne z AutoMiner Ultimate: decyzje o pathfindingu, ręcznym zaznaczaniu generatorów i klikaniu slotu naprawy.
- 2026-12-22: Zaznaczanie MIEJSC (stref) zamiast pojedynczych bloków; pojedyncze bloki zostają jako zakładka Blocks. Strefa = prostopadłościan (limit 60000 bloków) + filtr typów; pusty filtr = każdy blok.
- 2026-12-22: AUTO ZONE = obwiednia wszystkich bloków tego samego typu w promieniu wokół bloku pod celownikiem.
- 2026-12-22: Skan stref co 10 ticków, tylko strefy w promieniu 128 bloków, limit 3000 bloków na strefę.
- 2026-12-22: Ultimate Miner i Generator Miner to dwa osobne mody; design UI ten sam (Ui/Draw skopiowane), ale osobna przestrzeń nazw `genminer`, by uniknąć kolizji klas.
- 2026-12-22: UI po angielsku (jak w Ultimate Miner), komunikaty czatu po polsku.
- 2026-12-22: Przyciski menu wymagające bloku pod celownikiem (ADD BLOCK, SET ANVIL) korzystają z ostatniego celu celownika i zamykają menu.
- 2026-12-22: CLEAR ALL wymaga drugiego kliknięcia w ciągu 4 s (potwierdzenie).
- 2026-12-22: Domyślne skróty: G menu, H start/stop; reszta bez przypisania.
