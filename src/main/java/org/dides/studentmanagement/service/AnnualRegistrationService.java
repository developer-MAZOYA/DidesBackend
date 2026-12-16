package org.dides.studentmanagement.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.OffsetDateTime;
import java.util.List;
import org.dides.studentmanagement.model.StudentProfile;
import org.dides.studentmanagement.repo.StudentProfileRepo;
import org.dides.studentmanagement.repo.UserRepo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AnnualRegistrationService {
    private final JdbcTemplate db;
    private final StudentProfileRepo students;
    private final UserRepo users;
    private final Month startMonth;

    public AnnualRegistrationService(JdbcTemplate db, StudentProfileRepo students, UserRepo users,
                                     @Value("${dides.academic-year.start-month:9}") int startMonth) {
        this.db = db;
        this.students = students;
        this.users = users;
        this.startMonth = Month.of(startMonth);
    }

    public int academicYear() {
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Dar_es_Salaam"));
        return academicYear(today);
    }

    public int academicYear(LocalDate today) {
        return today.getMonthValue() < startMonth.getValue() ? today.getYear() - 1 : today.getYear();
    }

    public LocalDate yearStart(int year) {
        return LocalDate.of(year, startMonth, 1);
    }

    public boolean isRegistered(Long studentId) {
        Finance finance = finance(studentId, academicYear());
        return finance != null && finance.completedAt() != null;
    }

    public record Finance(BigDecimal baseDue, BigDecimal amountDue, BigDecimal amountPaid, String reference, OffsetDateTime completedAt, BigDecimal registrationFee, BigDecimal tuitionFee) {
        public boolean cleared() { return amountPaid.compareTo(amountDue) >= 0; }
    }

    public record Charge(Long id, String kind, String description, BigDecimal amount, OffsetDateTime recordedAt,
                         OffsetDateTime voidedAt, String voidReason) {}

    public record Status(Long id, String name, String email, String programme, String registrationNumber,
                         int yearOfStudy, LocalDate startsOn, LocalDate expiresOn, String state, Finance finance, List<Charge> charges, boolean photoUploaded, boolean certificatesVerified) {}

    private Finance finance(Long id, int year) {
        return db.query("""
                SELECT r.amount_due, r.amount_due + COALESCE((SELECT SUM(c.amount) FROM annual_registration_charge c
                WHERE c.student_id = r.student_id AND c.academic_year = r.academic_year AND c.voided_at IS NULL), 0),
                r.amount_paid, r.finance_reference, r.completed_at, r.registration_fee, r.tuition_fee
                FROM student_annual_registration r WHERE r.student_id = ? AND r.academic_year = ?
                """, (rs, row) -> new Finance(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getString(4),
                rs.getObject(5, OffsetDateTime.class), rs.getBigDecimal(6), rs.getBigDecimal(7)), id, year).stream().findFirst().orElse(null);
    }

    private Status status(StudentProfile profile, int year, Finance entry) {
        LocalDate starts = yearStart(year);
        String state = entry == null ? "AWAITING_FINANCE" : entry.completedAt() != null ? "REGISTERED"
                : entry.cleared() ? "READY" : "BALANCE_DUE";
        var user = profile.getUser();
        return new Status(profile.getId(), user.getFirstname() + " " + user.getLastname(), user.getEmail(),
                profile.getCourse().getCourseName(), profile.getRegistrationNumber(), profile.getCurrentYear(),
                starts, starts.plusYears(1), state, entry, db.query("""
                    SELECT id, kind, description, amount, recorded_at, voided_at, void_reason FROM annual_registration_charge
                    WHERE student_id = ? AND academic_year = ? ORDER BY id
                    """, (rs, row) -> new Charge(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getBigDecimal(4), rs.getObject(5, OffsetDateTime.class), rs.getObject(6, OffsetDateTime.class), rs.getString(7)), profile.getId(), year), hasPhoto(profile.getId(), year), certificatesVerified(profile));
    }

    public StudentProfile profile(String email) {
        var user = users.findByEmail(email);
        if (user == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student account not found");
        return students.findByUserId(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No student profile is linked to this account"));
    }

    @Transactional(readOnly = true)
    public Status mine(String email) {
        var profile = profile(email);
        int year = academicYear();
        return status(profile, year, finance(profile.getId(), year));
    }

    @Transactional(readOnly = true)
    public Status statement(Long studentId, int year) {
        var profile = students.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        var entry = finance(studentId, year);
        if (entry == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No verified finance record exists for this academic year");
        }
        return status(profile, year, entry);
    }

    @Transactional(readOnly = true)
    public List<Status> queue() {
        int year = academicYear();
        return students.findAll().stream().map(p -> status(p, year, finance(p.getId(), year))).toList();
    }

    public Status recordFinance(Long id, BigDecimal due, BigDecimal registrationFee, BigDecimal tuitionFee, BigDecimal paid, String reference, String reviewer) {
        var profile = lock(id);
        int year = academicYear();
        var current = finance(id, year);
        if (registrationFee != null || tuitionFee != null) {
            if (!validAmount(registrationFee) || !validAmount(tuitionFee)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter both the registration fee and tuition fee.");
            }
            due = registrationFee.add(tuitionFee);
        } else if (current != null && current.registrationFee() != null) {
            if (due == null || due.compareTo(current.baseDue()) != 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Change registration and tuition fees separately.");
            }
            registrationFee = current.registrationFee();
            tuitionFee = current.tuitionFee();
        }
        if (current != null && current.completedAt() != null && current.registrationFee() != null
                && (registrationFee.compareTo(current.registrationFee()) != 0 || tuitionFee.compareTo(current.tuitionFee()) != 0)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration and tuition fees are fixed after registration.");
        }
        if (current != null && current.completedAt() != null && due != null && due.compareTo(current.baseDue()) != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Record additional fees as a separate charge after registration");
        }
        if (!validAmount(due) || !validAmount(paid) || reference == null || reference.isBlank() || reference.strip().length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter valid fee amounts and a receipt or waiver reference");
        }
        db.update("""
                INSERT INTO student_annual_registration
                    (student_id, academic_year, amount_due, amount_paid, finance_reference, reviewed_by, registration_fee, tuition_fee)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (student_id, academic_year) DO UPDATE SET
                    amount_due = excluded.amount_due, amount_paid = excluded.amount_paid,
                    finance_reference = excluded.finance_reference, reviewed_by = excluded.reviewed_by,
                    registration_fee = excluded.registration_fee, tuition_fee = excluded.tuition_fee,
                    reviewed_at = now()
                """, id, year, due, paid, reference.strip(), reviewer, registrationFee, tuitionFee);
        return status(profile, year, finance(id, year));
    }

    public Status addCharge(Long id, String kind, String description, BigDecimal amount, String reviewer) {
        var profile = lock(id);
        int year = academicYear();
        if (!("FINE".equals(kind) || "EXTENDED_FEES".equals(kind)) || description == null || description.isBlank()
                || description.strip().length() > 180 || !validAmount(amount) || amount.signum() == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a charge type, description and positive amount");
        }
        db.update("""
                INSERT INTO annual_registration_charge (student_id, academic_year, kind, description, amount, recorded_by)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, year, kind, description.strip(), amount, reviewer);
        return status(profile, year, finance(id, year));
    }

    public Status voidCharge(Long id, Long chargeId, String reason, String reviewer) {
        var profile = lock(id);
        int year = academicYear();
        if (reason == null || reason.isBlank() || reason.strip().length() > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a reason of up to 180 characters");
        }
        if (!Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM annual_registration_charge
                WHERE id = ? AND student_id = ? AND academic_year = ?)
                """, Boolean.class, chargeId, id, year))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Charge not found for this student and year");
        }
        db.update("""
                UPDATE annual_registration_charge SET voided_at = now(), voided_by = ?, void_reason = ?
                WHERE id = ? AND student_id = ? AND academic_year = ? AND voided_at IS NULL
                """, reviewer, reason.strip(), chargeId, id, year);
        return status(profile, year, finance(id, year));
    }

    private boolean validAmount(BigDecimal value) {
        return value != null && value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal("999999999999.99")) <= 0;
    }

    private boolean hasPhoto(Long studentId, int year) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM student_registration_photo WHERE student_id = ? AND academic_year = ?)
                """, Boolean.class, studentId, year));
    }

    public Status uploadPhoto(String email, org.springframework.web.multipart.MultipartFile file) {
        var profile = lock(profile(email).getId());
        int year = academicYear();
        var entry = finance(profile.getId(), year);
        if (entry != null && entry.completedAt() != null && hasPhoto(profile.getId(), year)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The photo for this completed registration is already on file");
        }
        byte[] photo = RegistrationPortrait.normalize(file);
        db.update("""
                INSERT INTO student_registration_photo (student_id, academic_year, photo) VALUES (?, ?, ?)
                ON CONFLICT (student_id, academic_year) DO UPDATE SET photo = excluded.photo, uploaded_at = now()
                """, profile.getId(), year, photo);
        return status(profile, year, entry);
    }

    @Transactional(readOnly = true)
    public byte[] myPhoto(String email) {
        var profile = profile(email);
        return db.query("""
                SELECT photo FROM student_registration_photo WHERE student_id = ? AND academic_year = ?
                """, (rs, row) -> rs.getBytes(1), profile.getId(), academicYear()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No passport photo is on file for this academic year"));
    }

    private boolean certificatesVerified(StudentProfile profile) {
        return profile.getRegistrationNumber() != null || Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM registration_certificate_verification WHERE student_id = ?)
                """, Boolean.class, profile.getId()));
    }

    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> certificateQueue() {
        return db.queryForList("""
                SELECT p.id, u.firstname, u.lastname, u.email, c.course_name,
                       v.verified_at IS NOT NULL AS verified
                FROM student_profiles p JOIN users u ON u.id = p.user_id
                JOIN courses c ON c.id = p.course_id
                LEFT JOIN registration_certificate_verification v ON v.student_id = p.id
                WHERE p.registration_number IS NULL ORDER BY u.lastname, u.firstname
                """);
    }

    public void verifyCertificates(Long id, String reviewer) {
        lock(id);
        db.update("""
                INSERT INTO registration_certificate_verification (student_id, verified_by)
                VALUES (?, ?) ON CONFLICT (student_id) DO NOTHING
                """, id, reviewer);
    }

    public Status complete(String email) {
        var profile = lock(profile(email).getId());
        int year = academicYear();
        var entry = finance(profile.getId(), year);
        if (entry != null && entry.completedAt() != null) return status(profile, year, entry);
        if (entry == null || !entry.cleared()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Finance clearance is required");
        }
        if (!hasPhoto(profile.getId(), year)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Upload your passport photo before completing registration");
        }
        if (!certificatesVerified(profile)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The Academic Office must verify your original certificates before registration");
        }
        Boolean renewed = db.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM student_annual_registration
                WHERE student_id = ? AND academic_year < ? AND completed_at IS NOT NULL)
                """, Boolean.class, profile.getId(), year);
        if (Boolean.TRUE.equals(renewed)) profile.setCurrentYear(profile.getCurrentYear() + 1);
        if (profile.getRegistrationNumber() == null) {
            profile.setRegistrationNumber("T%d-%05d".formatted(year, profile.getUser().getId()));
        }
        profile.setCurrentSemester(1);
        db.update("""
                UPDATE student_annual_registration SET completed_at = now()
                WHERE student_id = ? AND academic_year = ?
                """, profile.getId(), year);
        return status(profile, year, finance(profile.getId(), year));
    }

    private StudentProfile lock(Long id) {
        return students.findForGrading(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student profile not found"));
    }
}
