import { Observable, Subject, of, throwError } from 'rxjs';
import { ProgressTracker } from './progress-tracker';

class FakeVideo extends EventTarget {
  currentTime = 0;
  duration = 635;

  fire(type: string) {
    this.dispatchEvent(new Event(type));
  }
}

class FakeDocument extends EventTarget {
  visibilityState: DocumentVisibilityState = 'visible';
}

describe('ProgressTracker', () => {
  let video: FakeVideo;
  let page: EventTarget;
  let doc: FakeDocument;
  let send: ReturnType<typeof vi.fn<(position: number) => Observable<unknown>>>;
  let sendOnExit: ReturnType<typeof vi.fn<(position: number) => Observable<unknown>>>;
  let tracker: ProgressTracker;

  function track(durationSeconds: number | null = 635) {
    tracker = new ProgressTracker({ video, durationSeconds, send, sendOnExit, window: page, document: doc });
  }

  function play(at: number) {
    video.currentTime = at;
    video.fire('playing');
  }

  // avança o relógio e o vídeo juntos, como se o filme estivesse tocando
  function watch(seconds: number) {
    for (let i = 0; i < seconds; i++) {
      video.currentTime += 1;
      vi.advanceTimersByTime(1000);
    }
  }

  const sent = () => send.mock.calls.map(([position]) => position);
  const sentOnExit = () => sendOnExit.mock.calls.map(([position]) => position);

  beforeEach(() => {
    vi.useFakeTimers();
    video = new FakeVideo();
    page = new EventTarget();
    doc = new FakeDocument();
    send = vi.fn(() => of(undefined));
    sendOnExit = vi.fn(() => of(undefined));
    track();
  });

  afterEach(() => vi.useRealTimers());

  it('sends nothing before the video starts playing, so opening and closing keeps the saved position', () => {
    video.currentTime = 0;
    video.fire('pause');
    page.dispatchEvent(new Event('pagehide'));
    tracker.destroy();
    vi.advanceTimersByTime(60_000);

    expect(send).not.toHaveBeenCalled();
    expect(sendOnExit).not.toHaveBeenCalled();
  });

  it('sends the position every 10 seconds while playing and stops when paused', () => {
    play(100);
    watch(25);
    video.fire('pause');
    send.mockClear();
    vi.advanceTimersByTime(60_000);

    expect(send).not.toHaveBeenCalled();
  });

  it('sends whole seconds every 10 seconds while playing', () => {
    play(100.4);
    watch(20);

    expect(sent()).toEqual([110, 120]);
  });

  it('sends the position when paused', () => {
    play(100);
    video.currentTime = 154.7;
    video.fire('pause');

    expect(sent()).toEqual([154]);
  });

  it('sends the registered duration when the movie ends', () => {
    play(630);
    video.currentTime = 635.4;
    video.fire('ended');

    expect(sent()).toEqual([635]);
  });

  it('never sends a position beyond the registered duration, even if the video is a bit longer', () => {
    video.duration = 636.2;
    play(632);
    watch(4);
    video.currentTime = 636.2;
    video.fire('pause');
    video.fire('ended');
    tracker.destroy();

    expect([...sent(), ...sentOnExit()].every((position) => position <= 635)).toBe(true);
  });

  it('does not stack intervals when playing fires again after a seek', () => {
    play(100);
    play(300);
    watch(20);

    expect(sent()).toEqual([310, 320]);
  });

  it('sends with keepalive when destroyed, when the page is hidden and when it goes away', () => {
    play(100);
    video.currentTime = 105;
    tracker.destroy();
    expect(sentOnExit()).toEqual([105]);

    sendOnExit.mockClear();
    track();
    play(200);
    video.currentTime = 205;
    doc.visibilityState = 'hidden';
    doc.dispatchEvent(new Event('visibilitychange'));
    expect(sentOnExit()).toEqual([205]);

    sendOnExit.mockClear();
    video.currentTime = 207;
    page.dispatchEvent(new Event('pagehide'));
    expect(sentOnExit()).toEqual([207]);
  });

  it('does not send on exit when the page becomes visible', () => {
    play(100);
    doc.visibilityState = 'visible';
    doc.dispatchEvent(new Event('visibilitychange'));

    expect(sendOnExit).not.toHaveBeenCalled();
  });

  it('does not send the same position twice in a row', () => {
    play(630);
    video.currentTime = 635;
    video.fire('pause');
    video.fire('ended');
    tracker.destroy();

    expect(sent()).toEqual([635]);
    expect(sendOnExit).not.toHaveBeenCalled();
  });

  it('keeps sending after a failure and can send the failed position again', () => {
    send.mockReturnValueOnce(throwError(() => new Error('rede fora')));
    play(100);
    video.currentTime = 150;
    video.fire('pause');
    video.fire('playing');
    video.fire('pause');

    expect(sent()).toEqual([150, 150]);
  });

  it('sends on exit the position whose normal send failed', () => {
    send.mockReturnValue(throwError(() => new Error('rede fora')));
    play(100);
    video.currentTime = 150;
    video.fire('pause');
    tracker.destroy();

    expect(sentOnExit()).toEqual([150]);
  });

  it('sends the normal positions in order, one after the other', () => {
    const first = new Subject<unknown>();
    send.mockReturnValueOnce(first);
    play(100);
    watch(10);
    video.currentTime = 115;
    video.fire('pause');

    expect(sent()).toEqual([110]);
    first.next(undefined);
    first.complete();
    expect(sent()).toEqual([110, 115]);
  });

  it('sends at most 70 times in 10 minutes of playback', () => {
    play(0);
    watch(600);

    expect(send.mock.calls.length).toBeGreaterThan(0);
    expect(send.mock.calls.length).toBeLessThanOrEqual(70);
  });

  it('ignores the video and the page after being destroyed', () => {
    play(100);
    tracker.destroy();
    send.mockClear();
    sendOnExit.mockClear();

    video.fire('playing');
    video.fire('pause');
    page.dispatchEvent(new Event('pagehide'));
    watch(30);

    expect(send).not.toHaveBeenCalled();
    expect(sendOnExit).not.toHaveBeenCalled();
  });
});
