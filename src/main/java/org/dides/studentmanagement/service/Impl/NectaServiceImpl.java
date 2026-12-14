package org.dides.studentmanagement.service.Impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.dides.studentmanagement.dto.NectaResultRequest;
import org.dides.studentmanagement.dto.NectaResultResponse;
import org.dides.studentmanagement.enums.ExaminationType;

import org.dides.studentmanagement.integration.necta.NectaClient;
import org.dides.studentmanagement.integration.necta.NectaResultParser;

import org.dides.studentmanagement.service.NectaService;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.time.Year;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class NectaServiceImpl implements NectaService {

    private final NectaClient nectaClient;
    private final NectaResultParser resultParser;

    private static final Pattern SECONDARY_NUMBER =
            Pattern.compile(
                    "([SP]\\d{4})[/-](\\d{4,5})(?:[/-](\\d{4}))?"
            );

    private static final Pattern QT_NUMBER =
            Pattern.compile("([MPS]\\d{4})[/-](\\d{4,5})(?:[/-](\\d{4}))?");

    private static final int MAX_REQUESTS = 16;

    @Override
    public NectaResultResponse retrieveResults(
            NectaResultRequest request) {

        if (request == null
                || request.examinationType() == null
                || request.examinationYear() == null
                || request.examinationNumber() == null) {

            throw new IllegalArgumentException(
                    "Examination type, number and year are required"
            );
        }

        ExaminationType type = request.examinationType();

        int year = request.examinationYear();

        if (year < 1980 || year > Year.now().getValue()) {

            throw new IllegalArgumentException(
                    "Invalid examination year"
            );
        }

        String number = normalizeNumber(
                type,
                request.examinationNumber()
                        .trim()
                        .toUpperCase(Locale.ROOT)
                        .replaceAll("\\s+", ""),
                year
        );

        String schoolCode = number.split("[/-]")[0]
                .toLowerCase(Locale.ROOT);

        String exam = type.name().toLowerCase(Locale.ROOT);

        String filename = type == ExaminationType.PSLE
                ? "shl_" + schoolCode
                : schoolCode;

        Set<String> urls = buildUrls(
                type,
                year,
                exam,
                filename
        );

        boolean pageFound = false;
        boolean upstreamError = false;

        int requests = 0;

        Set<String> visited = new LinkedHashSet<>();

        for (String url : urls) {

            if (requests >= MAX_REQUESTS) {
                break;
            }

            if (!visited.add(url)) {
                continue;
            }

            requests++;

            try {

                log.info(
                        "Checking examination source: {}",
                        url
                );

                Document document = nectaClient.fetch(url);

                if (document == null) {
                    continue;
                }

                String actualUrl = document.location();

                if (!matchesExamYear(actualUrl, type, year)) {
                    continue;
                }

                pageFound = true;

                NectaResultResponse result = resultParser.parse(
                        document,
                        type,
                        number,
                        year,
                        actualUrl
                );

                if (result != null) {

                    log.info(
                            "Examination result matched: type={}, year={}, source={}",
                            type,
                            year,
                            result.source()
                    );

                    return result;
                }

                // Resolve a school link from an examination index.
                for (Element link : document.select("a[href]")) {

                    if (requests >= MAX_REQUESTS) {
                        break;
                    }

                    String href = link.absUrl("href");

                    if (!nectaClient.isAllowed(href)) {
                        continue;
                    }

                    if (!matchesExamYear(href, type, year)) {
                        continue;
                    }

                    String path = URI.create(href)
                            .getPath()
                            .toLowerCase(Locale.ROOT);

                    boolean schoolLink =
                            path.endsWith("/" + filename + ".htm")
                            || path.endsWith("/" + filename + ".html")
                            || path.endsWith("/" + schoolCode + ".htm")
                            || path.endsWith("/" + schoolCode + ".html");

                    if (!schoolLink || !visited.add(href)) {
                        continue;
                    }

                    requests++;

                    Document schoolPage = nectaClient.fetch(href);

                    if (schoolPage == null) {
                        continue;
                    }

                    if (!matchesExamYear(
                            schoolPage.location(), type, year)) {
                        continue;
                    }

                    result = resultParser.parse(
                            schoolPage,
                            type,
                            number,
                            year,
                            schoolPage.location()
                    );

                    if (result != null) {
                        return result;
                    }
                }

            } catch (IOException e) {

                upstreamError = true;

                log.warn(
                        "Examination source unavailable: url={}, reason={}",
                        url,
                        e.getMessage()
                );
            }
        }

        String status;
        String message;

        if (pageFound) {

            status = "MANUAL_REVIEW";

            message = "An examination source was located, "
                    + "but no readable matching result was found. "
                    + "Please check your details or request manual review.";

        } else if (upstreamError) {

            status = "UNAVAILABLE";

            message = "Some examination sources are unavailable. "
                    + "Please try again later or request manual review.";

        } else {

            status = "SOURCE_NOT_FOUND";

            message = "No supported examination results page "
                    + "was located for this year. "
                    + "Please enter your education details manually.";
        }

        return new NectaResultResponse(
                false,
                false,
                status,
                message,
                type,
                number,
                year,
                null,
                null,
                null,
                null,
                List.of(),
                "EXAMINATION_RESULTS",
                null
        );
    }

    private Set<String> buildUrls(
            ExaminationType type,
            int year,
            String exam,
            String filename) {

        Set<String> urls = new LinkedHashSet<>();

        List<String> hosts = List.of(
                NectaClient.ARCHIVE_HOST,
                NectaClient.CURRENT_HOST
        );

        for (String host : hosts) {

            String root = "https://" + host
                    + "/results/" + year + "/" + exam + "/";

            if (type == ExaminationType.FTNA || type == ExaminationType.QT) {
                urls.add(root + "results/" + filename.toUpperCase(Locale.ROOT) + ".htm");
            }
            urls.add(root + "results/" + filename + ".htm");
            if (type == ExaminationType.QT) {
                urls.add(root + "qt.htm");
            }

            urls.add(root + type.name() + year
                    + "/results/" + filename + ".htm");

            urls.add(root + "results/" + filename + ".html");
        }

        // Historical independent archive.
        // Never classify these records as officially verified.
        String archive = "https://" + NectaClient.TETEA_HOST
                + "/exam-results/" + type.name() + year + "/";

        urls.add(archive + "results/" + filename + ".htm");
        urls.add(archive + filename + ".htm");
        urls.add(archive + "results/" + filename + ".html");

        for (String host : hosts) {

            String root = "https://" + host
                    + "/results/" + year + "/" + exam + "/";

            if (type == ExaminationType.QT) {
                urls.add("https://" + host + "/results/" + year + "/csee/QT%20" + year + ".htm");
            }
            urls.add(root + "index.htm");
            urls.add(root + exam + ".htm");
        }

        urls.add(archive + exam + ".htm");

        return urls;
    }

    private boolean matchesExamYear(
            String url,
            ExaminationType type,
            int year) {

        if (!nectaClient.isAllowed(url)) {
            return false;
        }

        String path = URI.create(url)
                .getPath()
                .toLowerCase(Locale.ROOT);

        String exam = type.name().toLowerCase(Locale.ROOT);

        if (type == ExaminationType.QT && path.equals("/results/" + year + "/csee/qt " + year + ".htm")) {
            return true;
        }
        return path.startsWith(
                "/results/" + year + "/" + exam + "/"
        ) || path.startsWith(
                "/exam-results/" + exam + year + "/"
        );
    }

    private String normalizeNumber(
            ExaminationType type,
            String number,
            int year) {

        if (type == ExaminationType.PSLE) {

            if (number.matches("PS\\d{7}[/-]\\d{4,5}")) {

                return number.replace('/', '-');
            }

        } else {

            Matcher matcher =
                    (type == ExaminationType.QT ? QT_NUMBER : SECONDARY_NUMBER).matcher(number);

            if (matcher.matches()) {

                String suffix = matcher.group(3);

                if (suffix != null
                        && Integer.parseInt(suffix) != year) {

                    throw new IllegalArgumentException(
                            "Examination number and year differ"
                    );
                }

                return matcher.group(1)
                        + "/"
                        + matcher.group(2);
            }
        }

        throw new IllegalArgumentException(
                "Invalid examination number format for " + type
        );
    }
}
