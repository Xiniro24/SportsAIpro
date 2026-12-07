# SPORTSAIPRO 5.1.0 — integración de datos públicos

## Fuente sin clave
Se incorpora un cliente Android para CSV públicos de open-matchday. No solicita API key ni registro. Los ficheros de resultados y fixtures son de la temporada 2026/27 (2627).

## Datos y límites
- 75 competiciones publicadas por el proyecto de datos.
- Resultados, calendario y, cuando existen, descanso, córners y tarjetas.
- Las celdas vacías se conservan como valores desconocidos; nunca se convierten en cero.
- Los enfrentamientos directos se filtran por pareja exacta y se ordenan del más reciente al más antiguo, conservando quién jugó en casa.
- El máximo de 10 H2H es un límite de presentación, no una garantía de cobertura: esta fuente es principalmente de temporada actual y puede devolver menos de 10 o ninguno.
- No se puede calcular una clasificación oficial con estos CSV: el conjunto descrito no incluye una tabla de posiciones.
- No se deben presentar porcentajes si faltan los datos necesarios. Córners, tarjetas y descanso requieren muestras no nulas.

## Estado de integración
PublicFootballData.kt añade modelos, descarga HTTP sin credenciales, lector CSV compatible con campos entrecomillados y cálculo inicial de métricas por mercado. Todavía debe conectarse a la pantalla principal y compilarse antes de publicar un APK. La pantalla principal heredada sigue teniendo el flujo antiguo con clave SportAPI; por tanto, 5.1.0 aún no está lista para instalar.

## Atribución y licencia
Revisar el archivo DISCLAIMER del conjunto open-matchday antes de cualquier distribución comercial. La documentación lo describe como datos gratuitos para uso informativo/no comercial.
