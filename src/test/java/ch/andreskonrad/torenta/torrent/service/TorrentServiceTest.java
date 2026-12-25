package ch.andreskonrad.torenta.torrent.service;

import ch.andreskonrad.torenta.torrent.api.PirateBayHtmlAPI;
import ch.andreskonrad.torenta.torrent.api.TorrentProvider;
import ch.andreskonrad.torenta.torrent.api.TorrentQuery;
import ch.andreskonrad.torenta.torrent.dto.TorrentEntry;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TorrentServiceTest {

    @Test
    void searchDelegatesConstructedQueryToProvider() throws Exception {
        TorrentEntry expected = new TorrentEntry();
        AtomicReference<TorrentQuery> query = new AtomicReference<>();
        TorrentService service = new TorrentService(request -> {
            query.set(request);
            return List.of(expected);
        });

        List<TorrentEntry> result = service.search("Film & More");

        assertEquals(
                "https://piratebay.party/search/Film%20&%20More",
                query.get().getPirateBayFrontendSearchURI(
                        java.net.URI.create("https://piratebay.party")).toASCIIString());
        assertEquals(List.of(expected), result);
    }

    @Test
    void searchPropagatesProviderFailure() {
        TorrentSearchException failure = new TorrentSearchException("failed");
        TorrentService service = new TorrentService(query -> {
            throw failure;
        });

        assertSame(failure, assertThrows(TorrentSearchException.class, () -> service.search("query")));
    }

    @Test
    void springWiringExposesHtmlProvider() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(
                    ch.andreskonrad.torenta.preference.service.PreferenceService.class,
                    () -> org.mockito.Mockito.mock(
                            ch.andreskonrad.torenta.preference.service.PreferenceService.class));
            context.register(PirateBayHtmlAPI.class, TorrentService.class);
            context.refresh();

            TorrentProvider provider = context.getBean(TorrentProvider.class);
            assertInstanceOf(PirateBayHtmlAPI.class, provider);
            assertTrue(context.containsBeanDefinition("torrentService"));
        }
    }
}
