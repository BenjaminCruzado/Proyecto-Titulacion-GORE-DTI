# C1 — Consulta de activos

Se ejecutaron 30 solicitudes HTTP medidas a `GET /api/activos/stock?page=0&size=20`, después de cinco solicitudes de calentamiento. La mediana fue 26,497 ms, el p95 fue 36,450 ms y el máximo fue 37,728 ms. En este ensayo controlado, todas las muestras quedaron bajo el límite de 2.000 ms.

La serie completa está en `../resultados/mediciones-rnf03.csv`; el reporte JUnit que contiene la prueba y el resultado está en `../resultados/reporte-junit.txt` y `../resultados/reporte-junit.xml`. La metodología y las limitaciones se explican en `../README.md`.
