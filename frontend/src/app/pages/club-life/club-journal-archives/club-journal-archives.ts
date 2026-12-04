import { ClubLogo } from '../../../shared/components/club-logo/club-logo';
import { DatePipe } from '@angular/common';
import {
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';

import type { ClubNewsArticle, ClubNewsCategory } from '../../../core/club/club-api';

@Component({
  selector: 'app-club-journal-archives',
  imports: [ClubLogo, DatePipe],
  templateUrl: './club-journal-archives.html',
  styleUrl: './club-journal-archives.css',
})
export class ClubJournalArchives {
  readonly articles = input.required<readonly ClubNewsArticle[]>();
  readonly customLogoId = input<string | null>();
  readonly hasMore = input.required<boolean>();
  readonly loading = input.required<boolean>();
  readonly error = input.required<string>();
  readonly loadMore = output<void>();

  readonly categoryLabels: Record<ClubNewsCategory, string> = {
    MATCH: 'Match',
    PERFORMANCE: 'Performance',
    RECORD: 'Record',
    TROPHY: 'Trophée',
    AWARD: 'Distinction',
    RECRUITMENT: 'Recrutement',
    FUN: 'Les dessous du vestiaire · Satire',
  };

  readonly editions = computed(() => {
    const editions: { date: string; articles: ClubNewsArticle[] }[] = [];
    for (const article of this.articles()) {
      const current = editions.at(-1);
      if (current?.date === article.date) {
        current.articles.push(article);
      } else {
        editions.push({ date: article.date, articles: [article] });
      }
    }
    return editions;
  });

  private readonly injector = inject(Injector);
  private readonly detailHeading = viewChild<ElementRef<HTMLHeadingElement>>('detailHeading');
  private selectedTrigger?: HTMLButtonElement;
  readonly selectedArticle = signal<ClubNewsArticle | null>(null);

  openArticle(article: ClubNewsArticle, trigger: HTMLButtonElement): void {
    this.selectedTrigger = trigger;
    this.selectedArticle.set(article);
    afterNextRender(() => this.detailHeading()?.nativeElement.focus(), { injector: this.injector });
  }

  returnToList(): void {
    this.selectedArticle.set(null);
    const trigger = this.selectedTrigger;
    this.selectedTrigger = undefined;
    afterNextRender(() => trigger?.focus(), { injector: this.injector });
  }
}
