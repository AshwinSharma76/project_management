package com.example.project_management_backend.feature.attendance.service;

import com.example.project_management_backend.feature.attendance.dto.AttendanceFile;
import com.example.project_management_backend.feature.attendance.dto.AttendanceUploadResponse;
import java.io.InputStream;
import java.time.YearMonth;

/** The attendance of a whole month as an Excel file. */
public interface AttendanceSheetService {

    /**
     * Active users below the own level, filled with everything that is already known.
     *
     * @param month null for the current month
     * @param departmentId null for all departments
     */
    AttendanceFile template(YearMonth month, Long departmentId);

    /** Saves everything or, with any mistake, nothing. Empty cells change nothing. */
    AttendanceUploadResponse upload(InputStream file);
}
