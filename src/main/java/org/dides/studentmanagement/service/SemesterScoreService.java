package org.dides.studentmanagement.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class SemesterScoreService {
    private final JdbcTemplate db;

    public boolean isOpen(int year, int semester) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT COALESCE((SELECT open FROM semester_score_entry
                WHERE academic_year = ? AND semester = ?), false)
                """, Boolean.class, year, semester));
    }

    // Both semester changes and grade transactions take the same PostgreSQL lock.
    private void lock(int year, int semester) {
        db.query("SELECT pg_advisory_xact_lock(?, ?)", rs -> {}, year, semester);
    }

    public void setOpen(int year, int semester, boolean open, String actor) {
        validateSemester(semester);
        lock(year, semester);
        db.update("""
                INSERT INTO semester_score_entry (academic_year, semester, open, changed_by)
                VALUES (?, ?, ?, ?) ON CONFLICT (academic_year, semester)
                DO UPDATE SET open = excluded.open, changed_by = excluded.changed_by, changed_at = now()
                """, year, semester, open, actor);
    }

    public void requireOpen(int year, int semester) {
        validateSemester(semester);
        lock(year, semester);
        if (!isOpen(year, semester)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Score entry is closed for this semester");
        }
    }

    public boolean assigned(long userId, long subjectId, int year) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM lecturer_subject
                WHERE lecturer_id = ? AND subject_id = ? AND academic_year = ?)
                """, Boolean.class, userId, subjectId, year));
    }

    private void validateSemester(int semester) {
        if (semester != 1 && semester != 2) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose semester 1 or 2");
    }
}
