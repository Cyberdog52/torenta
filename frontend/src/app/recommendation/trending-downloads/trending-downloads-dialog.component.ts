import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import {
  MAT_DIALOG_DATA,
  MatDialogActions,
  MatDialogClose,
  MatDialogContent,
  MatDialogTitle,
} from '@angular/material/dialog';
import { TrendingDownloadsComponent } from './trending-downloads.component';

export interface TrendingDownloadsDialogData {
  kind: 'movie' | 'series';
  id: number;
  title: string;
}

@Component({
  selector: 'app-trending-downloads-dialog',
  imports: [
    MatButtonModule,
    MatDialogActions,
    MatDialogClose,
    MatDialogContent,
    MatDialogTitle,
    TrendingDownloadsComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2 mat-dialog-title>Downloads for {{ data.title }}</h2>
    <mat-dialog-content>
      <app-trending-downloads [kind]="data.kind" [id]="data.id" [title]="data.title" />
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button matButton type="button" mat-dialog-close>Close</button>
    </mat-dialog-actions>
  `,
  styles: `
    mat-dialog-content {
      min-height: 180px;
    }
  `,
})
export class TrendingDownloadsDialogComponent {
  protected readonly data = inject<TrendingDownloadsDialogData>(MAT_DIALOG_DATA);
}
