package ch.andreskonrad.torenta.recommendation.service;

import ch.andreskonrad.torenta.CustomCacheConfig;
import ch.andreskonrad.torenta.concierge.dto.AiMediaType;
import ch.andreskonrad.torenta.directory.service.DirectoryService;
import ch.andreskonrad.torenta.library.dto.AirStatus;
import ch.andreskonrad.torenta.library.dto.DownloadStatus;
import ch.andreskonrad.torenta.library.dto.Episode;
import ch.andreskonrad.torenta.library.dto.Season;
import ch.andreskonrad.torenta.library.dto.Series;
import ch.andreskonrad.torenta.library.service.LibraryService;
import ch.andreskonrad.torenta.recommendation.dto.RecommendationResultDto;
import ch.andreskonrad.torenta.recommendation.dto.RecommendedEpisodeDto;
import ch.andreskonrad.torenta.recommendation.dto.SeriesRecommendationDto;
import ch.andreskonrad.torenta.recommendation.dto.TrendingRecommendationResultDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbEpisodeDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbCandidateFacet;
import ch.andreskonrad.torenta.tmdb.dto.TmdbCandidateFactsDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbMoviesSearchResultDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbMoviesOverviewDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbSeriesSearchResultDto;
import ch.andreskonrad.torenta.tmdb.service.MissingTmdbKeyException;
import ch.andreskonrad.torenta.tmdb.service.TmdbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@CacheConfig(cacheNames = { CustomCacheConfig.RECOMMENDATION_CACHE_NAME })
public class RecommendationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RecommendationService.class);

    public static final int DEFAULT_DAYS_BACK = 14;
    private static final int RECOMMENDED_EPISODE_COUNT = 3;
    private static final int TRENDING_MEDIA_COUNT = 10;
    private static final Set<Integer> HOME_RELEASE_TYPES = Set.of(4, 5, 6);

    private final DirectoryService directoryService;
    private final LibraryService libraryService;
    private final TmdbService tmdbService;

    @Autowired
    public RecommendationService(DirectoryService directoryService, LibraryService libraryService, TmdbService tmdbService) {
        this.directoryService = directoryService;
        this.libraryService = libraryService;
        this.tmdbService = tmdbService;
    }

    /**
     * @param daysBack only consider series folders modified within this many days, to keep the
     *                 scan fast for large libraries. {@code 0} or a negative value means "no
     *                 filter": scan every series regardless of when it was last touched. This
     *                 matters because a series can be genuinely incomplete but untouched for a
     *                 long time (e.g. a show downloaded years ago that was never finished), which
     *                 a recency filter would otherwise hide from the very feature meant to
     *                 surface it.
     */
    @Cacheable
    public RecommendationResultDto getRecommendations(int daysBack) {
        List<String> seriesNames = daysBack <= 0
                ? directoryService.getAllSeriesNames()
                : directoryService.getSeriesNamesModifiedWithin(Duration.ofDays(daysBack));

        List<SeriesRecommendationDto> recommendations = new ArrayList<>();
        List<String> unresolvedSeriesNames = new ArrayList<>();
        for (String seriesName : seriesNames) {
            Series series;
            try {
                series = libraryService.getSeriesInLibrary(seriesName);
            } catch (MissingTmdbKeyException e) {
                // Systemic configuration problem, not a per-series match failure: let it
                // propagate so the controller can report it distinctly instead of masking it
                // as "this folder couldn't be matched to a TMDB show".
                throw e;
            } catch (Exception e) {
                LOGGER.warn("Could not resolve series in library for recommendations: {}", seriesName, e);
                unresolvedSeriesNames.add(seriesName);
                continue;
            }

            if (series == null) {
                // Folder exists but isn't recognized as a downloaded series (e.g. it couldn't be
                // matched to a TMDB show, or hasn't finished being scanned yet).
                unresolvedSeriesNames.add(seriesName);
                continue;
            }

            List<RecommendedEpisodeDto> missingEpisodes = getMissingAiredEpisodes(series);
            if (!missingEpisodes.isEmpty()) {
                recommendations.add(new SeriesRecommendationDto(
                        seriesName,
                        series.getSeriesDetail().getId(),
                        series.getSeriesDetail().getPoster_path(),
                        missingEpisodes,
                        series.getSeriesDetail()));
            }
        }

        recommendations.sort(Comparator.comparing(SeriesRecommendationDto::getSeriesName, String.CASE_INSENSITIVE_ORDER));
        unresolvedSeriesNames.sort(String.CASE_INSENSITIVE_ORDER);
        return new RecommendationResultDto(seriesNames.size(), unresolvedSeriesNames, recommendations);
    }

    public TrendingRecommendationResultDto getWeeklyTrending() {
        TmdbMoviesSearchResultDto movies = tmdbService.getWeeklyTrendingMovies();
        TmdbSeriesSearchResultDto series = tmdbService.getWeeklyTrendingSeries();
        if (movies == null || movies.getResults() == null || series == null || series.getResults() == null) {
            throw new IllegalStateException("TMDB weekly trending response was incomplete");
        }
        return new TrendingRecommendationResultDto(
                movies.getResults().stream()
                        .filter(Objects::nonNull)
                        .filter(movie -> !directoryService.hasMovie(
                                movie.getTitle(),
                                releaseYear(movie.getRelease_date())
                        ))
                        .filter(this::hasHomeRelease)
                        .limit(TRENDING_MEDIA_COUNT)
                        .toList(),
                series.getResults().stream()
                        .filter(Objects::nonNull)
                        .filter(result -> !directoryService.hasSeries(result.getName()))
                        .filter(result -> hasBeenReleased(result.getFirst_air_date()))
                        .limit(TRENDING_MEDIA_COUNT)
                        .toList()
        );
    }

    private boolean hasHomeRelease(TmdbMoviesOverviewDto movie) {
        if (movie == null) {
            return false;
        }
        TmdbCandidateFactsDto facts = tmdbService.getCandidateFacts(
                AiMediaType.MOVIE,
                movie.getId(),
                Set.of(TmdbCandidateFacet.CERTIFICATIONS_MOVIE)
        );
        if (facts == null || facts.getRelease_dates() == null || facts.getRelease_dates().getResults() == null) {
            return false;
        }
        return facts.getRelease_dates().getResults().stream()
                .filter(Objects::nonNull)
                .flatMap(country -> {
                    List<TmdbCandidateFactsDto.ReleaseDate> releaseDates = country.getRelease_dates();
                    return releaseDates == null ? java.util.stream.Stream.empty() : releaseDates.stream();
                })
                .filter(Objects::nonNull)
                .anyMatch(release -> HOME_RELEASE_TYPES.contains(release.getType())
                        && hasBeenReleased(release.getRelease_date()));
    }

    private boolean hasBeenReleased(String date) {
        if (date == null || date.isBlank()) {
            return false;
        }
        try {
            String localDate = date.length() >= 10 ? date.substring(0, 10) : date;
            return !LocalDate.parse(localDate).isAfter(LocalDate.now());
        } catch (DateTimeParseException exception) {
            LOGGER.warn("Ignoring invalid TMDB release date: {}", date);
            return false;
        }
    }

    private Integer releaseYear(String date) {
        if (date == null || date.isBlank()) {
            return null;
        }
        try {
            String localDate = date.length() >= 10 ? date.substring(0, 10) : date;
            return LocalDate.parse(localDate).getYear();
        } catch (DateTimeParseException exception) {
            LOGGER.warn("Ignoring invalid TMDB movie release date: {}", date);
            return null;
        }
    }

    private List<RecommendedEpisodeDto> getMissingAiredEpisodes(Series series) {
        List<RecommendedEpisodeDto> missingEpisodes = series.getSeasonList().stream()
                .sorted(Comparator.comparingInt(Season::getSeasonNumber))
                .flatMap(season -> season.getEpisodeList().stream())
                .filter(episode -> episode.getAirStatus() == AirStatus.AIRED
                        && episode.getDownloadStatus() == DownloadStatus.NOT_DOWNLOADED)
                .limit(RECOMMENDED_EPISODE_COUNT)
                .map(this::toRecommendedEpisodeDto)
                .collect(Collectors.toCollection(ArrayList::new));

        if (missingEpisodes.size() < RECOMMENDED_EPISODE_COUNT) {
            missingEpisodes.addAll(getMissingEpisodesFromNextUnstartedSeason(series, RECOMMENDED_EPISODE_COUNT - missingEpisodes.size()));
        }

        return missingEpisodes;
    }

    /**
     * A season that has aired but was never downloaded at all has no local folder, so
     * {@link LibraryService} never picks it up. Look at the season right after the last
     * known local season and recommend its aired episodes too, so a series isn't dropped
     * from recommendations just because the next season was never started.
     */
    private List<RecommendedEpisodeDto> getMissingEpisodesFromNextUnstartedSeason(Series series, int remainingCount) {
        int lastLocalSeasonNumber = series.getSeasonDirectoriesBySeasonNumber().keySet().stream()
                .mapToInt(Integer::intValue)
                .max()
                .orElse(-1);
        int nextSeasonNumber = lastLocalSeasonNumber + 1;

        boolean nextSeasonExistsOnTmdb = series.getSeriesDetail().getSeasons() != null
                && series.getSeriesDetail().getSeasons().stream()
                        .anyMatch(season -> season.getSeason_number() == nextSeasonNumber);
        if (nextSeasonNumber <= 0 || !nextSeasonExistsOnTmdb) {
            return List.of();
        }

        TmdbEpisodeDto[] episodes = tmdbService.getEpisodes(series.getSeriesDetail().getId(), nextSeasonNumber);
        if (episodes == null) {
            return List.of();
        }

        List<RecommendedEpisodeDto> result = new ArrayList<>();
        for (TmdbEpisodeDto episode : episodes) {
            if (result.size() >= remainingCount) {
                break;
            }
            if (hasAired(episode)) {
                result.add(toRecommendedEpisodeDto(episode));
            }
        }
        return result;
    }

    private boolean hasAired(TmdbEpisodeDto episode) {
        if (episode == null || episode.getAir_date() == null) {
            return false;
        }
        return !LocalDate.parse(episode.getAir_date()).isAfter(LocalDate.now());
    }

    private RecommendedEpisodeDto toRecommendedEpisodeDto(Episode episode) {
        return toRecommendedEpisodeDto(episode.getTmdbEpisodeDto());
    }

    private RecommendedEpisodeDto toRecommendedEpisodeDto(TmdbEpisodeDto tmdbEpisodeDto) {
        return new RecommendedEpisodeDto(
                tmdbEpisodeDto.getSeason_number(),
                tmdbEpisodeDto.getEpisode_number(),
                episodeString(tmdbEpisodeDto.getSeason_number(), tmdbEpisodeDto.getEpisode_number()),
                tmdbEpisodeDto.getName(),
                tmdbEpisodeDto.getAir_date(),
                tmdbEpisodeDto.getStill_path(),
                tmdbEpisodeDto);
    }

    private String episodeString(int seasonNumber, int episodeNumber) {
        StringBuilder s = new StringBuilder().append("S");
        if (seasonNumber < 10) s.append(0);
        s.append(seasonNumber);
        s.append("E");
        if (episodeNumber < 10) s.append(0);
        s.append(episodeNumber);
        return s.toString();
    }
}
