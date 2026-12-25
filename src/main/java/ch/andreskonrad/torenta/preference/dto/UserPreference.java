package ch.andreskonrad.torenta.preference.dto;

import java.util.Objects;

public class UserPreference {

    private String downloadDirectoryPath;
    private String tmdbServiceKey;
    private String openAiApiKey;
    private String pirateBayFrontendUrl;
    private boolean aiConciergeEnabled;

    //used for jackson
    public UserPreference() {
    }

    public UserPreference(String downloadDirectoryPath, String tmdbServiceKey) {
        this(downloadDirectoryPath, tmdbServiceKey, null);
    }

    public UserPreference(String downloadDirectoryPath, String tmdbServiceKey, String openAiApiKey) {
        this(downloadDirectoryPath, tmdbServiceKey, openAiApiKey, null);
    }

    public UserPreference(
            String downloadDirectoryPath,
            String tmdbServiceKey,
            String openAiApiKey,
            String pirateBayFrontendUrl) {
        this(downloadDirectoryPath, tmdbServiceKey, openAiApiKey, pirateBayFrontendUrl, false);
    }

    public UserPreference(
            String downloadDirectoryPath,
            String tmdbServiceKey,
            String openAiApiKey,
            String pirateBayFrontendUrl,
            boolean aiConciergeEnabled) {
        this.downloadDirectoryPath = downloadDirectoryPath;
        this.tmdbServiceKey = tmdbServiceKey;
        this.openAiApiKey = openAiApiKey;
        this.pirateBayFrontendUrl = pirateBayFrontendUrl;
        this.aiConciergeEnabled = aiConciergeEnabled;
    }

    public String getDownloadDirectoryPath() {
        return downloadDirectoryPath;
    }

    public String getTmdbServiceKey() {
        return tmdbServiceKey;
    }

    public String getOpenAiApiKey() {
        return openAiApiKey;
    }

    public String getPirateBayFrontendUrl() {
        return pirateBayFrontendUrl;
    }

    public boolean isAiConciergeEnabled() {
        return aiConciergeEnabled;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        UserPreference that = (UserPreference) o;
        return Objects.equals(downloadDirectoryPath, that.downloadDirectoryPath)
                && Objects.equals(tmdbServiceKey, that.tmdbServiceKey)
                && Objects.equals(openAiApiKey, that.openAiApiKey)
                && Objects.equals(pirateBayFrontendUrl, that.pirateBayFrontendUrl)
                && aiConciergeEnabled == that.aiConciergeEnabled;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                downloadDirectoryPath,
                tmdbServiceKey,
                openAiApiKey,
                pirateBayFrontendUrl,
                aiConciergeEnabled);
    }
}
