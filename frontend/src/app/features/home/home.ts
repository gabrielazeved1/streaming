import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { HealthService, HealthStatus } from '../../core/health.service';

type PageStatus = HealthStatus | 'checking';

@Component({
  selector: 'app-home',
  templateUrl: './home.html',
})
export class Home {
  protected readonly status = toSignal<PageStatus, PageStatus>(inject(HealthService).check(), {
    initialValue: 'checking',
  });
}
