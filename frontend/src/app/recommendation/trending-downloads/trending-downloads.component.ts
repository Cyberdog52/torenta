import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { SearchService } from '../../search/search.service';
import { TorrentSuggestionsComponent } from '../../torrent/torrent-suggestions/torrent-suggestions.component';
import { dropFranchisePrefix } from '../../shared/dto/torrent/DownloadRequestDto';

@Component({
  selector: 'app-trending-downloads',
  imports: [MatProgressSpinnerModule, TorrentSuggestionsComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './trending-downloads.component.scss',
  templateUrl: './trending-downloads.component.html',
})
export class TrendingDownloadsComponent {
  private readonly searchService = inject(SearchService);

  readonly kind = input.required<'movie' | 'series'>();
  readonly id = input.required<number>();
  readonly title = input.required<string>();

  private readonly movieId = computed(() => (this.kind() === 'movie' ? this.id() : undefined));
  private readonly seriesId = computed(() => (this.kind() === 'series' ? this.id() : undefined));

  protected readonly movie = this.searchService.movieDetailResource(this.movieId);
  protected readonly series = this.searchService.seriesDetailResource(this.seriesId);
  protected readonly packQuery = computed(() => `${dropFranchisePrefix(this.title())} complete`);
}
