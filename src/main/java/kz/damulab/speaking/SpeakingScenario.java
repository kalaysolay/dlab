package kz.damulab.speaking;

import java.util.List;
import java.util.Map;

/** Версионируемая учебная карточка. Копия целиком закрепляется в созданной сессии. */
public record SpeakingScenario(String code, int version, String titleRu, String titleKk,
        String englishTitle, String descriptionRu, String descriptionKk, String icon,
        String opening, Map<String, String> firstQuestions, List<String> questions, List<String> hints,
        String mode, Integer maxAnswers, List<Map<String, String>> starters) {
    private static final String SMALL_TALK = "SMALL_TALK";
    /** Лишние попытки сверх ответов: возвраты к беседе тоже занимают ход, но не засчитываются. */
    private static final int LESSON_TOTAL_TURNS = 12, SMALL_TALK_EXTRA_TURNS = 6;

    /** Снимки до появления режимов не содержат mode и остаются учебными ситуациями. */
    public boolean smallTalk() { return SMALL_TALK.equals(mode); }
    public int answerLimit() { return maxAnswers == null ? questions.size() : maxAnswers; }
    public int totalLimit() { return smallTalk() ? answerLimit() + SMALL_TALK_EXTRA_TURNS : LESSON_TOTAL_TURNS; }

    /** В сессии закрепляется одна тема для начала; список остальных в снимок не попадает. */
    SpeakingScenario withStarter(int index) {
        if (starters == null || starters.isEmpty()) return this;
        return new SpeakingScenario(code, version, titleRu, titleKk, englishTitle, descriptionRu, descriptionKk, icon,
                opening, starters.get(Math.floorMod(index, starters.size())), questions, hints, mode, maxAnswers, null);
    }
    public String title(String language) { return "kk".equals(language) ? titleKk : titleRu; }
}
