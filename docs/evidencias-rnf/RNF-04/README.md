# RNF-04 — Diseño de interfaz adaptativo

Esta carpeta reúne ocho capturas del sistema en Chrome DevTools, distribuidas en dos vistas representativas y cuatro anchos de pantalla.

## Capturas por vista y dimensión

| Vista | Ancho × alto configurado en DevTools | Archivo |
|---|---:|---|
| Stock operativo | 768 × 642 px | [`stock-768x642.png`](C1-adaptacion/stock-768x642.png) |
| Stock operativo | 1024 × 706 px | [`stock-1024x706.png`](C1-adaptacion/stock-1024x706.png) |
| Stock operativo | 1366 × 945 px | [`stock-1366x945.png`](C1-adaptacion/stock-1366x945.png) |
| Stock operativo | 1920 × 1311 px | [`stock-1920x1311.png`](C1-adaptacion/stock-1920x1311.png) |
| Directorio de funcionarios | 768 × 642 px | [`directorio-768x642.png`](C2-desplazamiento-tablas/directorio-768x642.png) |
| Directorio de funcionarios | 1024 × 706 px | [`directorio-1024x706.png`](C2-desplazamiento-tablas/directorio-1024x706.png) |
| Directorio de funcionarios | 1366 × 945 px | [`directorio-1366x945.png`](C2-desplazamiento-tablas/directorio-1366x945.png) |
| Directorio de funcionarios | 1920 × 1311 px | [`directorio-1920x1311.png`](C2-desplazamiento-tablas/directorio-1920x1311.png) |

## Interpretación y comportamiento de desplazamiento

Las capturas documentan la disposición de la navegación, filtros, acciones y tablas al cambiar el ancho de la ventana. A 1920 px, ambas vistas caben sin requerir desplazamiento horizontal de la tabla. En anchos menores, cuando una fila de navegación o una tabla excede su contenedor, se puede recorrer horizontalmente dentro de esa sección. La página completa conserva el ancho de la ventana.

Las capturas muestran la posición inicial de cada sección. La barra horizontal permite consultar los elementos que quedan fuera de esa primera vista, por lo que el recorte en el borde de una captura no representa pérdida de contenido.

Las imágenes del Directorio usan datos anonimizados. En las capturas de Stock operativo se muestran identificadores de activos de prueba.

## Alcance de esta evidencia

Las ocho capturas cubren las dimensiones seleccionadas y dos vistas representativas. El desplazamiento horizontal de navegación y tablas es una interacción, por lo que una captura estática conserva solo la posición inicial y no muestra todos los elementos simultáneamente. Las barras internas permiten consultar el contenido restante sin ampliar horizontalmente la página.

Las capturas son evidencia visual de las vistas seleccionadas y de las dimensiones indicadas por DevTools, no una prueba automatizada de todas las pantallas. La compilación del frontend verifica la integración de estilos, pero no demuestra por sí sola el cumplimiento del RNF-04.
