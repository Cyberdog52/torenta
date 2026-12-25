package ch.andreskonrad.torenta.torrent.api;

import org.apache.http.client.utils.URIBuilder;

import java.net.URI;

public class TorrentQuery {

    private String searchString;

    
    public TorrentQuery(String term) {
    	this.searchString = term;
    }

    public URI getPirateBayFrontendSearchURI(URI frontendUrl) {
        try {
            URIBuilder b = new URIBuilder(frontendUrl);
            b.setPathSegments("search", searchString.replace("'", ""));
            return b.build();
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not build Pirate Bay search URL", e);
        }
    }
}
