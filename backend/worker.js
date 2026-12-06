export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, X-App-Token"
    };

    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors });
    }
    const json = (body, status = 200) =>
      new Response(JSON.stringify(body), {
        status,
        headers: { ...cors, "Content-Type": "application/json; charset=utf-8" }
      });

    if (request.method !== "POST") return json({ error: "Método no permitido." }, 405);
    if (!env.APP_ACCESS_TOKEN || request.headers.get("X-App-Token") !== env.APP_ACCESS_TOKEN) {
      return json({ error: "No autorizado." }, 401);
    }
    if (!env.OPENAI_API_KEY) return json({ error: "El motor de IA no está configurado en el servidor." }, 503);

    let body;
    try {
      body = await request.json();
    } catch {
      return json({ error: "JSON no válido." }, 400);
    }

    const legs = Array.isArray(body.selections) ? body.selections : [];
    if (legs.length < 1 || legs.length > 50) {
      return json({ error: "La combinada debe contener entre 1 y 50 selecciones." }, 400);
    }

    const clean = [];
    for (const [index, leg] of legs.entries()) {
      const match = String(leg.match || "").trim().slice(0, 160);
      const market = String(leg.market || "").trim().slice(0, 100);
      const pick = String(leg.selection || "").trim().slice(0, 160);
      const odds = Number(leg.odds);
      if (!match || !market || !pick || !Number.isFinite(odds) || odds <= 1 || odds > 1000) {
        return json({ error: `Selección ${index + 1}: datos incompletos o cuota no válida.` }, 400);
      }
      clean.push({ match, market, selection: pick, odds });
    }

    const prompt = [
      "Eres el analista de riesgos deportivos de SportsAIPro. Evalúa la combinada completa, no cada selección como si fuera independiente.",
      "Usa exclusivamente los datos recibidos. No inventes estadísticas, lesiones, alineaciones, forma reciente ni datos históricos.",
      "Calcula la cuota conjunta como producto de cuotas y la probabilidad implícita bruta como 1/cuota conjunta. Aclara que no es una probabilidad real ni elimina el margen de la casa.",
      "Detecta selecciones del mismo partido y posibles correlaciones entre mercados. Señala las selecciones más frágiles usando solo la información disponible.",
      "No inventes una probabilidad real de acierto. Si faltan estadísticas del partido, indica que no se puede estimar con rigor y enumera qué datos hacen falta.",
      "Devuelve SOLO JSON válido con estas claves: summary (string), combined_odds (number), market_implied_percent (number), evidence_level (string: 'limitado' o 'suficiente'), estimated_success_percent (number o null), risk_level (string: 'bajo'|'medio'|'alto'|'muy alto'), risk_reasons (array strings), weakest_selections (array de objetos con index (1-based), reason), same_match_groups (array de objetos con match y selection_indexes), missing_data (array strings), suggestions (array strings).",
      "estimated_success_percent debe ser null si no hay datos estadísticos suficientes para una estimación defendible. No confundas la probabilidad implícita de cuotas con probabilidad estimada por el modelo.",
      "Datos de la combinada: " + JSON.stringify(clean)
    ].join("\n");

    try {
      const upstream = await fetch("https://api.openai.com/v1/responses", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.OPENAI_API_KEY}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          model: env.OPENAI_MODEL || "gpt-4.1-mini",
          input: prompt,
          text: { format: { type: "json_object" } },
          max_output_tokens: 1400
        })
      });
      const result = await upstream.json();
      if (!upstream.ok) {
        return json({ error: "El proveedor de IA no ha podido completar el análisis.", provider_status: upstream.status }, 502);
      }
      const output = (result.output || [])
        .flatMap(item => item.content || [])
        .filter(item => item.type === "output_text")
        .map(item => item.text)
        .join("");
      if (!output) return json({ error: "La IA no devolvió un informe legible." }, 502);
      let report;
      try { report = JSON.parse(output); }
      catch { return json({ error: "La respuesta del motor de IA no tenía el formato esperado." }, 502); }
      return json({ report });
    } catch {
      return json({ error: "No se pudo conectar con el motor de IA." }, 502);
    }
  }
};
