import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import { map } from 'rxjs';
import { ClubMatch } from './club-match';

// Le routeur réutilise la route. Changer de clé détruit le direct, son horloge
// et ses abonnements avant de présenter la session du nouveau match.
@Component({
  selector: 'app-club-match-route',
  imports: [ClubMatch],
  template: '@for (id of [matchId()]; track id) { <app-club-match /> }',
  styles: ':host { display: contents; }',
})
export class ClubMatchRoute {
  protected readonly matchId = toSignal(
    inject(ActivatedRoute).paramMap.pipe(map(params => params.get('matchId'))),
    { requireSync: true },
  );
}
