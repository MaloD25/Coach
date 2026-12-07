import { ClubLogo } from '../../../shared/components/club-logo/club-logo';
import {
  Component,
  Injector,
  afterNextRender,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { DatePipe } from '@angular/common';

import type { ClubNewsArticle } from '../../../core/club/club-api';

@Component({
  selector: 'app-club-journal',
  imports: [ClubLogo, DatePipe],
  templateUrl: './club-journal.html',
  styleUrl: './club-journal.css',
})
export class ClubJournal {
  readonly articles = input<readonly ClubNewsArticle[]>([]);
  readonly customLogoId = input<string | null>();
  readonly loading = input(false);
  readonly error = input('');
  readonly retryRequested = output<void>();
  readonly archivesRequested = output<HTMLButtonElement>();
  readonly awardRequested = output<{ article: ClubNewsArticle; trigger: HTMLButtonElement }>();

  private readonly injector = inject(Injector);
  private readonly selectedId = signal<string | null>(null);

  readonly latestArticles = computed(() => this.articles().slice(0, 3));

  readonly mainArticle = computed(() => {
    const articles = this.latestArticles();
    return articles.find(article => article.id === this.selectedId()) ?? articles[0] ?? null;
  });

  readonly secondaryArticles = computed(() =>
    this.latestArticles().filter(article => article.id !== this.mainArticle()?.id)
  );

  selectArticle(articleId: string, headline: HTMLElement): void {
    this.selectedId.set(articleId);
    afterNextRender(() => headline.focus(), { injector: this.injector });
  }
}
