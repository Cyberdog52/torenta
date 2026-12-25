import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subject } from 'rxjs';
import { Notification, NotificationType } from '../dto/notification/Notification';
import { NotificationComponent } from './notification.component';
import { NotificationService } from './notification.service';

describe('NotificationComponent', () => {
  const notification = signal<Notification | null>(null);
  const action = new Subject<void>();
  const open = vi.fn(() => ({ onAction: () => action.asObservable() }));

  beforeEach(async () => {
    notification.set(null);
    open.mockClear();
    await TestBed.configureTestingModule({
      imports: [NotificationComponent],
      providers: [
        { provide: NotificationService, useValue: { notification: notification.asReadonly() } },
        { provide: MatSnackBar, useValue: { open } },
      ],
    }).compileComponents();
  });

  it('shows errors as auto-dismissing assertive snackbars', () => {
    const fixture = TestBed.createComponent(NotificationComponent);
    fixture.detectChanges();

    notification.set({
      type: NotificationType.ERROR,
      content: 'Backend unavailable',
    });
    fixture.detectChanges();

    expect(open).toHaveBeenCalledWith('Backend unavailable', undefined, {
      duration: 10000,
      politeness: 'assertive',
      panelClass: ['error-snackbar'],
    });
  });

  it('runs snackbar notification actions', () => {
    const onClick = vi.fn();
    const fixture = TestBed.createComponent(NotificationComponent);
    fixture.detectChanges();

    notification.set({
      type: NotificationType.INFO,
      content: 'Download started',
      action: { label: 'Open', onClick },
    });
    fixture.detectChanges();
    action.next();

    expect(onClick).toHaveBeenCalledOnce();
  });
});
