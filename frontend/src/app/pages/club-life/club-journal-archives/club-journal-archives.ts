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
  linkedSignal,
  OnInit,
  output,
  viewChild,
  viewChildren,
} from '@angular/core';

import type { ClubNewsArticle, ClubNewsCategory } from '../../../core/club/club-api';
import { ClubJournalBallonOr } from './club-journal-ballon-or';

@Component({
  selector: 'app-club-journal-archives',
  imports: [ClubLogo, DatePipe, ClubJournalBallonOr],
  templateUrl: './club-journal-archives.html',
  styleUrl: './club-journal-archives.css',
})
export class ClubJournalArchives implements OnInit {
  readonly articles = input.required<readonly ClubNewsArticle[]>();
  readonly customLogoId = input<string | null>();
  readonly hasMore = input.required<boolean>();
  readonly loading = input.required<boolean>();
  readonly error = input.required<string>();
  readonly initialArticle = input<ClubNewsArticle | null>(null);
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
  private readonly articleTriggers = viewChildren<ElementRef<HTMLButtonElement>>('articleTrigger');
  private selectedTrigger?: HTMLButtonElement;
  readonly selectedArticle = linkedSignal(() => this.initialArticle());

  ngOnInit(): void {
    if (this.selectedArticle()) this.focusDetail();
  }

  openArticle(article: ClubNewsArticle, trigger: HTMLButtonElement): void {
    this.selectedTrigger = trigger;
    this.selectedArticle.set(article);
    this.focusDetail();
  }

  returnToList(): void {
    const articleId = this.selectedArticle()?.id;
    this.selectedArticle.set(null);
    const trigger = this.selectedTrigger;
    this.selectedTrigger = undefined;
    afterNextRender(() => {
      const articleTrigger = trigger ?? this.articleTriggers()
        .find(ref => ref.nativeElement.dataset['articleId'] === articleId)?.nativeElement;
      articleTrigger?.focus();
    }, { injector: this.injector });
  }

  private focusDetail(): void {
    afterNextRender(() => this.detailHeading()?.nativeElement.focus(), { injector: this.injector });
  }
}
