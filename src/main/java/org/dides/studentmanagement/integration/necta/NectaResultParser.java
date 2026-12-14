package org.dides.studentmanagement.integration.necta;

import org.dides.studentmanagement.dto.NectaResultResponse;
import org.dides.studentmanagement.dto.NectaSubjectResult;
import org.dides.studentmanagement.enums.ExaminationType;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class NectaResultParser {

    private static final Pattern SUBJECT_PATTERN =
            Pattern.compile(
                    "([\\p{L}\\p{N}./&() ]+?)\\s*[-–:]\\s*"
                    + "['\"]?([A-FSIX]|ABS|FLD|\\*+)['\"]?"
                    + "(?=\\s|,|;|$)",
                    Pattern.CASE_INSENSITIVE
            );

    private static final Pattern QT_CENTRE =
            Pattern.compile("(?i)^QT (\\d{4}) RESULTS FOR\\s*:\\s*([A-Z]\\d{4})\\s*-\\s*(.+)$");
    private static final Pattern QT_CANDIDATE =
            Pattern.compile("(?i)^(\\d{4,5})\\s+[MF]\\s+.+?\\s+(PASSED|FAILED|ABS(?:ENT)?|WITHHELD|\\*+)\\s*$");

    public NectaResultResponse parse(
            Document document,
            ExaminationType examinationType,
            String examinationNumber,
            Integer examinationYear,
            String sourceUrl) {

        String schoolName = extractSchoolName(
                document,
                examinationNumber
        );

        for (Element row : document.select("tr")) {

            Elements columns = cells(row);

            if (columns.isEmpty()) {
                continue;
            }

            int candidateColumn = -1;

            for (int i = 0; i < Math.min(columns.size(), 2); i++) {

                if (normalize(columns.get(i).text())
                        .equals(normalize(examinationNumber))) {

                    candidateColumn = i;
                    break;
                }
            }

            if (candidateColumn < 0) {
                continue;
            }

            List<String> headers = extractHeaders(
                    row,
                    columns.size()
            );

            String division = null;
            String points = null;
            String averageGrade = null;

            List<NectaSubjectResult> subjects =
                    new ArrayList<>();

            for (int i = 0; i < columns.size(); i++) {

                if (i == candidateColumn) {
                    continue;
                }

                String value = columns.get(i).text().trim();

                String header = i < headers.size()
                        ? headers.get(i)
                        : "";

                if (examinationType == ExaminationType.QT
                        && value.matches("(?i)PASSED?|FAILED?|ABS(?:ENT)?|WITHHELD|\\*+")) {
                    division = value.toUpperCase(Locale.ROOT);
                    continue;
                }

                if (header.contains("DIVISION")
                        || header.equals("DIV")) {

                    division = value;
                    continue;
                }

                if (header.contains("POINT")
                        || header.contains("AGGREGATE")
                        || header.equals("AGGT")) {

                    points = value;
                    continue;
                }

                if (header.contains("AVERAGE")
                        || header.equals("AVG")) {

                    averageGrade = value;
                    continue;
                }

                if (header.contains("SEX")
                        || header.contains("GENDER")
                        || header.contains("NAME")
                        || header.contains("CANDIDATE")
                        || header.contains("NUMBER")
                        || header.contains("STATUS")) {

                    continue;
                }

                Matcher matcher = SUBJECT_PATTERN.matcher(value);

                boolean matched = false;

                while (matcher.find()) {

                    matched = true;

                    String subject = matcher.group(1)
                            .trim()
                            .toUpperCase(Locale.ROOT);

                    String grade = matcher.group(2)
                            .trim()
                            .toUpperCase(Locale.ROOT);

                    if (subject.contains("AVERAGE GRADE")) {

                        averageGrade = grade;

                    } else {

                        addSubject(subjects, subject, grade);
                    }
                }

                // PSLE tables sometimes have one subject per column.
                if (!matched
                        && examinationType == ExaminationType.PSLE
                        && !header.isBlank()
                        && isSubjectHeader(header)
                        && value.matches("(?i)[A-F]|ABS|X|\\*+")) {

                    addSubject(
                            subjects,
                            header,
                            value.toUpperCase(Locale.ROOT)
                    );
                }
            }

            // Legacy CSEE / ACSEE table layout.
            if (examinationType != ExaminationType.PSLE
                    && candidateColumn == 0
                    && columns.size() >= 5
                    && headers.isEmpty()) {

                String possiblePoints = columns.get(2).text().trim();
                String possibleDivision = columns.get(3).text().trim();

                if (possiblePoints.matches("\\d+")) {
                    points = possiblePoints;
                }

                if (possibleDivision.matches(
                        "(?i)I|II|III|IV|0|O|ABS|FLD")) {

                    division = possibleDivision;
                }
            }

            if (subjects.isEmpty() && (examinationType != ExaminationType.QT || division == null)) {
                continue;
            }

            return match(examinationType, examinationNumber, examinationYear, schoolName,
                    division, points, averageGrade, subjects, sourceUrl);
        }

        return examinationType == ExaminationType.QT
                ? parseQtReport(document, examinationNumber, examinationYear, sourceUrl) : null;
    }

    private NectaResultResponse parseQtReport(Document document, String number, int year, String sourceUrl) {
        String[] index = number.split("/", 2);
        if (index.length != 2) return null;

        String centreName = null;
        for (String line : document.body().wholeText().split("\\R")) {
            var centre = QT_CENTRE.matcher(line.strip());
            if (centre.matches()) {
                centreName = Integer.parseInt(centre.group(1)) == year && centre.group(2).equalsIgnoreCase(index[0])
                        ? centre.group(3).strip() : null;
                continue;
            }
            if (centreName == null) continue;
            var candidate = QT_CANDIDATE.matcher(line.strip());
            if (candidate.matches() && index[1].equals(candidate.group(1))) {
                return match(ExaminationType.QT, number, year, centreName,
                        candidate.group(2).toUpperCase(Locale.ROOT), null, null, List.of(), sourceUrl);
            }
        }
        return null;
    }

    private NectaResultResponse match(ExaminationType examinationType, String examinationNumber,
                                      int examinationYear, String schoolName, String division, String points,
                                      String averageGrade, List<NectaSubjectResult> subjects, String sourceUrl) {
        boolean archived = NectaClient.TETEA_HOST.equalsIgnoreCase(
                URI.create(sourceUrl).getHost()
        );

        return new NectaResultResponse(
                true,
                false,
                archived
                        ? "ARCHIVED_RESULT_MATCH"
                        : "PUBLIC_RESULT_MATCH",

                archived
                        ? "Historical examination result found. "
                          + "Manual verification is required."
                        : "Public NECTA result found. "
                          + "Applicant identity requires verification.",

                examinationType,
                examinationNumber,
                examinationYear,
                schoolName,
                division,
                points,
                averageGrade,
                List.copyOf(subjects),

                archived
                        ? "TETEA_HISTORICAL_ARCHIVE"
                        : "NECTA_PUBLIC_RESULTS",

                sourceUrl
        );
    }

    private Elements cells(Element row) {

        Elements result = new Elements();

        for (Element child : row.children()) {

            if ("td".equals(child.normalName())
                    || "th".equals(child.normalName())) {

                result.add(child);
            }
        }

        return result;
    }

    private List<String> extractHeaders(
            Element row,
            int columnCount) {

        Element table = row.closest("table");

        if (table == null) {
            return List.of();
        }

        for (Element possibleHeader : table.select("tr")) {

            if (possibleHeader == row) {
                break;
            }

            if (possibleHeader.closest("table") != table) {
                continue;
            }

            Elements columns = cells(possibleHeader);

            if (columns.size() != columnCount) {
                continue;
            }

            String first = columns.getFirst()
                    .text()
                    .toUpperCase(Locale.ROOT);

            if (first.contains("CNO")
                    || first.contains("CAND")
                    || first.contains("INDEX")
                    || first.contains("NUMBER")
                    || first.contains("NAMBA")) {

                return columns.stream()
                        .map(Element::text)
                        .map(String::trim)
                        .map(v -> v.toUpperCase(Locale.ROOT))
                        .toList();
            }
        }

        return List.of();
    }

    private boolean isSubjectHeader(String header) {

        return header.matches(
                ".*(KISWAHILI|ENGLISH|MATHEMATICS|HISABATI"
                + "|SCIENCE|SAYANSI|MAARIFA|SOCIAL STUDIES"
                + "|CIVIC|URAIA|STADI ZA KAZI"
                + "|VOCATIONAL|HISTORY|GEOGRAPHY"
                + "|HISTORIA|JIografia).*".toUpperCase(Locale.ROOT)
        );
    }

    private void addSubject(
            List<NectaSubjectResult> subjects,
            String subject,
            String grade) {

        if (subject.isBlank()) {
            return;
        }

        boolean exists = subjects.stream()
                .anyMatch(item ->
                        item.subject().equalsIgnoreCase(subject));

        if (!exists) {
            subjects.add(
                    new NectaSubjectResult(subject, grade)
            );
        }
    }

    private String extractSchoolName(
            Document document,
            String examinationNumber) {

        String schoolCode =
                examinationNumber.split("[/-]")[0];

        for (Element element :
                document.select("h1,h2,h3,h4,h5,p,font,b,center")) {

            String text = element.text().trim();

            if (text.length() > 200) {
                continue;
            }

            String upper = text.toUpperCase(Locale.ROOT);

            if (upper.startsWith(schoolCode)
                    && text.length() > schoolCode.length()) {

                return text.substring(schoolCode.length())
                        .replaceFirst("^\\s*[-:]?\\s*", "")
                        .trim();
            }

            String suffix = " - " + schoolCode;

            if (upper.endsWith(suffix)) {

                return text.substring(
                        0,
                        text.length() - suffix.length()
                ).trim();
            }
        }

        return null;
    }

    private String normalize(String value) {

        return value.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "")
                .replace('-', '/');
    }
}
