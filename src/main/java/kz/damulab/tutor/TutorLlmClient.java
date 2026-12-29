package kz.damulab.tutor;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import kz.damulab.ai.AiProviderCode;
import kz.damulab.ai.AiProviderProperties;
import kz.damulab.ai.AiRuntimeSelection;
import kz.damulab.ai.AiRuntimeSettingsService;
import kz.damulab.ai.AiUsageType;

/**
 * Вызывает модель из маршрута TUTOR (/admin/settings/ai). И OpenAI, и DeepSeek принимают один формат
 * Chat Completions, в том числе картинку в {@code image_url}, поэтому транспорт общий.
 * Фото понимают не все модели: у DeepSeek это deepseek-flash, у OpenAI — модели с поддержкой изображений.
 *
 * <p>Тексты и снимки в журнал не пишутся. Автоматических повторов нет: каждый стоит денег.</p>
 */
@Component
class TutorLlmClient {

    private static final Logger log = LoggerFactory.getLogger(TutorLlmClient.class);
    /** Запас включает скрытые рассуждения модели: сами ответы короткие. */
    static final int SHORT_ANSWER_TOKENS = 6000;
    /** Урок в несколько раз длиннее реплики репетитора. */
    static final int LESSON_TOKENS = 12000;

    private final AiRuntimeSettingsService settings;
    private final AiProviderProperties providers;
    private final ObjectMapper objectMapper;
    private final RestClient http;

    TutorLlmClient(AiRuntimeSettingsService settings, AiProviderProperties providers, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.settings = settings;
        this.providers = providers;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(180));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    /** Возвращает маршрут или отказывает до списания лимита, если запрос заведомо не выполнится. */
    AiRuntimeSelection route() {
        AiRuntimeSelection route = settings.resolve(AiUsageType.TUTOR);
        if (route.provider() != AiProviderCode.STUB) {
            String key = provider(route).getApiKey();
            if (!providers.isRealProvidersEnabled() || key == null || key.isBlank()) {
                throw unavailable("tutor_not_configured");
            }
        }
        return route;
    }

    /**
     * @param history      реплики по порядку, последняя — новый вопрос ученика
     * @param photoDataUrl снимок к последней реплике или {@code null}; прошлые снимки повторно не отправляются
     * @param maxTokens    предел ответа вместе со скрытыми рассуждениями модели
     */
    String reply(AiRuntimeSelection route, String system, List<TutorMessage> history, String photoDataUrl,
                 int maxTokens) {
        if (route.provider() == AiProviderCode.STUB) {
            return stub(history, photoDataUrl != null);
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", system));
        for (int index = 0; index < history.size(); index++) {
            TutorMessage message = history.get(index);
            boolean withPhoto = photoDataUrl != null && index == history.size() - 1;
            messages.add(Map.of(
                    "role", message.student() ? "user" : "assistant",
                    "content", withPhoto ? withPhoto(message.text(), photoDataUrl) : message.text()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", route.model());
        body.put("messages", messages);
        if (route.provider() == AiProviderCode.OPENAI) {
            body.put("store", false);
            body.put("max_completion_tokens", maxTokens);
        } else {
            // Рассуждение оставлено включённым: ошибка в вычислениях здесь хуже нескольких секунд ожидания.
            body.put("thinking", Map.of("type", "enabled"));
            body.put("max_tokens", maxTokens);
        }
        return send(route, body);
    }

    private String send(AiRuntimeSelection route, Map<String, Object> body) {
        long started = System.nanoTime();
        try {
            JsonNode response = http.post()
                    .uri(endpoint(route))
                    .header("Authorization", "Bearer " + provider(route).getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    // Готовые байты уходят с Content-Length: Map ушёл бы частями (chunked), что принимают не все шлюзы.
                    .body(objectMapper.writeValueAsBytes(body))
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode choice = response == null ? null : response.path("choices").path(0);
            String text = choice == null ? "" : choice.path("message").path("content").asText("").trim();
            // Обрезанный ответ (finish_reason=length) не показываем: ученик получил бы половину шага.
            if (text.isBlank() || !"stop".equals(choice.path("finish_reason").asText())) {
                throw unavailable("tutor_unavailable");
            }
            log.info("Tutor AI: provider={} model={} ms={} tokens={}", route.provider(), route.model(),
                    (System.nanoTime() - started) / 1_000_000, response.path("usage").path("total_tokens").asInt());
            return text;
        } catch (RestClientException | JsonProcessingException ex) {
            // Сообщение исключения может цитировать тело запроса, поэтому пишем только его тип.
            log.warn("Tutor AI failed: provider={} model={} type={}", route.provider(), route.model(),
                    ex.getClass().getSimpleName());
            throw unavailable("tutor_unavailable");
        }
    }

    private List<Map<String, Object>> withPhoto(String text, String photoDataUrl) {
        return List.of(
                Map.of("type", "text", "text", text),
                Map.of("type", "image_url", "image_url", Map.of("url", photoDataUrl)));
    }

    /** Заглушка позволяет посмотреть весь путь без ключа и расходов; она честно называет себя заглушкой. */
    private String stub(List<TutorMessage> history, boolean photo) {
        return "**[Stub: внешний LLM не вызван]** " + (photo ? "Фото получено. " : "")
                + "Здесь будет разбор: $2x + 3 = 7$. Реплик в разборе: " + history.size() + ".";
    }

    private AiProviderProperties.Provider provider(AiRuntimeSelection route) {
        return route.provider() == AiProviderCode.OPENAI ? providers.getOpenai() : providers.getDeepseek();
    }

    private String endpoint(AiRuntimeSelection route) {
        String base = provider(route).getBaseUrl().replaceAll("/+$", "");
        return base + (base.endsWith("/v1") ? "" : "/v1") + "/chat/completions";
    }

    private static TutorException unavailable(String code) {
        return new TutorException(HttpStatus.SERVICE_UNAVAILABLE, code);
    }
}
