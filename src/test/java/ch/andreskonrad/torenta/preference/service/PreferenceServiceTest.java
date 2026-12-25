package ch.andreskonrad.torenta.preference.service;

import ch.andreskonrad.torenta.preference.dto.UserPreference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class PreferenceServiceTest {

    private static final String DEFAULT_PIRATE_BAY_FRONTEND_URL = "https://piratebay.party";

    @Mock
    private Preferences preferences;

    private PreferenceService preferenceService;

    @BeforeEach
    public void setUp() {
        preferenceService = spy(new PreferenceService());
        doReturn(preferences).when(preferenceService).getUserPreferenceRoot();
    }

    @Test
    public void saveDownloadDirectory_customFolder_stored() {
        UserPreference userPreferences = new UserPreference(
                "C:/", "tmdb-key", "openai-key", "https://1.1.1.1");
        when(preferences.get(eq("downloadDirectory"), anyString())).thenReturn("C:/");
        when(preferences.get(eq("tmdbServiceKey"), eq(null))).thenReturn("tmdb-key");
        when(preferences.get(eq("openAiApiKey"), eq(null))).thenReturn("openai-key");
        when(preferences.get(eq("pirateBayFrontendUrl"), eq(null))).thenReturn("https://1.1.1.1");

        preferenceService.save(userPreferences);

        UserPreference storedPreferences = preferenceService.loadPreferences();
        assertEquals(userPreferences, storedPreferences);
        verify(preferences).put("downloadDirectory", "C:/");
        verify(preferences).put("tmdbServiceKey", "tmdb-key");
        verify(preferences).put("openAiApiKey", "openai-key");
        verify(preferences).put("pirateBayFrontendUrl", "https://1.1.1.1");
    }

    @Test
    public void saveDownloadDirectory_null_notStored() {
        UserPreference oldPreferences = new UserPreference(
                "C:/old", "tmdb-old", "openai-old", "https://1.1.1.1");
        preferenceService.save(oldPreferences);

        UserPreference newPreferences = new UserPreference(null, null);
        preferenceService.save(newPreferences);
        when(preferences.get(eq("downloadDirectory"), anyString())).thenReturn("C:/old");
        when(preferences.get(eq("tmdbServiceKey"), eq(null))).thenReturn("tmdb-old");
        when(preferences.get(eq("openAiApiKey"), eq(null))).thenReturn("openai-old");
        when(preferences.get(eq("pirateBayFrontendUrl"), eq(null))).thenReturn("https://1.1.1.1");

        UserPreference storedPreferences = preferenceService.loadPreferences();
        assertEquals(oldPreferences, storedPreferences);
        verify(preferences, times(1)).put("downloadDirectory", "C:/old");
        verify(preferences, times(1)).put("tmdbServiceKey", "tmdb-old");
        verify(preferences, times(1)).put("openAiApiKey", "openai-old");
        verify(preferences, times(1)).put("pirateBayFrontendUrl", "https://1.1.1.1");
    }

    @Test
    public void loadPreferences_missingPirateBayFrontend_usesDefault() {
        UserPreference storedPreferences = preferenceService.loadPreferences();

        assertEquals(DEFAULT_PIRATE_BAY_FRONTEND_URL, storedPreferences.getPirateBayFrontendUrl());
        assertEquals(false, storedPreferences.isAiConciergeEnabled());
    }

    @Test
    public void saveAiConciergeEnabled_stored() {
        UserPreference userPreferences = new UserPreference(
                "C:/", "tmdb-key", "openai-key", "https://1.1.1.1", true);
        when(preferences.getBoolean("aiConciergeEnabled", false)).thenReturn(true);

        preferenceService.save(userPreferences);

        assertEquals(true, preferenceService.loadPreferences().isAiConciergeEnabled());
        verify(preferences).putBoolean("aiConciergeEnabled", true);
    }

    @Test
    public void loadPirateBayFrontendUrls_customFrontendComesBeforeDistinctDefaults() {
        when(preferences.get(eq("pirateBayFrontendUrl"), eq(null))).thenReturn("https://1.1.1.1");

        assertEquals(
                java.util.List.of(
                        java.net.URI.create("https://1.1.1.1"),
                        java.net.URI.create(DEFAULT_PIRATE_BAY_FRONTEND_URL),
                        java.net.URI.create("https://thepiratebay10.xyz")),
                preferenceService.loadPirateBayFrontendUrls());
    }

    @Test
    public void savePirateBayFrontendUrl_unchangedFrontend_notWrittenAgain() {
        when(preferences.get(eq("pirateBayFrontendUrl"), eq(null))).thenReturn("https://1.1.1.1");

        preferenceService.savePirateBayFrontendUrl(java.net.URI.create("https://1.1.1.1"));

        verify(preferences, never()).put("pirateBayFrontendUrl", "https://1.1.1.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com",
            "https://user@example.com",
            "https://example.com/path",
            "https://example.com?query=value",
            "https://example.com#fragment",
            "https://localhost",
            "https://127.0.0.1",
            "https://[fd00::1]",
            "https://169.254.1.1",
            "https://192.168.1.1"
    })
    public void save_unsafePirateBayFrontend_rejected(String frontendUrl) {
        UserPreference userPreferences = new UserPreference(
                "C:/", null, null, frontendUrl);

        assertThrows(IllegalArgumentException.class, () -> preferenceService.save(userPreferences));
    }

}
