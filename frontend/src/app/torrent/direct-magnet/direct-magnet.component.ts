import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { TorrentService } from '../torrent.service';
import { NotificationService } from '../../shared/notification/notification.service';
import { NotificationType } from '../../shared/dto/notification/Notification';

@Component({
  selector: 'app-direct-magnet',
  imports: [
    FormsModule,
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './direct-magnet.component.scss',
  templateUrl: './direct-magnet.component.html',
})
export class DirectMagnetComponent {
  private readonly torrentService = inject(TorrentService);
  private readonly notificationService = inject(NotificationService);
  private readonly router = inject(Router);

  protected readonly pending = signal(false);

  protected startDownload(input: HTMLInputElement): void {
    const magnetLink = input.value.trim();
    if (!magnetLink) {
      this.notificationService.notify({
        content: 'Enter a magnet link.',
        type: NotificationType.ERROR,
      });
      input.focus();
      return;
    }
    if (this.pending()) {
      return;
    }

    this.pending.set(true);
    this.torrentService.startMagnet(magnetLink).subscribe({
      next: () => {
        this.pending.set(false);
        input.value = '';
        this.notificationService.notify({
          content: 'Started downloading the magnet link to the media folder.',
          type: NotificationType.INFO,
          action: {
            label: 'Go to Downloads',
            onClick: () => void this.router.navigate(['/downloads']),
          },
        });
      },
      error: () => {
        this.pending.set(false);
        this.notificationService.notify({
          content: 'Could not start the magnet download. Check that the link is valid.',
          type: NotificationType.ERROR,
        });
      },
    });
  }
}
