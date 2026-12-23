package com.example.project_management_backend.common.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.project_management_backend.common.exception.BadRequestException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class SortFieldsTest {

    private final SortFields fields = new SortFields("name,desc", "x.id")
            .text("name", "x.name").value("level", "x.level");

    private String parse(String sort) {
        return fields.parse(sort).stream().map(o -> o.getProperty() + " " + o.getDirection())
                .collect(Collectors.joining(", "));
    }

    @Test
    void missingValuesStayLastAndTheIdDecidesTies() {
        String missing = "(case when x.name is null then 1 else 0 end) ASC, ";
        assertThat(parse(null)).isEqualTo(missing + "lower(x.name) DESC, (x.id) DESC").isEqualTo(parse(" "));
        assertThat(parse("name")).isEqualTo(missing + "lower(x.name) ASC, (x.id) ASC");
        assertThat(parse(" level , DESC ")).isEqualTo("(x.level) DESC, (x.id) DESC");
    }

    @Test
    void refusesEverythingElse() {
        for (String sort : new String[] {"x.name", "id", "level,down", "level,", ",", "level,asc,name", "(1)"}) {
            assertThatThrownBy(() -> parse(sort)).isInstanceOf(BadRequestException.class)
                    .hasMessage("sort must be one of name, level, optionally followed by ,asc or ,desc");
        }
    }
}
