package ch.andreskonrad.torenta.torrent.api;

import ch.andreskonrad.torenta.preference.service.PreferenceService;
import ch.andreskonrad.torenta.torrent.dto.TorrentEntry;
import ch.andreskonrad.torenta.torrent.dto.TorrentSearchBuilder;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.conn.DnsResolver;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

//originally found in https://github.com/anthony-salutari/Java-Pirate-Bay-Api
@Component
public class PirateBayHtmlAPI implements TorrentProvider {

    private static final Logger LOGGER = LoggerFactory.getLogger(PirateBayHtmlAPI.class);

    private final PreferenceService preferenceService;
    private final DocumentFetcher documentFetcher;

    @Autowired
    public PirateBayHtmlAPI(PreferenceService preferenceService) {
        this(preferenceService, PirateBayHtmlAPI::fetchDocument);
    }

    PirateBayHtmlAPI(PreferenceService preferenceService, DocumentFetcher documentFetcher) {
        this.preferenceService = preferenceService;
        this.documentFetcher = documentFetcher;
    }

    @Override
    public List<TorrentEntry> find(TorrentQuery query) throws HttpServerErrorException {
        return findEntries(query);
    }

    private ArrayList<TorrentEntry> findEntries(TorrentQuery query) throws HttpServerErrorException {
        Document doc = getDocumentWithFallbacks(query);

        Elements tableRows = doc.select("#searchResult tr");

        ArrayList<TorrentEntry> torrentEntries = new ArrayList<>();
        for (Element row : tableRows) {
            if (!row.hasClass("header")) {
                try {
                    torrentEntries.add(parsePiratebayEntry(row));
                } catch (RuntimeException ignored) {
                    // Malformed result rows do not invalidate the other search results.
                }
            }
        }

        return torrentEntries;
    }

    private Document getDocumentWithFallbacks(TorrentQuery query) throws HttpServerErrorException {
        Exception lastFailure = null;
        for (URI frontendUrl : preferenceService.loadPirateBayFrontendUrls()) {
            URI searchUri = query.getPirateBayFrontendSearchURI(frontendUrl);
            try {
                InetAddress[] addresses = preferenceService.resolvePirateBayFrontendAddresses(frontendUrl);
                Document document = documentFetcher.fetch(searchUri, addresses);
                if (document.selectFirst("table#searchResult") == null) {
                    throw new IOException("Response did not contain a Pirate Bay search result table");
                }
                preferenceService.savePirateBayFrontendUrl(frontendUrl);
                return document;
            } catch (IOException | IllegalArgumentException exception) {
                lastFailure = exception;
                LOGGER.warn("Pirate Bay frontend {} failed: {}", frontendUrl, exception.toString());
            }
        }
        throw new HttpServerErrorException(HttpStatus.BAD_GATEWAY,
                "Could not connect to a Pirate Bay frontend: "
                        + (lastFailure == null ? "no frontend configured" : lastFailure.toString()));
    }

    private static Document fetchDocument(URI uri, InetAddress[] addresses) throws IOException {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(5000)
                .setConnectionRequestTimeout(5000)
                .setSocketTimeout(5000)
                .build();
        DnsResolver dnsResolver = host -> {
            if (!host.equalsIgnoreCase(uri.getHost())) {
                throw new UnknownHostException("Unexpected redirect host");
            }
            return addresses.clone();
        };

        try (CloseableHttpClient httpClient = HttpClients.custom()
                .setDefaultRequestConfig(requestConfig)
                .setDnsResolver(dnsResolver)
                .disableRedirectHandling()
                .build()) {
            HttpGet request = new HttpGet(uri);
            request.setHeader("User-Agent", "Java 25 HttpClient Bot");
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                int statusCode = response.getStatusLine().getStatusCode();
                if (statusCode < 200 || statusCode >= 300) {
                    throw new IOException("Pirate Bay frontend returned HTTP " + statusCode);
                }
                if (response.getEntity() == null) {
                    throw new IOException("Pirate Bay frontend returned an empty response");
                }
                String html = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
                return Jsoup.parse(html, uri.toString());
            }
        }
    }

    private TorrentEntry parsePiratebayEntry(Element element) {
        final TorrentSearchBuilder builder = new TorrentSearchBuilder();

        Element td1 = element.children().select("td").first();
        ArrayList<Element> categories = td1.children().select("a");
        builder.setCategory(categories.get(0).text());

        Element td2 = element.children().select("td").get(1);
        Element aTorrentName = td2.children().select("a").first();
        builder.setName(aTorrentName.text());

        Element td3 = element.children().select("td").get(2);
        builder.setUploadedTime(td3.text());

        Element td4 = element.children().select("td").get(3);
        Element magnetLink = td4.children().select("a").first();
        builder.setMagnetLink(magnetLink.attr("href"));

        ArrayList<Element> icons = td4.children().select("img");
        for (Element icon : icons) {
            String attribute = icon.attr("alt");

            if (attribute.equals("VIP")) {
                builder.setUploaderIsVIP(true);
            }
            if (attribute.equals("Trusted")) {
                builder.setUploaderIsTrusted(true);
            }
        }

        Element td5 = element.children().select("td").get(4);
        builder.setSize(td5.text());

        Element td6 = element.children().select("td").get(5);
        builder.setNumberOfSeeders(Integer.parseInt(td6.text()));

        Element td7 = element.children().select("td").get(6);
        builder.setNumberOfLeechers(Integer.parseInt(td7.text()));

        Element td8 = element.children().select("td").get(7);
        builder.setUploader(td8.text());

        return builder.createTorrentEntry();
    }

    @FunctionalInterface
    interface DocumentFetcher {
        Document fetch(URI uri, InetAddress[] addresses) throws IOException;
    }
}
