package com.example.demoproyect.core.ai;

import com.example.demoproyect.core.Classifier;
import com.example.demoproyect.core.model.Classification;
import com.example.demoproyect.core.model.ScanResult;
import com.example.demoproyect.core.model.SourceClass;
import com.example.demoproyect.core.model.TargetLayer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

public class AiClient implements Classifier {

    private final String apiUrl;
    private final String apiKey;
    private final String model;
    private final ObjectMapper om = new ObjectMapper();

    private final OkHttpClient http = new OkHttpClient.Builder()
            .callTimeout(Duration.ofSeconds(60))
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();

    public AiClient(String apiUrl, String apiKey, String model) {
        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
        this.model = (model == null || model.isBlank()) ? "gpt-4o-mini" : model;
    }

    public AiClient(String apiUrl, String apiKey) {
        this(apiUrl, apiKey, System.getenv("AI_MODEL"));
    }

    @Override
    public List<Classification> classify(ScanResult scan) throws Exception {
        if (apiUrl == null || apiUrl.isBlank() || apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Configura AI_API_URL y AI_API_KEY");
        }
        // Decide modo
        if (apiUrl.contains("/chat/completions")) {
            return classifyWithOpenAI(scan);
        } else {
            return classifyWithCustomJson(scan);
        }
    }

    // ========= MODO 1: OpenAI/Azure OpenAI (chat/completions) =========

    private List<Classification> classifyWithOpenAI(ScanResult scan) throws IOException {
        String system = """
                Eres un arquitecto experto en Java/Spring y arquitectura hexagonal (ports & adapters).
                Clasifica CADA clase en una de: DOMAIN, APPLICATION, ADAPTER_IN, ADAPTER_OUT, INFRASTRUCTURE.
                Devuelve un JSON estricto con el formato:
                {
                  "classifications": [
                    {"pkg":"<paquete>", "name":"<clase>", "layer":"DOMAIN|APPLICATION|ADAPTER_IN|ADAPTER_OUT|INFRASTRUCTURE", "reason":"<breve>"}
                  ]
                }
                NO incluyas texto fuera del JSON.
                """;

        String user = buildUserPrompt(scan);

        Map<String, Object> payload = Map.of(
                "model", model,
                "temperature", 0,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", user)
                )
        );

        RequestBody body = RequestBody.create(om.writeValueAsBytes(payload), MediaType.parse("application/json"));
        Request req = new Request.Builder()
                .url(apiUrl)
                .addHeader("Authorization", "Bearer " + apiKey)
                .post(body)
                .build();

        try (Response res = http.newCall(req).execute()) {
            if (!res.isSuccessful()) {
                throw new RuntimeException("IA fallo: " + res.code() + " - " + (res.body() != null ? res.body().string() : ""));
            }
            Map<?, ?> resp = om.readValue(Objects.requireNonNull(res.body()).bytes(), Map.class);
            // OpenAI: choices[0].message.content
            String content = extractOpenAIContent(resp);
            if (content == null || content.isBlank()) {
                throw new RuntimeException("Respuesta IA vacía");
            }
            return parseClassificationJson(content, scan);
        }
    }

    @SuppressWarnings("unchecked")
    private String extractOpenAIContent(Map<?, ?> resp) {
        try {
            List<Map<String, Object>> choices = (List<Map<String, Object>>) resp.get("choices");
            if (choices == null || choices.isEmpty()) return null;
            Map<String, Object> msg = (Map<String, Object>) choices.get(0).get("message");
            Object content = (msg != null) ? msg.get("content") : null;
            return content != null ? content.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private String buildUserPrompt(ScanResult scan) throws JsonProcessingException {
        // Enviamos solo metadatos (no el contenido entero de archivos para ahorrar tokens)
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("basePackage", scan.basePackage());
        input.put("items", scan.classes().stream().map(c -> Map.of(
                "name", c.name(),
                "pkg", c.pkg(),
                "annotations", c.annotations(),
                "imports", c.imports()
        )).collect(Collectors.toList()));
        return om.writerWithDefaultPrettyPrinter().writeValueAsString(input);
    }

    // ========= MODO 2: Endpoint propio que devuelve { classifications: [...] } =========

    @SuppressWarnings("unchecked")
    private List<Classification> classifyWithCustomJson(ScanResult scan) throws IOException {
        Map<String, Object> payload = new HashMap<>();
        payload.put("instruction", "Clasifica cada clase Java en DOMAIN, APPLICATION, ADAPTER_IN, ADAPTER_OUT o INFRASTRUCTURE según arquitectura hexagonal. Devuelve JSON en 'classifications'.");
        payload.put("basePackage", scan.basePackage());
        payload.put("items", scan.classes().stream().map(c -> Map.of(
                "name", c.name(),
                "pkg", c.pkg(),
                "annotations", c.annotations(),
                "imports", c.imports()
        )).collect(Collectors.toList()));

        RequestBody body = RequestBody.create(om.writeValueAsBytes(payload), MediaType.parse("application/json"));
        Request req = new Request.Builder()
                .url(apiUrl)
                .addHeader("Authorization", "Bearer " + apiKey)
                .post(body)
                .build();

        try (Response res = http.newCall(req).execute()) {
            if (!res.isSuccessful()) throw new RuntimeException("IA fallo: " + res);
            Map<?, ?> resp = om.readValue(Objects.requireNonNull(res.body()).bytes(), Map.class);
            Object cls = resp.get("classifications");
            if (!(cls instanceof List<?> list)) {
                throw new RuntimeException("El endpoint no devolvió 'classifications' como lista");
            }
            return mapItemsToClassifications((List<Map<String, Object>>) list, scan);
        }
    }

    // ========= Utilidades comunes =========

    @SuppressWarnings("unchecked")
    private List<Classification> parseClassificationJson(String content, ScanResult scan) throws JsonProcessingException {
        Map<String, Object> root = om.readValue(content, Map.class);
        Object cls = root.get("classifications");
        if (!(cls instanceof List<?> list)) {
            throw new RuntimeException("JSON no contiene 'classifications'");
        }
        return mapItemsToClassifications((List<Map<String, Object>>) list, scan);
    }

    private List<Classification> mapItemsToClassifications(List<Map<String, Object>> items, ScanResult scan) {
        List<Classification> out = new ArrayList<>();
        for (Map<String, Object> i : items) {
            String pkg = asString(i.get("pkg"));
            String name = asString(i.get("name"));
            String layer = normalizeLayer(asString(i.get("layer")));
            String reason = asStringOrDefault(i.get("reason"), "by-ai");
            if (pkg == null || name == null || layer == null) continue;

            SourceClass src = scan.classes().stream()
                    .filter(c -> pkg.equals(c.pkg()) && name.equals(c.name()))
                    .findFirst().orElse(null);
            if (src == null) continue;

            try {
                out.add(new Classification(src, TargetLayer.valueOf(layer), reason));
            } catch (IllegalArgumentException ignored) {
                // capa inválida: la descartamos
            }
        }
        return out;
    }

    private static String asString(Object o) {
        return (o == null) ? null : String.valueOf(o);
    }

    private static String asStringOrDefault(Object o, String def) {
        String s = asString(o);
        return (s == null || s.isBlank()) ? def : s;
    }

    /**
     * Normaliza variantes como "adapter-in", "AdapterIn", "adapters.in" => ADAPTER_IN
     */
    private static String normalizeLayer(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace('.', '_').replace(' ', '_');
        switch (s) {
            case "DOMAIN":
                return "DOMAIN";
            case "APPLICATION":
                return "APPLICATION";
            case "ADAPTER_IN":
                return "ADAPTER_IN";
            case "ADAPTER_OUT":
                return "ADAPTER_OUT";
            case "INFRASTRUCTURE":
                return "INFRASTRUCTURE";
            default:
                return null;
        }
    }
}
