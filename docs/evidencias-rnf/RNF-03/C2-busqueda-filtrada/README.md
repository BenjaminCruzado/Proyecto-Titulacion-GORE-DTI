# C2 — Búsqueda y filtrado de activos

Se ejecutaron 30 solicitudes HTTP medidas a `GET /api/activos/stock?q=EquipoPerf&page=0&size=20`, después de cinco solicitudes de calentamiento. La mediana fue 21,007 ms, el p95 fue 24,715 ms y el máximo fue 26,111 ms. En este ensayo controlado, todas las muestras quedaron bajo el límite de 2.000 ms.

La búsqueda devuelve resultados paginados del conjunto sintético de 120 activos. La serie completa está en `../resultados/mediciones-rnf03.csv`; el reporte JUnit que contiene la prueba y el resultado está en `../resultados/reporte-junit.txt` y `../resultados/reporte-junit.xml`. La metodología y las limitaciones se explican en `../README.md`.
