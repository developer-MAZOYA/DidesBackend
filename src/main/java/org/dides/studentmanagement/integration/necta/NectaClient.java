package org.dides.studentmanagement.integration.necta;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.concurrent.Semaphore;

@Component
public class NectaClient {

    public static final String CURRENT_HOST =
            "matokeo.necta.go.tz";

    public static final String ARCHIVE_HOST =
            "onlinesys.necta.go.tz";

    public static final String TETEA_HOST =
            "maktaba.tetea.org";

    private final Semaphore permits = new Semaphore(2);

    private long lastRequestTime = 0;

    public boolean isAllowed(String url) {

        try {

            URI uri = URI.create(url).normalize();

            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getPort() != -1) {
                return false;
            }

            String host = uri.getHost()
                    .toLowerCase(Locale.ROOT);

            String path = uri.getPath();

            if (path == null || path.contains("..")) {
                return false;
            }

            if (CURRENT_HOST.equals(host)
                    || ARCHIVE_HOST.equals(host)) {

                return path.startsWith("/results/")
                        || path.startsWith("/csee/")
                        || path.startsWith("/acsee/")
                        || path.startsWith("/psle/");
            }

            return TETEA_HOST.equals(host)
                    && path.startsWith("/exam-results/");

        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private synchronized void throttle()
            throws InterruptedException {

        long elapsed =
                System.currentTimeMillis() - lastRequestTime;

        if (elapsed < 1000) {
            Thread.sleep(1000 - elapsed);
        }

        lastRequestTime = System.currentTimeMillis();
    }

    public Document fetch(String url) throws IOException {

        if (!isAllowed(url)) {
            throw new IllegalArgumentException(
                    "Invalid examination source URL"
            );
        }

        if (!permits.tryAcquire()) {
            throw new IOException(
                    "Examination lookup service is busy"
            );
        }

        try {

            String currentUrl = url;

            for (int redirects = 0; redirects <= 3; redirects++) {

                throttle();

                Connection.Response response =
                        Jsoup.connect(currentUrl)
                                .userAgent("DIDES-Admission/1.0")
                                .timeout(10000)
                                .maxBodySize(5 * 1024 * 1024)
                                .followRedirects(false)
                                .ignoreHttpErrors(true)
                                .execute();

                int status = response.statusCode();

                if (status == 404 || status == 410) {
                    return null;
                }

                if (status >= 300 && status < 400) {

                    String location = response.header("Location");

                    if (location == null) {
                        throw new IOException("Invalid redirect");
                    }

                    String nextUrl = URI.create(currentUrl)
                            .resolve(location)
                            .normalize()
                            .toString();

                    if (!isAllowed(nextUrl)) {
                        throw new IOException(
                                "Redirect outside approved sources"
                        );
                    }

                    currentUrl = nextUrl;
                    continue;
                }

                if (status != 200) {
                    throw new IOException(
                            "Examination source returned HTTP "
                                    + status
                    );
                }

                return response.parse();
            }

            throw new IOException("Too many redirects");

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw new IOException(
                    "Examination lookup interrupted", e
            );

        } finally {

            permits.release();
        }
    }
}
