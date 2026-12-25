import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { UserPreference } from '../shared/dto/preference/UserPreference';
import { PreferencesComponent } from './preferences.component';

describe('PreferencesComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PreferencesComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  it('shows and saves a custom Pirate Bay frontend URL', async () => {
    const fixture = TestBed.createComponent(PreferencesComponent);
    fixture.detectChanges();

    const http = TestBed.inject(HttpTestingController);
    http.expectOne('api/preference').flush({
      downloadDirectoryPath: '/tmp',
      tmdbServiceKey: null,
      openAiApiKey: null,
      pirateBayFrontendUrl: 'https://piratebay.party',
      aiConciergeEnabled: false,
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const host = fixture.nativeElement as HTMLElement;
    const input = host.querySelector<HTMLInputElement>('input[name="pirateBayFrontendUrl"]');
    expect(input).not.toBeNull();
    expect(host.querySelector('input[name="openAiApiKey"]')).toBeNull();
    if (input == null) {
      throw new Error('Pirate Bay frontend URL input not found');
    }
    input.value = 'https://1.1.1.1';
    input.dispatchEvent(new Event('input'));
    host.querySelector<HTMLButtonElement>('mat-slide-toggle button[role="switch"]')?.click();
    fixture.detectChanges();
    expect(host.querySelector('input[name="openAiApiKey"]')).not.toBeNull();

    host.querySelector<HTMLButtonElement>('mat-card-actions button')?.click();

    const saveRequest = http.expectOne('api/preference');
    expect(saveRequest.request.method).toBe('POST');
    const requestBody = saveRequest.request.body as UserPreference;
    expect(requestBody.pirateBayFrontendUrl).toBe('https://1.1.1.1');
    expect(requestBody.aiConciergeEnabled).toBe(true);
    saveRequest.flush(null);
    http.verify();
  });
});
