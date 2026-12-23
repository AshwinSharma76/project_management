package com.example.project_management_backend.common.util;

import com.example.project_management_backend.common.exception.BadRequestException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;

/**
 * The fields a list can be sorted by. Only these names are accepted, so callers cannot sort by hidden columns. Paths
 * use the aliases of the query; an optional relation needs a left join there, or rows without it would disappear.
 */
public final class SortFields {

    /** Each field with the ascending order that makes it up. */
    private final Map<String, Sort> fields = new LinkedHashMap<>();
    private final String usual;
    private final String tieBreaker;
    private Sort second = Sort.unsorted();

    /**
     * @param usual order without a wish of the caller, such as "createdAt,desc"
     * @param tieBreaker path of a unique column, so that no row appears on two pages
     */
    public SortFields(String usual, String tieBreaker) {
        this.usual = usual;
        this.tieBreaker = tieBreaker;
    }

    /** Orders rows with the same value, always ascending and ignoring case. */
    public SortFields then(String path) {
        second = JpaSort.unsafe("lower(" + path + ")");
        return this;
    }

    /** Numbers and times that are never null. */
    public SortFields value(String name, String path) {
        return add(name, "(" + path + ")");
    }

    /** Values that can be missing. Those rows come last in both directions. */
    public SortFields optional(String name, String path) {
        return add(name, missing(path), "(" + path + ")");
    }

    /** Ignores case. Missing texts come last in both directions. */
    public SortFields text(String name, String path) {
        return add(name, missing(path), "lower(" + path + ")");
    }

    /** In the order of the constants, for example LOW before HIGH, not by their names. */
    public SortFields constant(String name, String path, Enum<?>[] values) {
        return add(name, Stream.of(values).map(v -> "when " + path + " = '" + v.name() + "' then " + v.ordinal())
                .collect(Collectors.joining(" ", "(case ", " end)")));
    }

    /** The last expression follows the direction of the caller, the ones before it are always ascending. */
    private SortFields add(String name, String... expressions) {
        fields.put(name, JpaSort.unsafe(expressions));
        return this;
    }

    private static String missing(String path) {
        return "(case when " + path + " is null then 1 else 0 end)";
    }

    public Sort parse(String wanted) {
        String[] parts = (wanted == null || wanted.isBlank() ? usual : wanted).split(",", -1);
        Sort field = fields.get(parts[0].trim());
        String direction = parts.length == 1 ? "asc" : parts[1].trim().toLowerCase(Locale.ROOT);
        if (field == null || parts.length > 2 || !(direction.equals("asc") || direction.equals("desc"))) {
            throw new BadRequestException("sort must be one of " + String.join(", ", fields.keySet())
                    + ", optionally followed by ,asc or ,desc");
        }
        Sort.Direction order = Sort.Direction.fromString(direction);
        List<Sort.Order> orders = new ArrayList<>(field.toList());
        orders.add(orders.remove(orders.size() - 1).with(order));
        orders.addAll(second.toList());
        orders.addAll(JpaSort.unsafe(order, "(" + tieBreaker + ")").toList());
        return Sort.by(orders);
    }
}
