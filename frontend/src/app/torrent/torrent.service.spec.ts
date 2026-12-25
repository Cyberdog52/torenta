import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TorrentService } from './torrent.service';
import { NotificationService } from '../shared/notification/notification.service';

describe('TorrentService lifecycle actions', () => {
  let service: TorrentService;
  let http: HttpTestingController;
  let notify: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    notify = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: NotificationService, useValue: { notify } },
      ],
    });
    service = TestBed.inject(TorrentService);
    http = TestBed.inject(HttpTestingController);
  });

  it.each([
    ['pauseTorrent', 'POST', 'api/bittorrent/download-id/pause'],
    ['restartTorrent', 'POST', 'api/bittorrent/download-id/restart'],
    ['stopAndDeleteTorrent', 'DELETE', 'api/bittorrent/download-id'],
    ['removeTorrentTile', 'DELETE', 'api/bittorrent/download-id/tile'],
  ] as const)('sends %s to the lifecycle endpoint', (method, verb, url) => {
    service[method]('download-id').subscribe();

    const request = http.expectOne(url);
    expect(request.request.method).toBe(verb);
    request.flush(null);
  });

  it('posts a direct magnet request to its dedicated endpoint', () => {
    service.startMagnet('magnet:?xt=urn:btih:abc').subscribe();

    const request = http.expectOne('api/bittorrent/magnet');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ magnetLink: 'magnet:?xt=urn:btih:abc' });
    request.flush(null);
  });

  it('notifies once per backend outage and resets after recovery', () => {
    vi.useFakeTimers();
    const subscription = service.downloads$.subscribe();
    vi.advanceTimersByTime(0);

    http.expectOne('api/bittorrent').flush(null, {
      status: 503,
      statusText: 'Unavailable',
    });
    expect(notify).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(1000);
    http.expectOne('api/bittorrent').flush(null, {
      status: 503,
      statusText: 'Unavailable',
    });
    expect(notify).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(1000);
    http.expectOne('api/bittorrent').flush([]);
    vi.advanceTimersByTime(1000);
    http.expectOne('api/bittorrent').flush(null, {
      status: 503,
      statusText: 'Unavailable',
    });

    expect(notify).toHaveBeenCalledTimes(2);
    subscription.unsubscribe();
    vi.useRealTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });
});
