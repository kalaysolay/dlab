package kz.damulab.speaking;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Загружает только проверенные карточки из ресурсов; браузер не может прислать свой системный сценарий. */
@Component
public class SpeakingScenarioCatalog {
    private final List<SpeakingScenario> scenarios;
    public SpeakingScenarioCatalog(ObjectMapper mapper) throws IOException {
        try (var stream = new ClassPathResource("speaking/scenarios.json").getInputStream()) {
            scenarios = List.copyOf(mapper.readValue(stream, new TypeReference<List<SpeakingScenario>>() {}));
        }
        var lessons = scenarios.stream().filter(s -> !s.smallTalk()).toList();
        var smallTalks = scenarios.stream().filter(SpeakingScenario::smallTalk).toList();
        if (lessons.size() != 5 || smallTalks.size() != 1
                || scenarios.stream().map(SpeakingScenario::code).distinct().count() != scenarios.size()
                || scenarios.stream().anyMatch(s -> s.version() < 1 || !everyLevel(s.firstQuestions()))
                || lessons.stream().anyMatch(s -> s.questions().size() != 8)
                || smallTalks.stream().anyMatch(s -> s.questions().isEmpty() || s.answerLimit() < 8 || s.answerLimit() > 40
                    || s.starters() == null || s.starters().isEmpty() || !s.starters().stream().allMatch(SpeakingScenarioCatalog::everyLevel))) {
            throw new IllegalStateException("Invalid speaking scenario catalog");
        }
    }
    private static boolean everyLevel(Map<String, String> questions) {
        return questions != null && questions.keySet().containsAll(List.of("A2", "B1", "B2"));
    }
    public List<SpeakingScenario> list() { return scenarios; }
    public SpeakingScenario find(String code) {
        return scenarios.stream().filter(s -> s.code().equals(code)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "speaking_unknown_scenario"));
    }
}
