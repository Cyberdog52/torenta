package ch.andreskonrad.torenta.preference.service;

import ch.andreskonrad.torenta.directory.service.DirectoryService;
import ch.andreskonrad.torenta.preference.dto.UserPreference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.prefs.Preferences;

@Service
public class PreferenceService {

    private static final Logger LOGGER = LoggerFactory.getLogger(PreferenceService.class);

    //do not change these keys
    //by changing the following static strings users may lose preferences
    private static final String PREFERENCE_NODE_NAME = "ch/andreskonrad/torenta/preference";
    private static final String PREFERENCE_DOWNLOAD_DIRECTORY = "downloadDirectory";
    private static final String PREFERENCE_TMDB_SERVICE_KEY = "tmdbServiceKey";
    private static final String PREFERENCE_OPENAI_API_KEY = "openAiApiKey";
    private static final String PREFERENCE_PIRATE_BAY_FRONTEND_URL = "pirateBayFrontendUrl";
    private static final String PREFERENCE_AI_CONCIERGE_ENABLED = "aiConciergeEnabled";
    private static final List<String> DEFAULT_PIRATE_BAY_FRONTEND_URLS = List.of(
            "https://piratebay.party",
            "https://thepiratebay10.xyz");

    private DirectoryService directoryService;

    public UserPreference loadPreferences() {
        Preferences userPreferenceRoot = getUserPreferenceRoot();

        String defaultDownloadDirectoryPath = Paths.get(System.getProperty("user.home"), "Downloads").toString();
        String downloadDirectoryPath = userPreferenceRoot.get(PREFERENCE_DOWNLOAD_DIRECTORY, defaultDownloadDirectoryPath);
        String tmdbServiceKey = userPreferenceRoot.get(PREFERENCE_TMDB_SERVICE_KEY, null);
        String openAiApiKey = userPreferenceRoot.get(PREFERENCE_OPENAI_API_KEY, null);
        String pirateBayFrontendUrl = loadPirateBayFrontendUrl(userPreferenceRoot);
        boolean aiConciergeEnabled = userPreferenceRoot.getBoolean(PREFERENCE_AI_CONCIERGE_ENABLED, false);

        return new UserPreference(
                downloadDirectoryPath,
                tmdbServiceKey,
                openAiApiKey,
                pirateBayFrontendUrl,
                aiConciergeEnabled);
    }

    public void setDirectoryService(DirectoryService directoryService) {
        this.directoryService = directoryService;
    }

    public void save(UserPreference preferences) {
        Preferences userPreferenceRoot = getUserPreferenceRoot();
        URI pirateBayFrontendUrl = preferences.getPirateBayFrontendUrl() == null
                ? null
                : validatePirateBayFrontendUrl(preferences.getPirateBayFrontendUrl());

        if (preferences.getDownloadDirectoryPath() != null) {
            userPreferenceRoot.put(PREFERENCE_DOWNLOAD_DIRECTORY, preferences.getDownloadDirectoryPath());
        }
        if (preferences.getTmdbServiceKey() != null) {
            userPreferenceRoot.put(PREFERENCE_TMDB_SERVICE_KEY, preferences.getTmdbServiceKey());
        } else {
            userPreferenceRoot.remove(PREFERENCE_TMDB_SERVICE_KEY);
        }
        if (preferences.getOpenAiApiKey() != null) {
            userPreferenceRoot.put(PREFERENCE_OPENAI_API_KEY, preferences.getOpenAiApiKey());
        }
        if (preferences.getPirateBayFrontendUrl() == null) {
            userPreferenceRoot.remove(PREFERENCE_PIRATE_BAY_FRONTEND_URL);
        } else {
            userPreferenceRoot.put(PREFERENCE_PIRATE_BAY_FRONTEND_URL, pirateBayFrontendUrl.toString());
        }
        userPreferenceRoot.putBoolean(PREFERENCE_AI_CONCIERGE_ENABLED, preferences.isAiConciergeEnabled());

        if (this.directoryService != null) {
            this.directoryService.setup();
        }
    }

    public List<URI> loadPirateBayFrontendUrls() {
        LinkedHashSet<URI> frontendUrls = new LinkedHashSet<>();
        String storedUrl = getUserPreferenceRoot().get(PREFERENCE_PIRATE_BAY_FRONTEND_URL, null);
        if (storedUrl != null) {
            try {
                frontendUrls.add(validatePirateBayFrontendUrl(storedUrl));
            } catch (IllegalArgumentException exception) {
                LOGGER.warn("Ignoring invalid stored Pirate Bay frontend URL: {}", exception.getMessage());
            }
        }
        DEFAULT_PIRATE_BAY_FRONTEND_URLS.stream()
                .map(URI::create)
                .forEach(frontendUrls::add);
        return new ArrayList<>(frontendUrls);
    }

    public void savePirateBayFrontendUrl(URI frontendUrl) {
        URI validatedUrl = validatePirateBayFrontendUrl(frontendUrl.toString());
        Preferences preferences = getUserPreferenceRoot();
        String storedUrl = preferences.get(PREFERENCE_PIRATE_BAY_FRONTEND_URL, null);
        if (!validatedUrl.toString().equals(storedUrl)) {
            preferences.put(PREFERENCE_PIRATE_BAY_FRONTEND_URL, validatedUrl.toString());
        }
    }

    public InetAddress[] resolvePirateBayFrontendAddresses(URI frontendUrl) {
        URI validatedUrl = validatePirateBayFrontendOrigin(frontendUrl.toString());
        return resolvePublicAddresses(validatedUrl.getHost());
    }

    private String loadPirateBayFrontendUrl(Preferences preferences) {
        String storedUrl = preferences.get(PREFERENCE_PIRATE_BAY_FRONTEND_URL, null);
        if (storedUrl == null) {
            return DEFAULT_PIRATE_BAY_FRONTEND_URLS.getFirst();
        }
        try {
            return validatePirateBayFrontendUrl(storedUrl).toString();
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("Removing invalid stored Pirate Bay frontend URL: {}", exception.getMessage());
            preferences.remove(PREFERENCE_PIRATE_BAY_FRONTEND_URL);
            return DEFAULT_PIRATE_BAY_FRONTEND_URLS.getFirst();
        }
    }

    private URI validatePirateBayFrontendUrl(String value) {
        URI uri = validatePirateBayFrontendOrigin(value);
        resolvePublicAddresses(uri.getHost());
        return uri;
    }

    private URI validatePirateBayFrontendOrigin(String value) {
        URI uri;
        try {
            uri = new URI(value.trim());
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Pirate Bay frontend URL is malformed", exception);
        }

        String host = uri.getHost();
        String path = uri.getPath();
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || host == null
                || uri.getUserInfo() != null
                || (path != null && !path.isEmpty() && !"/".equals(path))
                || uri.getQuery() != null
                || uri.getFragment() != null
                || uri.getPort() == 0
                || uri.getPort() > 65535) {
            throw new IllegalArgumentException("Pirate Bay frontend URL must be an HTTPS origin");
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(normalizedHost) || normalizedHost.endsWith(".localhost")) {
            throw new IllegalArgumentException("Pirate Bay frontend URL must use a public host");
        }

        try {
            return new URI("https", null, normalizedHost, uri.getPort(), null, null, null);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Pirate Bay frontend URL is malformed", exception);
        }
    }

    private InetAddress[] resolvePublicAddresses(String host) {
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (address.isAnyLocalAddress()
                        || address.isLoopbackAddress()
                        || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress()
                        || address.isMulticastAddress()
                        || isUniqueLocalAddress(address)) {
                    throw new IllegalArgumentException("Pirate Bay frontend URL must resolve to a public host");
                }
            }
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("Pirate Bay frontend URL host could not be resolved", exception);
        }
        return addresses;
    }

    private boolean isUniqueLocalAddress(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc;
    }

    protected Preferences getUserPreferenceRoot() {
        return Preferences.userRoot().node(PREFERENCE_NODE_NAME);
    }
}
