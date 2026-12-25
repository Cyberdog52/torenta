import { TmdbMovieOverviewDto } from '../tmdb/TmdbMovieOverviewDto';
import { TmdbSeriesOverviewDto } from '../tmdb/TmdbSeriesOverviewDto';

export interface TrendingRecommendationResult {
  movies: TmdbMovieOverviewDto[];
  series: TmdbSeriesOverviewDto[];
}
