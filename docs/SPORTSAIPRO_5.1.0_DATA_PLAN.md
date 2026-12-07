# SPORTSAIPRO 5.1.0 — Datos automáticos y análisis por mercados

## Requisitos confirmados
- No pedir al usuario claves API, registros, tokens ni configuración de proveedores.
- No incluir modo DEMO.
- La app obtiene los datos automáticamente desde fuentes públicas.
- Cada partido tiene su propio análisis; nunca reutilizar porcentajes genéricos.
- Mostrar los últimos 10 enfrentamientos directos disponibles, en orden cronológico inverso, con fecha, estadio cuando exista, local, visitante y marcador.
- Mantener la orientación del partido seleccionado: equipo local seleccionado y equipo visitante seleccionado.
- Cada mercado se presenta en una tarjeta independiente; no concatenar todos los mercados en un único texto.
- Los porcentajes se calculan solo con observaciones reales disponibles. Mostrar numerador/denominador y muestra usada.
- Un dato ausente se representa como «Datos insuficientes» o «No disponible», nunca como cero ni como una estimación inventada.

## Tarjetas de mercado
1. Resultado final: 1 / X / 2.
2. Doble oportunidad: 1X / X2 / 12.
3. Goles totales: líneas over/under 0.5, 1.5, 2.5 y 3.5.
4. Ambos equipos marcan: Sí / No.
5. Goles por equipo: líneas over/under por separado para local y visitante.
6. Descanso: 1 / X / 2 y goles al descanso, solo cuando exista HT.
7. Córners totales: líneas over/under configuradas; también local y visitante por separado.
8. Tarjetas: amarillas, rojas y total, por equipo y total del partido, solo cuando existan datos.
9. Marcadores exactos: frecuencias observadas, no probabilidades predictivas.
10. Clasificación: posición actual de ambos equipos, separada del historial H2H.

Cada tarjeta debe mostrar:
- porcentaje y conteo (por ejemplo, 6/10 = 60 %);
- partidos válidos usados para ese mercado;
- desglose local/visitante cuando el dato permita hacerlo;
- etiqueta de fuente y última actualización;
- «Datos insuficientes» cuando no se alcance una muestra fiable.

## Fuentes públicas investigadas (sin clave)
### open-matchday
Repositorio: https://github.com/oladeeayo/open-matchday
- Publica CSV diarios de fixtures y resultados para 75 competiciones.
- Incluye campos de goles, descanso, tiros, faltas, tarjetas y córners cuando los proveedores los facilitan.
- No necesita API key ni registro.
- No es en directo: actualización diaria.
- La cobertura de estadísticas detalladas es desigual; el propio proyecto estima aproximadamente un 19 % de filas con tiros/faltas/tarjetas y un 19 % con córners.
- La compilación es para uso informativo y no comercial y requiere atribución.
- El dataset publicado corresponde a 2026/27; por sí solo no garantiza diez enfrentamientos históricos de temporadas anteriores.

### Football Charts
Documentación: https://www.football-charts.com/developers
- La comprobación pública del 2 de diciembre de 2026 encontró endpoints JSON sin clave, con límite de 25 solicitudes diarias por IP.
- El acceso gratuito sin clave cubre la temporada actual y la anterior; incluye resultados, marcadores al descanso, fixtures y tablas en las ligas cubiertas.
- El nivel gratuito no proporciona las estadísticas históricas detalladas de córners/tarjetas; esas estadísticas figuran en planes de pago.
- Debe respetarse el límite de peticiones y mostrar la fuente.

## Decisión técnica
Combinar fuentes públicas sin credenciales del usuario:
- Football Charts sin clave para fixtures/resultados/tablas e historial disponible en la ventana gratuita.
- open-matchday para enriquecer estadísticas de córners, tarjetas, tiros y faltas cuando haya datos.
- Unificar los nombres de equipos con reglas conservadoras; si no se puede identificar el mismo club sin ambigüedad, no mezclar registros.
- Cachear las respuestas para no superar los límites públicos.
- No afirmar que hay diez enfrentamientos si las fuentes solo devuelven menos; mostrar el número real y el intervalo de fechas.
- No prometer resultados en directo ni diez temporadas de H2H con fuentes gratuitas que no los cubren.

## Estado de implementación
Esta rama fija la especificación de producto y la evaluación de fuentes. La versión 5.0.5 existente todavía contiene la pantalla SportAPI y requiere una clave; no debe presentarse como compatible con los requisitos anteriores hasta que se sustituya esa integración y se compile/probe la nueva versión.
