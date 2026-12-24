package kz.damulab.tutor;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Возвращает короткий JSON с кодом ошибки, по которому страница выбирает текст на языке ученика. */
@RestControllerAdvice(assignableTypes = TutorApiController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TutorExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(TutorExceptionHandler.class);

    @ExceptionHandler(TutorException.class)
    ResponseEntity<Map<String, String>> tutor(TutorException exception) {
        // Лимиты и сбои провайдера видны в журнале, но без текста и идентификатора ученика.
        if (exception.getStatus().value() >= 429) {
            log.warn("Tutor request rejected: status={} code={}", exception.getStatus().value(), exception.getCode());
        }
        return ResponseEntity.status(exception.getStatus()).body(Map.of("error", exception.getCode()));
    }
}
