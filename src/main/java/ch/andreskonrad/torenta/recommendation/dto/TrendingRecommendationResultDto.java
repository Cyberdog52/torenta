package ch.andreskonrad.torenta.recommendation.dto;

import ch.andreskonrad.torenta.tmdb.dto.TmdbMoviesOverviewDto;
import ch.andreskonrad.torenta.tmdb.dto.TmdbSeriesOverviewDto;

import java.util.List;

public class TrendingRecommendationResultDto {

    private final List<TmdbMoviesOverviewDto> movies;
    private final List<TmdbSeriesOverviewDto> series;

    public TrendingRecommendationResultDto(
            List<TmdbMoviesOverviewDto> movies,
            List<TmdbSeriesOverviewDto> series
    ) {
        this.movies = movies;
        this.series = series;
    }

    public List<TmdbMoviesOverviewDto> getMovies() {
        return movies;
    }

    public List<TmdbSeriesOverviewDto> getSeries() {
        return series;
    }
}
