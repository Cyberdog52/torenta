import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { RecommendationService, DEFAULT_RECOMMENDATION_DAYS } from './recommendation.service';
import { SeriesTorrentsComponent } from './series-torrents/series-torrents.component';
import { TrendingDownloadsDialogComponent } from './trending-downloads/trending-downloads-dialog.component';
import { safeValue } from '../shared/resource';
import { backdropUrl, posterUrl } from '../shared/tmdb-images';
import { NotificationService } from '../shared/notification/notification.service';
import { NotificationType } from '../shared/dto/notification/Notification';

const TMDB_KEY_ERROR_MESSAGE = 'Set your TMDB service key in Preferences to start using Torenta.';

@Component({
  selector: 'app-recommendation',
  imports: [
    RouterLink,
    MatCardModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    SeriesTorrentsComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './recommendation.component.scss',
  templateUrl: './recommendation.component.html',
})
export class RecommendationComponent {
  private readonly recommendationService = inject(RecommendationService);
  private readonly notificationService = inject(NotificationService);
  private readonly dialog = inject(MatDialog);

  /**
   * How far back (in days) a series folder must have been touched to still
   * be considered for recommendations, keeping the scan fast for large
   * libraries. `0` means "no filter": scan the whole library.
   */
  protected readonly days = signal(DEFAULT_RECOMMENDATION_DAYS);

  private readonly recommendationsResource = this.recommendationService.recommendationsResource(
    this.days,
  );
  private readonly trendingResource = this.recommendationService.trendingResource();

  protected readonly result = computed(() => safeValue(this.recommendationsResource));

  protected readonly recommendations = computed(() => this.result()?.recommendations ?? []);

  protected readonly seriesConsidered = computed(() => this.result()?.seriesConsidered ?? 0);

  protected readonly unresolvedSeriesNames = computed(
    () => this.result()?.unresolvedSeriesNames ?? [],
  );
  protected readonly trending = computed(() => safeValue(this.trendingResource));
  protected readonly trendingMovies = computed(() => this.trending()?.movies ?? []);
  protected readonly trendingSeries = computed(() => this.trending()?.series ?? []);
  protected readonly trendingLoading = this.trendingResource.isLoading;

  protected readonly backdropUrl = backdropUrl;
  protected readonly posterUrl = posterUrl;

  constructor() {
    effect(() => {
      const err = this.recommendationsResource.error();
      if (!err) {
        return;
      }
      if (err instanceof HttpErrorResponse && err.status === 412) {
        this.notificationService.notify({
          content: TMDB_KEY_ERROR_MESSAGE,
          type: NotificationType.ERROR,
        });
        return;
      }
      this.notificationService.notify({
        content: 'Recommendations could not be loaded.',
        // Shown as a toast: recommendations are a convenience feature, not
        // critical enough to warrant the persistent error banner.
        type: NotificationType.INFO,
      });
    });
    effect(() => {
      const err = this.trendingResource.error();
      if (!err || (err instanceof HttpErrorResponse && err.status === 412)) {
        return;
      }
      this.notificationService.notify({
        content: 'Weekly trending titles could not be loaded.',
        type: NotificationType.INFO,
      });
    });
  }

  protected setDays(input: HTMLInputElement): void {
    const value = Number(input.value);
    if (Number.isFinite(value) && value >= 0) {
      this.days.set(Math.trunc(value));
    }
  }

  protected openDownloads(kind: 'movie' | 'series', id: number, title: string): void {
    this.dialog.open(TrendingDownloadsDialogComponent, {
      data: { kind, id, title },
      width: '1100px',
      maxWidth: '96vw',
      maxHeight: '90vh',
    });
  }
}
