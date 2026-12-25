package ch.andreskonrad.torenta.recommendation.controller;

import ch.andreskonrad.torenta.recommendation.dto.RecommendationResultDto;
import ch.andreskonrad.torenta.recommendation.dto.TrendingRecommendationResultDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbMoviesOverviewDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbSeriesOverviewDto;
import ch.andreskonrad.torenta.recommendation.service.RecommendationService;
import ch.andreskonrad.torenta.tmdb.service.MissingTmdbKeyException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@ExtendWith(MockitoExtension.class)
class RecommendationControllerTest {

    @Mock
    private RecommendationService recommendationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new RecommendationController(recommendationService)).build();
    }

    @Test
    void get_withoutTrailingSlash_isRoutedCorrectly() throws Exception {
        // Regression test: the controller previously declared its base path with a trailing
        // slash (`/api/recommendation/`) while relying on a bare `@GetMapping` with no
        // sub-path, which only registers the trailing-slash variant on Spring Boot 3+ (strict
        // trailing-slash matching by default) and 404s for the exact path the frontend calls.
        when(recommendationService.getRecommendations(0)).thenReturn(new RecommendationResultDto(0, List.of(), List.of()));

        mockMvc.perform(get("/api/recommendation").param("days", "0"))
                .andExpect(status().isOk());
    }

    @Test
    void get_defaultsDaysToFourteen() throws Exception {
        when(recommendationService.getRecommendations(14)).thenReturn(new RecommendationResultDto(0, List.of(), List.of()));

        mockMvc.perform(get("/api/recommendation"))
                .andExpect(status().isOk());
    }

    @Test
    void get_returnsRecommendationResult() throws Exception {
        when(recommendationService.getRecommendations(3)).thenReturn(new RecommendationResultDto(
                5,
                List.of("Ambiguous Show"),
                List.of()));

        mockMvc.perform(get("/api/recommendation").param("days", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seriesConsidered").value(5))
                .andExpect(jsonPath("$.unresolvedSeriesNames[0]").value("Ambiguous Show"));
    }

    @Test
    void get_missingTmdbKey_returnsPreconditionFailed() throws Exception {
        when(recommendationService.getRecommendations(14))
                .thenThrow(new MissingTmdbKeyException("TmdbKey is null"));

        mockMvc.perform(get("/api/recommendation"))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void get_serviceFailureReturnsInternalServerError() throws Exception {
        when(recommendationService.getRecommendations(14)).thenThrow(new IllegalStateException("failure"));

        mockMvc.perform(get("/api/recommendation"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void trending_returnsMoviesAndSeries() throws Exception {
        TmdbMoviesOverviewDto movie = org.mockito.Mockito.mock(TmdbMoviesOverviewDto.class);
        TmdbSeriesOverviewDto series = org.mockito.Mockito.mock(TmdbSeriesOverviewDto.class);
        when(movie.getTitle()).thenReturn("Movie");
        when(series.getName()).thenReturn("Series");
        when(recommendationService.getWeeklyTrending())
                .thenReturn(new TrendingRecommendationResultDto(List.of(movie), List.of(series)));

        mockMvc.perform(get("/api/recommendation/trending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movies[0].title").value("Movie"))
                .andExpect(jsonPath("$.series[0].name").value("Series"));
    }

    @Test
    void trending_missingTmdbKey_returnsPreconditionFailed() throws Exception {
        when(recommendationService.getWeeklyTrending())
                .thenThrow(new MissingTmdbKeyException("TmdbKey is null"));

        mockMvc.perform(get("/api/recommendation/trending"))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void trending_serviceFailure_returnsInternalServerError() throws Exception {
        when(recommendationService.getWeeklyTrending()).thenThrow(new IllegalStateException("failure"));

        mockMvc.perform(get("/api/recommendation/trending"))
                .andExpect(status().isInternalServerError());
    }
}
