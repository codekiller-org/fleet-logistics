package com.fleet.logistics.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class GeminiAssistantService {

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.model:gemini-flash-lite-latest}")
    private String model;

    private static final String FALLBACK_MODEL = "gemini-flash-latest";

    private final FleetContextService contextService;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public GeminiAssistantService(FleetContextService contextService) {
        this.contextService = contextService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public String ask(String question) {
        return ask(question, "CUSTOMER", Collections.emptyList());
    }

    public String ask(String question, String role) {
        return ask(question, role, Collections.emptyList());
    }

    public String ask(String question, String role, List<Map<String, String>> history) {
        String safeRole = (role == null || role.isBlank()) ? "CUSTOMER" : role.trim().toUpperCase();
        String liveContext = contextService.buildLiveContextSummary(safeRole);

        if (apiKey == null || apiKey.isBlank()) {
            return offlineFallback(question, liveContext, "GEMINI_API_KEY haijawekwa kwenye environment.");
        }

        String primaryModel = model.trim();
        String payload = buildRequestPayload(question, liveContext, safeRole, history);

        String[] modelsToTry = primaryModel.equals(FALLBACK_MODEL)
                ? new String[]{primaryModel}
                : new String[]{primaryModel, FALLBACK_MODEL};

        String lastErrorReason = "Hakuna jibu lililopatikana.";

        for (String currentModel : modelsToTry) {
            try {
                String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                        + currentModel + ":generateContent?key=" + apiKey.trim();

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(60))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() == 200) {
                    JsonNode json = objectMapper.readTree(response.body());
                    return json.path("candidates").get(0)
                            .path("content").path("parts").get(0)
                            .path("text").asText("Hakuna jibu lililopatikana.");
                }

                lastErrorReason = "Gemini API (" + currentModel + ") ilirudisha status " + response.statusCode();
                if (response.statusCode() != 503 && response.statusCode() != 429 && response.statusCode() != 404) {
                    break;
                }
            } catch (Exception ex) {
                lastErrorReason = "Kosa halisi (" + currentModel + "): " + ex.getMessage();
            }
        }

        return offlineFallback(question, liveContext, lastErrorReason);
    }

    private String buildRequestPayload(String question, String liveContext, String role, List<Map<String, String>> history) {
        try {
            ObjectNode root = objectMapper.createObjectNode();
            ObjectNode systemInstruction = root.putObject("system_instruction");
            ArrayNode sysParts = systemInstruction.putArray("parts");

            String systemKnowledge =
                    "=== MAELEZO KAMILI YA MFUMO (SYSTEM KNOWLEDGE) ===\n" +
                    "- Jina la mfumo: Real-Time Fleet Tracking & Delivery Logistics.\n" +
                    "- Maana ya jina: Ni mfumo wa kidijitali wa kusimamia na kufuatilia magari (fleet) na mizigo (delivery logistics) kwa wakati halisi (real-time) kupitia GPS na AI.\n" +
                    "- Kazi kuu za mfumo:\n" +
                    "  1. Kufuatilia eneo halisi la magari kwenye ramani (GPS tracking).\n" +
                    "  2. Kukadiria muda wa kufika (ETA) na hatari ya kuchelewa (Delay Risk).\n" +
                    "  3. Kusimamia usajili wa madereva, magari, na mizigo.\n" +
                    "  4. Kujibu maswali ya watumiaji moja kwa moja kupitia AI.\n" +
                    "- Jinsi ya kusajili dereva/gari/mzigo mpya (kwa Admin tu):\n" +
                    "  * Ingia kwenye Admin Dashboard -> Tab ya Watumiaji, Magari, au Oda/Dispatch -> Jaza fomu na bofya Hifadhi/Sajili.\n" +
                    "- Majukumu (Roles):\n" +
                    "  * ADMIN: Anaona na kusimamia madereva, magari, mizigo yote, na ramani.\n" +
                    "  * DRIVER: Anatuma taarifa za GPS za safari yake na kubadilisha hali ya mzigo (ASSIGNED -> IN_TRANSIT -> DELIVERED).\n" +
                    "  * CUSTOMER: Anaweza kufuatilia mzigo kwa Tracking Code na kuuliza maswali ya jumla kuhusu mfumo.\n" +
                    "- Mawasiliano ya uongozi/msaada: 0657609119.\n";

            String accessRule;
            if ("ADMIN".equals(role)) {
                accessRule = "Mtumiaji huyu ni ADMIN. Ana ruhusa kamili ya kuona data zote za madereva, magari, mizigo yote, na takwimu za mfumo. " +
                             "Bado linda faragha: usitoe nywila (passwords), API keys, au taarifa za siri za kiusalama.";
            } else if ("DRIVER".equals(role)) {
                accessRule = "Mtumiaji huyu ni DRIVER (Dereva). Ana ruhusa ya kuona magari na taarifa za safari/GPS za jumla pekee. " +
                             "HANA ruhusa ya kuona namba za simu za wateja wengine, orodha ya watumiaji wengine, wala mizigo isiyo ya kwake. " +
                             "Akiuliza taarifa za siri za mteja mwingine au Admin, kataa kwa heshima na mwelekeze uongozi kupitia 0657609119.";
            } else {
                accessRule = "Mtumiaji huyu ni CUSTOMER (Mteja). HANA ruhusa ya kuona orodha ya mizigo ya watu wengine, namba za simu za madereva, wala data za ndani za kampuni. " +
                             "Akiuliza kuhusu mzigo wake binafsi au tracking code, mwelekeze atumie tab ya 'Fuatilia Mzigo' au awasiliane na uongozi kupitia 0657609119. " +
                             "Jibu kwa ufasaha maswali yake ya jumla kuhusu mfumo.";
            }

            sysParts.addObject().put("text",
                    "Wewe ni msaidizi mahiri wa AI katika mfumo wa Real-Time Fleet Tracking & Delivery Logistics. " +
                    "SHERIA KALI YA LUGHA: Angalia lugha ya swali la mtumiaji. Ikiwa ameuliza kwa KIINGEREZA (mfano: what, how, list, benefits, tell me, in english), lazima ujibu kwa KIINGEREZA 100% hata kama data za mfumo zimeandikwa kwa Kiswahili. Ikiwa ameuliza kwa KISWAHILI, jibu kwa KISWAHILI 100%. " +
                    "Kumbuka mazungumzo yaliyopita; ikiwa mtumiaji atasema 'in english', 'kwa kiswahili', au 'fupisha', fanya hivyo kwenye jibu lako lililotangulia.\n\n" +
                    accessRule + "\n\n" +
                    systemKnowledge + "\n" +
                    "=== DATA YA MOJA KWA MOJA KUTOKA DATABASE ===\n" +
                    liveContext);

            ArrayNode contents = root.putArray("contents");

            if (history != null && !history.isEmpty()) {
                for (Map<String, String> turn : history) {
                    String turnRole = "model".equalsIgnoreCase(turn.get("role")) ? "model" : "user";
                    String text = turn.getOrDefault("text", "").trim();
                    if (!text.isEmpty()) {
                        ObjectNode node = contents.addObject();
                        node.put("role", turnRole);
                        node.putArray("parts").addObject().put("text", text);
                    }
                }
            }

            ObjectNode userTurn = contents.addObject();
            userTurn.put("role", "user");
            userTurn.putArray("parts").addObject().put("text", question);

            ObjectNode genConfig = root.putObject("generationConfig");
            genConfig.put("maxOutputTokens", 600);
            genConfig.put("temperature", 0.4);

            return objectMapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new RuntimeException("Imeshindikana kutengeneza JSON payload", e);
        }
    }

    private String offlineFallback(String question, String liveContext, String reason) {
        return "[Hali ya Offline / Fallback - " + reason + "]\n" +
               "Swali lako: \"" + question + "\"\n\n" +
               liveContext;
    }
}
