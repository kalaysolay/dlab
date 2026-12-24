package kz.damulab.tutor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Проверяет сравнение слов: падежи совпадают, разные понятия нет. */
class LessonSearchServiceTest {

    @ParameterizedTest
    @CsvSource({
            "уравнений,уравнения,true", "систем,системы,true", "дроби,дробь,true", "умножать,умножение,true",
            "теңдеулер,теңдеу,true", "жүйесін,жүйесі,true", "7,7,true",
            "дроби,дробление,false", "число,часы,false", "7,77,false", "угол,уголок,true"
    })
    void comparesWordsByCommonBeginning(String left, String right, boolean expected) {
        assertThat(LessonSearchService.similar(left, right)).isEqualTo(expected);
    }
}
