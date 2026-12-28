package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.common.exception.BadRequestException;
import com.example.project_management_backend.common.exception.InvalidSheetException;
import com.example.project_management_backend.feature.attendance.enums.AttendanceCode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Layout of the Excel file: three lines per user (status, check-in and check-out) and one column per day. Knows
 * nothing about what is allowed on a day.
 */
public final class AttendanceSheet {

    /** What one day of one user says; everything is null for empty cells. */
    public record Day(AttendanceCode code, LocalTime checkIn, LocalTime checkOut) {

        public static final Day EMPTY = new Day(null, null, null);

        public boolean isEmpty() {
            return code == null && checkIn == null && checkOut == null;
        }
    }

    /**
     * @param days one entry per day of the month
     * @param rows numbers of the lines, by {@link #STATUS}, {@link #CHECK_IN} and {@link #CHECK_OUT}
     */
    public record UserDays(long userId, String name, List<Day> days, Map<String, Integer> rows) {

        public UserDays(long userId, String name, List<Day> days) {
            this(userId, name, days, Map.of());
        }

        /** @param day from 1 */
        public String cell(String line, int day) {
            return AttendanceSheet.cell(rows.getOrDefault(line, rows.values().iterator().next()),
                    FIRST_DAY + day - 1);
        }

        public String nameCell() {
            return AttendanceSheet.cell(rows.values().iterator().next(), 1);
        }
    }

    public record Content(YearMonth month, List<UserDays> users, Mistakes mistakes) {
    }

    /** Collects wrong cells, so that all of them can be corrected at once. */
    public static final class Mistakes {

        private static final int MOST = 100;
        private final Map<String, String> byCell = new LinkedHashMap<>();
        private int count;

        public void add(String cell, String message) {
            count++;
            if (byCell.size() < MOST) {
                byCell.putIfAbsent(cell, message);
            }
        }

        public void throwIfAny() {
            if (count > 0) {
                throw new InvalidSheetException(count, byCell);
            }
        }
    }

    public static final String STATUS = "Status";
    public static final String CHECK_IN = "Check In";
    public static final String CHECK_OUT = "Check Out";

    private static final List<String> LINES = List.of(STATUS, CHECK_IN, CHECK_OUT);
    private static final String NAME = "Attendance";
    private static final int HEADER = 1;
    private static final int FIRST_DAY = 3;
    /** With the month: another month can start on the same day of the week. */
    private static final DateTimeFormatter TITLE = DateTimeFormatter.ofPattern("dd MMM EEE", Locale.ENGLISH);
    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final List<DateTimeFormatter> TIMES = List.of(
            DateTimeFormatter.ofPattern("H:mm"), DateTimeFormatter.ofPattern("H:mm:ss"),
            DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("h:mm:ss a", Locale.ENGLISH));

    static {
        // A small file can unpack to something huge; the sheet of a thousand users needs about 5 MB
        ZipSecureFile.setMaxEntrySize(30L * 1024 * 1024);
    }

    private AttendanceSheet() {
    }

    /** @param dayOff whether this day of the month is a weekend or a holiday */
    public static byte[] write(YearMonth month, List<UserDays> users, IntPredicate dayOff) {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = book.createSheet(NAME);
            Styles styles = new Styles(book);
            Row top = sheet.createRow(0);
            text(top, 0, "Month", styles.locked);
            text(top, 1, month.toString(), styles.locked);
            text(top, 2, "Fill in the days. Empty cells change nothing. The codes are explained in the sheet Help.",
                    styles.plain);
            Row header = sheet.createRow(HEADER);
            List<String> titles = titles(month);
            for (int i = 0; i < titles.size(); i++) {
                text(header, i, titles.get(i), styles.locked);
            }
            int next = HEADER + 1;
            for (UserDays user : users) {
                for (String line : LINES) {
                    Row row = sheet.createRow(next++);
                    row.createCell(0).setCellValue(user.userId());
                    row.getCell(0).setCellStyle(styles.id);
                    text(row, 1, user.name(), styles.id);
                    text(row, 2, line, styles.id);
                    for (int day = 1; day <= user.days().size(); day++) {
                        Cell cell = row.createCell(FIRST_DAY + day - 1);
                        cell.setCellStyle(styles.of(line, dayOff.test(day)));
                        fill(cell, line, user.days().get(day - 1));
                    }
                }
            }
            sheet.setColumnWidth(0, 9 * 256);
            sheet.setColumnWidth(1, 26 * 256);
            sheet.setColumnWidth(2, 11 * 256);
            for (int i = FIRST_DAY; i < titles.size(); i++) {
                sheet.setColumnWidth(i, 12 * 256);
            }
            sheet.createFreezePane(FIRST_DAY, HEADER + 1);
            addChecks(sheet, users.size(), titles.size() - 1);
            // Nobody needs the password. It only stops changes by mistake: the upload compares ID and name itself
            sheet.protectSheet(UUID.randomUUID().toString());
            sheet.lockFormatColumns(false);
            addHelp(book.createSheet("Help"));
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void fill(Cell cell, String line, Day day) {
        if (line.equals(STATUS)) {
            if (day.code() != null) {
                cell.setCellValue(day.code().getText());
            }
            return;
        }
        LocalTime time = line.equals(CHECK_IN) ? day.checkIn() : day.checkOut();
        if (time != null) {
            cell.setCellValue((time.getHour() * 60 + time.getMinute()) / (double) MINUTES_PER_DAY);
        }
    }

    /** Excel itself refuses wrong codes and times that are typed in. Pasted values only fail at the upload. */
    private static void addChecks(XSSFSheet sheet, int users, int lastColumn) {
        if (users == 0) {
            return;
        }
        CellRangeAddressList codes = new CellRangeAddressList();
        CellRangeAddressList times = new CellRangeAddressList();
        for (int i = 0; i < users; i++) {
            int row = HEADER + 1 + i * LINES.size();
            codes.addCellRangeAddress(row, FIRST_DAY, row, lastColumn);
            times.addCellRangeAddress(row + 1, FIRST_DAY, row + 2, lastColumn);
        }
        DataValidationHelper helper = sheet.getDataValidationHelper();
        String[] texts = AttendanceCode.texts().toArray(String[]::new);
        addCheck(sheet, helper.createValidation(helper.createExplicitListConstraint(texts), codes),
                "Use one of " + String.join(", ", texts));
        addCheck(sheet, helper.createValidation(helper.createDecimalConstraint(
                DataValidationConstraint.OperatorType.BETWEEN, "0", "0.99999"), times),
                "Write a time such as 09:30 or 18:30");
    }

    private static void addCheck(Sheet sheet, DataValidation check, String message) {
        check.setShowErrorBox(true);
        check.createErrorBox("Attendance", message);
        check.setSuppressDropDownArrow(true); // the name is misleading: this shows the arrow in xlsx files
        sheet.addValidationData(check);
    }

    private static void addHelp(Sheet sheet) {
        List<String[]> lines = new ArrayList<>();
        lines.add(new String[] {"Code", "Meaning"});
        for (AttendanceCode code : AttendanceCode.values()) {
            lines.add(new String[] {code.getText(), code.getMeaning()});
        }
        lines.add(new String[] {"", ""});
        lines.add(new String[] {"Times",
            "24 hours, such as 09:30 and 18:30. Only with P, WFH, HD and HD-WFH, and optional."});
        lines.add(new String[] {"", "A check-out that is earlier than the check-in is on the next day."});
        lines.add(new String[] {"", "Leaving early turns P into half a day. The time for it belongs to the shift."});
        lines.add(new String[] {"", "To take a time away again, edit the day in the application."});
        lines.add(new String[] {"Empty", "Changes nothing."});
        lines.add(new String[] {"Future", "Only L and H."});
        lines.add(new String[] {"Users",
            "User ID and Name cannot be changed. Download a new file after a user was added or renamed."});
        for (int i = 0; i < lines.size(); i++) {
            Row row = sheet.createRow(i);
            row.createCell(0).setCellValue(lines.get(i)[0]);
            row.createCell(1).setCellValue(lines.get(i)[1]);
        }
        sheet.setColumnWidth(0, 10 * 256);
        sheet.setColumnWidth(1, 95 * 256);
    }

    private static void text(Row row, int column, String text, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(text);
        cell.setCellStyle(style);
    }

    private static List<String> titles(YearMonth month) {
        List<String> titles = new ArrayList<>(List.of("User ID", "Name", "Entry"));
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            titles.add(TITLE.format(month.atDay(day)));
        }
        return titles;
    }

    /** Wrong cells are collected in the result. A file that is not such a sheet at all is refused at once. */
    public static Content read(InputStream file) {
        try (XSSFWorkbook book = new XSSFWorkbook(file)) {
            Sheet sheet = book.getSheet(NAME);
            if (sheet == null) {
                throw changed("the sheet " + NAME + " is missing");
            }
            YearMonth month = month(sheet.getRow(0));
            Row header = sheet.getRow(HEADER);
            List<String> titles = titles(month);
            for (int i = 0; i < titles.size(); i++) {
                if (header == null || !titles.get(i).equals(textOf(header.getCell(i)))) {
                    throw changed("cell " + cell(HEADER, i) + " must be " + titles.get(i));
                }
            }
            Mistakes mistakes = new Mistakes();
            return new Content(month, readUsers(sheet, month.lengthOfMonth(), mistakes), mistakes);
        } catch (BadRequestException e) {
            throw e;
        } catch (IOException | RuntimeException e) { // the library has many exceptions for broken files
            throw new BadRequestException("This is not an Excel file (.xlsx) that can be read");
        }
    }

    private static YearMonth month(Row top) {
        String text = top == null ? null : textOf(top.getCell(1));
        try {
            return YearMonth.parse(text == null ? "" : text);
        } catch (DateTimeException e) {
            throw changed("cell B1 must be the month, such as 2026-12");
        }
    }

    private static BadRequestException changed(String what) {
        return new BadRequestException("This is not the attendance template: " + what + ". Download a new one.");
    }

    private static List<UserDays> readUsers(Sheet sheet, int days, Mistakes mistakes) {
        Map<Long, Map<String, Row>> lines = new LinkedHashMap<>();
        Map<Long, String> names = new LinkedHashMap<>();
        for (Row row : sheet) {
            if (row.getRowNum() <= HEADER || isEmpty(row, FIRST_DAY + days)) {
                continue;
            }
            Long id = id(row.getCell(0));
            String line = textOf(row.getCell(2));
            String name = textOf(row.getCell(1));
            if (id == null) {
                mistakes.add(cell(row.getRowNum(), 0), "The User ID is missing or was changed");
            } else if (line == null || !LINES.contains(line)) {
                mistakes.add(cell(row.getRowNum(), 2), "Must be one of " + String.join(", ", LINES));
            } else if (name == null || !name.equals(names.computeIfAbsent(id, i -> name))) {
                mistakes.add(cell(row.getRowNum(), 1), "The name does not belong to User ID " + id);
            } else if (lines.computeIfAbsent(id, i -> new LinkedHashMap<>()).putIfAbsent(line, row) != null) {
                mistakes.add(cell(row.getRowNum(), 2), "User ID " + id + " already has a line " + line);
            }
        }
        List<UserDays> users = new ArrayList<>();
        lines.forEach((id, rows) -> {
            List<Day> month = new ArrayList<>();
            for (int day = 1; day <= days; day++) {
                month.add(day(rows, FIRST_DAY + day - 1, mistakes));
            }
            Map<String, Integer> numbers = new LinkedHashMap<>();
            rows.forEach((line, row) -> numbers.put(line, row.getRowNum()));
            users.add(new UserDays(id, names.get(id), month, numbers));
        });
        return users;
    }

    private static Day day(Map<String, Row> rows, int column, Mistakes mistakes) {
        Cell status = cellOf(rows.get(STATUS), column);
        String text = textOf(status);
        AttendanceCode code = text == null ? null : AttendanceCode.parse(text).orElse(null);
        if (text != null && code == null) {
            mistakes.add(cell(status), "Must be one of " + String.join(", ", AttendanceCode.texts()));
            return Day.EMPTY;
        }
        try {
            return new Day(code, time(cellOf(rows.get(CHECK_IN), column)), time(cellOf(rows.get(CHECK_OUT), column)));
        } catch (NotATimeException e) {
            mistakes.add(cell(e.cell), "Must be a time such as 09:30 or 18:30");
            return Day.EMPTY;
        }
    }

    private static final class NotATimeException extends RuntimeException {
        private final transient Cell cell;

        private NotATimeException(Cell cell) {
            this.cell = cell;
        }
    }

    private static LocalTime time(Cell cell) {
        String text = textOf(cell);
        if (text == null) {
            return null;
        }
        if (typeOf(cell) == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            if (value < 0 || value >= 1) {
                throw new NotATimeException(cell);
            }
            long minutes = Math.round(value * MINUTES_PER_DAY) % MINUTES_PER_DAY;
            return LocalTime.ofSecondOfDay(minutes * 60);
        }
        for (DateTimeFormatter format : TIMES) {
            try {
                return LocalTime.parse(text.toUpperCase(Locale.ROOT), format).withSecond(0);
            } catch (DateTimeParseException e) {
                // the next format
            }
        }
        throw new NotATimeException(cell);
    }

    private static Long id(Cell cell) {
        if (textOf(cell) == null) {
            return null;
        }
        try {
            return typeOf(cell) == CellType.NUMERIC ? Long.valueOf((long) cell.getNumericCellValue())
                    : Long.valueOf(textOf(cell));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isEmpty(Row row, int columns) {
        for (int i = 0; i < columns; i++) {
            if (textOf(row.getCell(i)) != null) {
                return false;
            }
        }
        return true;
    }

    private static Cell cellOf(Row row, int column) {
        return row == null ? null : row.getCell(column);
    }

    private static CellType typeOf(Cell cell) {
        return cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
    }

    /** @return null for an empty cell */
    private static String textOf(Cell cell) {
        if (cell == null) {
            return null;
        }
        String text = switch (typeOf(cell)) {
            case STRING -> cell.getStringCellValue().strip();
            case NUMERIC -> String.valueOf(cell.getNumericCellValue());
            case BLANK -> "";
            default -> "?";
        };
        return text.isEmpty() ? null : text;
    }

    private static String cell(Cell cell) {
        return cell(cell.getRowIndex(), cell.getColumnIndex());
    }

    private static String cell(int row, int column) {
        return new CellReference(row, column).formatAsString();
    }

    /** Few and shared: an Excel file can only hold a limited number of them. */
    private static final class Styles {

        private final XSSFWorkbook book;
        private final CellStyle plain;
        private final CellStyle locked;
        private final CellStyle id;
        private final CellStyle code;
        private final CellStyle time;
        private final CellStyle codeOff;
        private final CellStyle timeOff;

        private Styles(XSSFWorkbook book) {
            this.book = book;
            plain = book.createCellStyle();
            Font bold = book.createFont();
            bold.setBold(true);
            locked = style("@", IndexedColors.PALE_BLUE, true);
            locked.setFont(bold);
            id = style("General", IndexedColors.GREY_25_PERCENT, true);
            code = style("@", null, false);
            time = style("hh:mm", null, false);
            codeOff = style("@", IndexedColors.LIGHT_YELLOW, false);
            timeOff = style("hh:mm", IndexedColors.LIGHT_YELLOW, false);
        }

        private CellStyle style(String format, IndexedColors color, boolean isLocked) {
            CellStyle style = book.createCellStyle();
            style.setDataFormat(book.createDataFormat().getFormat(format));
            style.setLocked(isLocked);
            style.setAlignment(isLocked ? HorizontalAlignment.LEFT : HorizontalAlignment.CENTER);
            style.setBorderBottom(BorderStyle.HAIR);
            style.setBorderRight(BorderStyle.HAIR);
            if (color != null) {
                style.setFillForegroundColor(color.getIndex());
                style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            return style;
        }

        private CellStyle of(String line, boolean dayOff) {
            if (line.equals(STATUS)) {
                return dayOff ? codeOff : code;
            }
            return dayOff ? timeOff : time;
        }
    }
}
