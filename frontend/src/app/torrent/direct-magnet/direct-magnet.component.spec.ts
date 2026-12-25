import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { DirectMagnetComponent } from './direct-magnet.component';
import { NotificationService } from '../../shared/notification/notification.service';
import { NotificationType } from '../../shared/dto/notification/Notification';

function formElements(fixture: ComponentFixture<DirectMagnetComponent>) {
  const root = fixture.nativeElement as HTMLElement;
  const input = root.querySelector<HTMLInputElement>('input[name="magnetLink"]');
  const button = root.querySelector<HTMLButtonElement>('button[type="submit"]');
  if (input == null || button == null) {
    throw new Error('Direct magnet form was not rendered');
  }
  return { input, button };
}

describe('DirectMagnetComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DirectMagnetComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  it('posts a trimmed link, blocks duplicate submission, and clears the input on success', () => {
    const fixture = TestBed.createComponent(DirectMagnetComponent);
    fixture.detectChanges();
    const { input, button } = formElements(fixture);
    input.value = '  magnet:?xt=urn:btih:0123456789012345678901234567890123456789&dn=Example  ';

    button.click();
    fixture.detectChanges();

    expect(button.disabled).toBe(true);
    expect(button.textContent).toContain('Starting');
    button.click();
    const http = TestBed.inject(HttpTestingController);
    const request = http.expectOne('api/bittorrent/magnet');
    expect(request.request.body).toEqual({
      magnetLink: 'magnet:?xt=urn:btih:0123456789012345678901234567890123456789&dn=Example',
    });
    request.flush(null);
    fixture.detectChanges();

    expect(input.value).toBe('');
    expect(button.disabled).toBe(false);
    expect(TestBed.inject(NotificationService).notification()?.type).toBe(NotificationType.INFO);
    http.verify();
  });

  it('restores the form and reports an invalid magnet response', () => {
    const fixture = TestBed.createComponent(DirectMagnetComponent);
    fixture.detectChanges();
    const { input, button } = formElements(fixture);
    input.value = 'not-a-magnet';

    button.click();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('api/bittorrent/magnet').flush(null, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(input.value).toBe('not-a-magnet');
    expect(button.disabled).toBe(false);
    expect(TestBed.inject(NotificationService).notification()?.type).toBe(NotificationType.ERROR);
    http.verify();
  });
});
