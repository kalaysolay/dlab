package kz.damulab.tutor;

import org.springframework.http.HttpStatus;

/** Ожидаемый отказ со стабильным кодом для интерфейса; текст ученика в исключение не попадает. */
public class TutorException extends RuntimeException {

    private final HttpStatus status;

    public TutorException(HttpStatus status, String code) {
        super(code);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return getMessage();
    }
}
