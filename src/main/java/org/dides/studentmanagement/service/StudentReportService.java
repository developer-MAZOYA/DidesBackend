package org.dides.studentmanagement.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.dides.studentmanagement.model.SubjectResult;
import org.dides.studentmanagement.repo.StudentProfileRepo;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentReportService {
    private static final Color NAVY = new Color(22, 61, 92);
    private static final Color LIGHT = new Color(232, 246, 253);
    private static final Color GOLD = new Color(240, 192, 90);
    private static final Color MUTED = new Color(76, 104, 124);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final ZoneId COLLEGE_ZONE = ZoneId.of("Africa/Dar_es_Salaam");
    private static final String COLLEGE = "Dodoma Institute of Development and Entrepreneurship Studies";

    public enum AcademicDocument {
        ONGOING, FINALIST, TRANSCRIPT
    }

    private final AnnualRegistrationService registration;
    private final AcademicService academics;
    private final StudentProfileRepo students;

    public byte[] statement(Long studentId, int year) {
        var record = registration.statement(studentId, year);
        var finance = record.finance();
        return pdf("Student financial statement", "FINANCE OFFICE", document -> {
            addIdentity(document, record.name(), record.registrationNumber(), record.programme(),
                    "Academic year", academicYear(year));
            heading(document, "Account summary (TZS)");
            var totals = table(new float[]{3f, 1.2f}, "Description", "Amount");
            if (finance.registrationFee() == null) {
                row(totals, 1, "Base fees", amount(finance.baseDue()));
            } else {
                row(totals, 1, "Registration fee", amount(finance.registrationFee()));
                row(totals, 1, "Tuition fee", amount(finance.tuitionFee()));
            }
            row(totals, 1, "Additional charges", amount(finance.amountDue().subtract(finance.baseDue())));
            row(totals, 1, "Total assessed", amount(finance.amountDue()));
            row(totals, 1, "Verified payments", amount(finance.amountPaid()));
            BigDecimal balance = finance.amountDue().subtract(finance.amountPaid());
            row(totals, 1, balance.signum() < 0 ? "Credit balance" : "Balance due", amount(balance.abs()));
            document.add(totals);
            document.add(paragraph("Payment or waiver reference  " + display(finance.reference()), 9, MUTED, false));

            heading(document, "Itemized additional charges");
            var activeCharges = record.charges().stream().filter(charge -> charge.voidedAt() == null).toList();
            if (activeCharges.isEmpty()) {
                document.add(paragraph("No additional charges recorded for this academic year.", 9, MUTED, false));
            } else {
                var charges = table(new float[]{1.1f, 1.45f, 3f, 1.2f}, "Date", "Type", "Description", "Amount (TZS)");
                for (var charge : activeCharges) {
                    row(charges, 3, DATE.format(charge.recordedAt().atZoneSameInstant(COLLEGE_ZONE)),
                            "FINE".equals(charge.kind()) ? "Fine" : "Extended academic fee",
                            charge.description(), amount(charge.amount()));
                }
                document.add(charges);
            }
            document.add(paragraph("Verified payments reflect the recorded annual total. Contact the Finance Office for individual receipts or corrections.",
                    9, MUTED, false));
        });
    }

    public byte[] academic(Long studentId, AcademicDocument type, Integer year, Integer semester) {
        if ((semester != null && (year == null || semester < 1 || semester > 2))
                || (type == AcademicDocument.TRANSCRIPT && (year != null || semester != null))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid result period");
        }
        var student = students.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (student.getRegistrationNumber() == null || student.getRegistrationNumber().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The student needs a permanent registration number");
        }
        var grades = academics.assessmentGrades(studentId).stream()
                .filter(result -> (year == null || result.getAcademicYear() == year)
                        && (semester == null || result.getSemester() == semester))
                .sorted(Comparator.comparingInt(SubjectResult::getAcademicYear)
                        .thenComparingInt(SubjectResult::getSemester)
                        .thenComparing(result -> result.getSubject().getName()))
                .toList();
        if (grades.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No finalized results for this period");
        String title = switch (type) {
            case ONGOING -> "Provisional results - ongoing student";
            case FINALIST -> "Provisional results - finalist";
            case TRANSCRIPT -> "Academic transcript";
        };
        var user = student.getUser();
        var gpa = academics.summarizeGpa(studentId, year, semester);
        return pdf(title, "ACADEMIC OFFICE", document -> {
            String period = year == null ? "All recorded academic periods" : academicYear(year)
                    + (semester == null ? "" : " / Semester " + semester);
            addIdentity(document, display(user.getFirstname()) + " " + display(user.getLastname()),
                    student.getRegistrationNumber(), student.getCourse().getCourseName(), "Result period", period);
            document.add(paragraph(type == AcademicDocument.TRANSCRIPT
                    ? "System-generated academic record. Refer to the Academic Office for certification."
                    : "Provisional record for academic review. This document does not certify award completion.",
                    9, MUTED, true));

            int currentYear = -1;
            int currentSemester = -1;
            PdfPTable results = null;
            for (SubjectResult grade : grades) {
                if (grade.getAcademicYear() != currentYear || grade.getSemester() != currentSemester) {
                    if (results != null) document.add(results);
                    currentYear = grade.getAcademicYear();
                    currentSemester = grade.getSemester();
                    heading(document, academicYear(currentYear) + " / Semester " + currentSemester);
                    results = table(new float[]{1.4f, 2.75f, .95f, .80f, .68f, .73f, 1.45f},
                            "Code", "Subject", "Credits", "Mark", "Grade", "Points", "Outcome");
                }
                String outcome = outcome(grade.getProgressionStatus());
                if (grade.getSupplementaryPercent() != null) {
                    outcome += "\nSupp: " + number(grade.getSupplementaryPercent()) + "%";
                }
                row(results, 2, display(grade.getSubject().getCode()), grade.getSubject().getName(),
                        String.valueOf(grade.getCredits()), number(grade.getFinalScore()) + "%",
                        display(grade.getGrade()), number(grade.getGradePoint()), outcome);
            }
            document.add(results);
            heading(document, "Grade point summary");
            var gpaTable = table(new float[]{1f, 1.3f, 1.4f},
                    "Recorded credits", "Weighted points", year == null ? "Cumulative GPA" : "Selected period GPA");
            row(gpaTable, 0, Integer.toString(gpa.credits()), number(gpa.qualityPoints()),
                    gpa.gpa() == null ? "Not available" : number(gpa.gpa()));
            document.add(gpaTable);
            document.add(paragraph("GPA is weighted by subject credits. Marks shown are the original finalized marks; supplementary attempts are shown separately.",
                    9, MUTED, false));
        });
    }

    private static String outcome(String status) {
        if (status == null) return "-";
        return switch (status) {
            case "PASSED" -> "Passed";
            case "CARRY_OVER" -> "Carry-over";
            case "SUPPLEMENTARY_REQUIRED" -> "Supplementary required";
            case "SUPPLEMENTARY_PASSED" -> "Supplementary passed";
            case "REVIEW_REQUIRED" -> "Academic review";
            default -> "-";
        };
    }

    private static byte[] pdf(String title, String office, PdfContent content) {
        var buffer = new ByteArrayOutputStream();
        var document = new Document(PageSize.A4, 42, 42, 61, 52);
        try {
            var writer = PdfWriter.getInstance(document, buffer);
            writer.setPageEvent(new PdfPageEventHelper() {
                @Override
                public void onEndPage(PdfWriter writer, Document document) {
                    var canvas = writer.getDirectContent();
                    var page = document.getPageSize();
                    canvas.setColorFill(NAVY);
                    canvas.rectangle(0, page.getTop() - 15, page.getWidth(), 15);
                    canvas.fill();
                    canvas.setColorStroke(GOLD);
                    canvas.moveTo(document.left(), 43);
                    canvas.lineTo(document.right(), 43);
                    canvas.stroke();
                    var footer = new PdfPTable(new float[]{4f, 1f});
                    footer.setTotalWidth(document.right() - document.left());
                    footer.addCell(cell("DIDES / " + office + " / " + DATE.format(LocalDate.now(COLLEGE_ZONE)), 8, MUTED, null, false, Element.ALIGN_LEFT));
                    footer.addCell(cell("Page " + writer.getPageNumber(), 8, MUTED, null, false, Element.ALIGN_RIGHT));
                    footer.writeSelectedRows(0, -1, document.left(), 39, canvas);
                }
            });
            document.addTitle(title);
            document.addAuthor(COLLEGE);
            document.open();
            var crest = Image.getInstance(StudentReportService.class.getResource("/reports/dides-crest.png"));
            crest.scaleToFit(48, 52);
            var brand = new PdfPTable(new float[]{1f, 7f});
            brand.setWidthPercentage(100);
            var logoCell = new PdfPCell(crest);
            logoCell.setBorder(Rectangle.NO_BORDER);
            logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            brand.addCell(logoCell);
            var collegeCell = new PdfPCell();
            collegeCell.setBorder(Rectangle.NO_BORDER);
            collegeCell.addElement(paragraph("DIDES", 24, NAVY, true));
            collegeCell.addElement(paragraph(COLLEGE, 10, MUTED, false));
            collegeCell.addElement(paragraph(office, 9, MUTED, true));
            brand.addCell(collegeCell);
            document.add(brand);
            var pageTitle = paragraph(title, 18, NAVY, true);
            pageTitle.setSpacingBefore(12);
            pageTitle.setSpacingAfter(10);
            document.add(pageTitle);
            content.write(document);
        } catch (DocumentException | IOException exception) {
            throw new IllegalStateException("Unable to generate " + title, exception);
        } finally {
            if (document.isOpen()) document.close();
        }
        return buffer.toByteArray();
    }

    @FunctionalInterface
    private interface PdfContent {
        void write(Document document) throws DocumentException;
    }

    private static void addIdentity(Document document, String student, String number, String programme,
                                    String periodLabel, String period) throws DocumentException {
        var identity = new PdfPTable(new float[]{1.2f, 3.8f});
        identity.setWidthPercentage(100);
        for (var item : List.of(new String[]{"Student", student}, new String[]{"Registration number", display(number)},
                new String[]{"Programme", programme}, new String[]{periodLabel, period})) {
            identity.addCell(cell(item[0], 9, NAVY, LIGHT, true, Element.ALIGN_LEFT));
            identity.addCell(cell(display(item[1]), 10, NAVY, LIGHT, false, Element.ALIGN_LEFT));
        }
        document.add(identity);
    }

    private static void heading(Document document, String heading) throws DocumentException {
        var paragraph = paragraph(heading, 12, NAVY, true);
        paragraph.setLeading(15);
        paragraph.setSpacingBefore(12);
        paragraph.setSpacingAfter(4);
        document.add(paragraph);
    }

    private static PdfPTable table(float[] widths, String... columns) {
        var table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingBefore(4);
        table.setHeaderRows(1);
        table.setSplitLate(false);
        for (String column : columns) {
            var header = cell(column, 9, Color.WHITE, NAVY, true, Element.ALIGN_LEFT);
            header.setPaddingLeft(4);
            header.setPaddingRight(4);
            table.addCell(header);
        }
        return table;
    }

    private static void row(PdfPTable table, int numericFrom, String... values) {
        Color background = table.size() % 2 == 0 ? LIGHT : Color.WHITE;
        for (int index = 0; index < values.length; index++) {
            table.addCell(cell(display(values[index]), 9, NAVY, background, false,
                    index >= numericFrom ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT));
        }
    }

    private static PdfPCell cell(String value, int size, Color color, Color background, boolean bold, int alignment) {
        var cell = new PdfPCell(new Phrase(value, new Font(Font.HELVETICA, size, bold ? Font.BOLD : Font.NORMAL, color)));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(7);
        cell.setHorizontalAlignment(alignment);
        if (background != null) cell.setBackgroundColor(background);
        return cell;
    }

    private static Paragraph paragraph(String value, int size, Color color, boolean bold) {
        var paragraph = new Paragraph(value, new Font(Font.HELVETICA, size, bold ? Font.BOLD : Font.NORMAL, color));
        paragraph.setSpacingAfter(5);
        return paragraph;
    }

    private static String academicYear(int year) { return year + "/" + (year + 1); }
    private static String display(String value) { return value == null || value.isBlank() ? "-" : value; }
    private static String amount(BigDecimal value) {
        var format = NumberFormat.getNumberInstance(Locale.ENGLISH);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(value);
    }
    private static String number(double value) { return String.format(Locale.ROOT, "%.2f", value); }
}
