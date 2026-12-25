import { ChangeDetectionStrategy, Component, effect, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NotificationService } from './notification.service';
import { NotificationType } from '../dto/notification/Notification';

@Component({
  selector: 'app-notifications',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '',
})
export class NotificationComponent {
  private readonly notificationService = inject(NotificationService);
  private readonly snackBar = inject(MatSnackBar);

  constructor() {
    effect(() => {
      const notification = this.notificationService.notification();
      if (notification == null) {
        return;
      }

      const isImportant =
        notification.type === NotificationType.ERROR ||
        notification.type === NotificationType.WARNING;
      const snackBarRef = this.snackBar.open(notification.content, notification.action?.label, {
        duration: isImportant ? 10000 : 5000,
        politeness: isImportant ? 'assertive' : 'polite',
        panelClass:
          notification.type === NotificationType.ERROR
            ? ['error-snackbar']
            : notification.type === NotificationType.WARNING
              ? ['warning-snackbar']
              : undefined,
      });
      if (notification.action) {
        snackBarRef.onAction().subscribe(() => notification.action?.onClick());
      }
    });
  }
}
