package ch.andreskonrad.torenta.torrent.api;

import ch.andreskonrad.torenta.preference.service.PreferenceService;
import ch.andreskonrad.torenta.torrent.dto.TorrentEntry;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpServerErrorException;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PirateBayHtmlAPITest {

    @Test
    void searchParsesRowsAndSkipsHeadersAndMalformedRows() {
        Document document = Jsoup.parse("""
            <table id="searchResult">
              <tr class="header">
                <td><a>Ignored</a></td><td><a>Header</a></td><td>x</td>
                <td><a href="ignored"></a></td><td>x</td><td>1</td><td>2</td><td>x</td>
              </tr>
              <tr>
                <td><a>Video</a></td>
                <td><a>Rock &amp; Röll</a></td>
                <td>Today 10:30</td>
                <td>
                  <a href="magnet:?xt=urn:btih:ABC"></a>
                  <img alt="VIP"><span><img alt="Trusted"></span>
                </td>
                <td>1.00 GiB</td><td>123</td><td>45</td><td>alice</td>
              </tr>
              <tr><td>malformed</td></tr>
            </table>
            """);
        AtomicReference<URI> requestedUri = new AtomicReference<>();
        PreferenceService preferenceService = preferenceService(URI.create("https://piratebay.party"));
        PirateBayHtmlAPI api = new PirateBayHtmlAPI(preferenceService, (uri, addresses) -> {
            requestedUri.set(uri);
            return document;
        });

        List<TorrentEntry> entries = api.find(new TorrentQuery("Rock & Röll"));

        assertEquals(URI.create("https://piratebay.party/search/Rock%20&%20R%C3%B6ll"), requestedUri.get());
        assertEquals(1, entries.size());
        TorrentEntry entry = entries.getFirst();
        assertEquals("Video", entry.getCategory());
        assertEquals("Rock & Röll", entry.getName());
        assertEquals("Today 10:30", entry.getUploadedTime());
        assertEquals("magnet:?xt=urn:btih:ABC", entry.getMagnetLink());
        assertEquals("1.00 GiB", entry.getSize());
        assertEquals(123, entry.getNumberOfSeeders());
        assertEquals(45, entry.getNumberOfLeechers());
        assertEquals("alice", entry.getUploader());
        assertTrue(entry.isUploaderIsVIP());
        assertTrue(entry.isUploaderIsTrusted());
        verify(preferenceService).savePirateBayFrontendUrl(URI.create("https://piratebay.party"));
    }

    @Test
    void searchLeavesUploaderFlagsFalseWithoutIcons() {
        Document document = Jsoup.parse("""
            <table id="searchResult"><tr>
              <td><a>Audio</a></td><td><a>Name</a></td><td>Now</td>
              <td><a href="magnet:test"></a></td>
              <td>10 B</td><td>1</td><td>0</td><td>bob</td>
            </tr></table>
            """);

        TorrentEntry entry = new PirateBayHtmlAPI(
            preferenceService(URI.create("https://piratebay.party")),
            (uri, addresses) -> document)
            .find(new TorrentQuery("Name"))
            .getFirst();

        assertFalse(entry.isUploaderIsVIP());
        assertFalse(entry.isUploaderIsTrusted());
    }

    @Test
    void searchFallsBackAndPersistsSuccessfulFrontend() {
        URI firstFrontend = URI.create("https://1.1.1.1");
        URI secondFrontend = URI.create("https://8.8.8.8");
        PreferenceService preferenceService = preferenceService(firstFrontend, secondFrontend);
        AtomicInteger attempts = new AtomicInteger();
        PirateBayHtmlAPI api = new PirateBayHtmlAPI(preferenceService, (uri, addresses) -> {
            attempts.incrementAndGet();
            if (uri.getHost().equals(firstFrontend.getHost())) {
                throw new IOException("offline");
            }
            return Jsoup.parse("<table id=\"searchResult\"></table>");
        });

        assertTrue(api.find(new TorrentQuery("fallback")).isEmpty());
        assertEquals(2, attempts.get());
        verify(preferenceService).savePirateBayFrontendUrl(secondFrontend);
    }

    @Test
    void searchFallsBackWhenResponseIsNotASearchPage() {
        URI firstFrontend = URI.create("https://1.1.1.1");
        URI secondFrontend = URI.create("https://8.8.8.8");
        PreferenceService preferenceService = preferenceService(firstFrontend, secondFrontend);
        AtomicInteger attempts = new AtomicInteger();
        PirateBayHtmlAPI api = new PirateBayHtmlAPI(preferenceService, (uri, addresses) -> {
            attempts.incrementAndGet();
            return uri.getHost().equals(firstFrontend.getHost())
                ? Jsoup.parse("<html><p>Proxy landing page</p></html>")
                : Jsoup.parse("<table id=\"searchResult\"></table>");
        });

        assertTrue(api.find(new TorrentQuery("fallback")).isEmpty());
        assertEquals(2, attempts.get());
        verify(preferenceService).savePirateBayFrontendUrl(secondFrontend);
    }

    @Test
    void searchTreatsValidEmptyResultPageAsSuccess() {
        URI firstFrontend = URI.create("https://1.1.1.1");
        URI secondFrontend = URI.create("https://8.8.8.8");
        PreferenceService preferenceService = preferenceService(firstFrontend, secondFrontend);
        AtomicInteger attempts = new AtomicInteger();
        PirateBayHtmlAPI api = new PirateBayHtmlAPI(preferenceService, (uri, addresses) -> {
            attempts.incrementAndGet();
            return Jsoup.parse("<table id=\"searchResult\"><tr class=\"header\"></tr></table>");
        });

        assertTrue(api.find(new TorrentQuery("no matches")).isEmpty());
        assertEquals(1, attempts.get());
        verify(preferenceService).savePirateBayFrontendUrl(firstFrontend);
    }

    @Test
    void searchThrowsBadGatewayAfterAllFrontendsFail() {
        PreferenceService preferenceService = preferenceService(
            URI.create("https://1.1.1.1"),
            URI.create("https://8.8.8.8"));
        AtomicInteger attempts = new AtomicInteger();
        PirateBayHtmlAPI api = new PirateBayHtmlAPI(preferenceService, (uri, addresses) -> {
            attempts.incrementAndGet();
            throw new IOException("offline");
        });

        HttpServerErrorException exception = assertThrows(
            HttpServerErrorException.class,
            () -> api.find(new TorrentQuery("offline")));

        assertEquals(502, exception.getStatusCode().value());
        assertEquals(2, attempts.get());
    }

    private PreferenceService preferenceService(URI... frontendUrls) {
        PreferenceService preferenceService = mock(PreferenceService.class);
        when(preferenceService.loadPirateBayFrontendUrls()).thenReturn(List.of(frontendUrls));
        return preferenceService;
    }
}
